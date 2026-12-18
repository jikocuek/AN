package com.antigravity.chat

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import kotlin.random.Random

class ApiError(val code: Int, message: String, val retryAfterMs: Long = 0L) : IOException(message)

class EmptyReply : IOException("Model tidak memberi jawaban")

/** Handle satu permintaan chat; bisa dibatalkan dari thread lain. */
class ChatCall {
    @Volatile
    var cancelled = false

    @Volatile
    var conn: HttpURLConnection? = null

    fun cancel() {
        cancelled = true
        try {
            conn?.disconnect()
        } catch (e: Exception) {
            // abaikan
        }
    }
}

object Gemini {
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta/"

    /** Percobaan ulang per model: model utama lebih sabar, model cadangan cukup 2x. */
    private const val TRIES_PRIMARY = 3
    private const val TRIES_FALLBACK = 2

    interface Listener {
        fun onText(t: String)
        fun onStatus(s: String)
        fun onModel(m: String)
    }

    private fun modelPath(model: String): String = "models/" + model.trim().removePrefix("models/")

    private fun errMsg(text: String): String {
        return try {
            JSONObject(text).getJSONObject("error").getString("message")
        } catch (e: Exception) {
            text.take(300)
        }
    }

    /** Susun riwayat jadi format Gemini; giliran berurutan dari peran sama digabung. */
    fun contents(messages: List<Msg>): JSONArray {
        val out = JSONArray()
        val recent = if (messages.size > 40) messages.subList(messages.size - 40, messages.size) else messages
        var lastRole = ""
        for (m in recent) {
            val role = if (m.role == "user") "user" else "model"
            val part = JSONObject().put("text", m.text)
            if (role == lastRole && out.length() > 0) {
                out.getJSONObject(out.length() - 1).getJSONArray("parts").put(part)
            } else {
                out.put(JSONObject().put("role", role).put("parts", JSONArray().put(part)))
                lastRole = role
            }
        }
        return out
    }

    // ------------------------------------------------------------ streaming + retry

    /**
     * Kirim chat dengan streaming (SSE) dan tangani HTTP 503/429/5xx:
     * coba ulang dengan backoff eksponensial + jitter (hormati Retry-After),
     * lalu pindah ke model cadangan bila model utama tetap sibuk.
     */
    fun stream(
        key: String, models: List<String>, system: String, contents: JSONArray,
        call: ChatCall, listener: Listener, fast: Boolean = false
    ) {
        val body = JSONObject()
        body.put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
        body.put("contents", contents)
        val plain = body.toString()
        val quick = JSONObject(plain)
        quick.put(
            "generationConfig",
            JSONObject().put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
        )
        val quickPayload = quick.toString()
        var thinkingRejected = false

        var received = false
        var lastError: Exception? = null

        for ((mi, model) in models.withIndex()) {
            if (mi > 0) listener.onModel(model)
            val maxTries = if (mi == 0) TRIES_PRIMARY else TRIES_FALLBACK
            var tries = 0
            while (true) {
                if (call.cancelled) return
                try {
                    val useQuick = fast && !thinkingRejected && model.contains("flash")
                    attempt(key, model, if (useQuick) quickPayload else plain, call) { t ->
                        received = true
                        listener.onText(t)
                    }
                    return
                } catch (e: Exception) {
                    if (call.cancelled) return
                    // Sudah ada teks yang tampil: jangan diulang (hasil bisa dobel).
                    if (e is ApiError && e.code == 400 && fast && !thinkingRejected &&
                        (e.message ?: "").contains("thinking", true)
                    ) {
                        thinkingRejected = true
                        continue
                    }
                    if (received || !retryable(e)) throw e
                    lastError = e
                    tries++
                    if (tries >= maxTries) break
                    val wait = backoff(tries, e)
                    val why = if (e is ApiError) "HTTP " + e.code else "koneksi terganggu"
                    countdown(wait, call) { sec ->
                        listener.onStatus("Server sibuk ($why). Mencoba lagi dalam $sec dtk · $tries/${maxTries - 1}")
                    }
                }
            }
            if (mi < models.size - 1) {
                listener.onStatus("Model " + model + " sibuk, beralih ke " + models[mi + 1] + "…")
                sleepCancellable(900, call)
            }
        }
        throw lastError ?: IOException("Gagal terhubung")
    }

    private fun retryable(e: Exception): Boolean {
        if (e is ApiError) {
            if (e.code == 408 || e.code == 429 || e.code == 500 || e.code == 502 || e.code == 503 || e.code == 504) return true
            val m = (e.message ?: "").lowercase()
            return m.contains("high demand") || m.contains("overloaded") || m.contains("unavailable")
        }
        return e is IOException
    }

    private fun backoff(tries: Int, e: Exception): Long {
        val exp = 700L shl (tries - 1).coerceAtMost(4)
        var ms = exp + Random.nextLong(0, 300)
        if (e is ApiError && e.retryAfterMs > 0) ms = maxOf(ms, e.retryAfterMs)
        return ms.coerceAtMost(20000L)
    }

    private fun countdown(ms: Long, call: ChatCall, onSec: (Int) -> Unit) {
        val end = System.currentTimeMillis() + ms
        var shown = -1
        while (!call.cancelled) {
            val left = end - System.currentTimeMillis()
            if (left <= 0) break
            val sec = ((left + 999) / 1000).toInt()
            if (sec != shown) {
                shown = sec
                onSec(sec)
            }
            try {
                Thread.sleep(minOf(left, 120L))
            } catch (ie: InterruptedException) {
                return
            }
        }
    }

    private fun sleepCancellable(ms: Long, call: ChatCall) {
        countdown(ms, call) { }
    }

    private fun attempt(key: String, model: String, payload: String, call: ChatCall, onText: (String) -> Unit) {
        val url = BASE + modelPath(model) + ":streamGenerateContent?alt=sse"
        val c = URL(url).openConnection() as HttpURLConnection
        call.conn = c
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 10000
            c.readTimeout = 60000
            c.doOutput = true
            c.setRequestProperty("x-goog-api-key", key)
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.setRequestProperty("Accept", "text/event-stream")
            // Tanpa gzip supaya potongan SSE langsung sampai (real-time).
            c.setRequestProperty("Accept-Encoding", "identity")
            c.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

            val code = c.responseCode
            if (code !in 200..299) {
                val text = c.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                val ra = (c.getHeaderField("Retry-After") ?: "").trim().toLongOrNull()
                throw ApiError(code, errMsg(text), if (ra != null) ra * 1000 else 0L)
            }

            var got = false
            var block = ""
            var finish = ""
            val reader = BufferedReader(InputStreamReader(c.inputStream, Charsets.UTF_8))
            while (true) {
                val line = reader.readLine() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.substring(5).trim()
                if (data.isEmpty() || data == "[DONE]") continue
                val j = try {
                    JSONObject(data)
                } catch (e: Exception) {
                    continue
                }
                val err = j.optJSONObject("error")
                if (err != null) {
                    throw ApiError(err.optInt("code", 503), err.optString("message", "Kesalahan server"))
                }
                val br = j.optJSONObject("promptFeedback")?.optString("blockReason", "") ?: ""
                if (br.isNotEmpty()) block = br
                val cands = j.optJSONArray("candidates")
                if (cands != null && cands.length() > 0) {
                    val cand = cands.getJSONObject(0)
                    val parts = cand.optJSONObject("content")?.optJSONArray("parts")
                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            val p = parts.getJSONObject(i)
                            if (p.optBoolean("thought", false)) continue
                            val t = p.optString("text", "")
                            if (t.isNotEmpty()) {
                                got = true
                                onText(t)
                            }
                        }
                    }
                    val fr = cand.optString("finishReason", "")
                    if (fr.isNotEmpty()) finish = fr
                }
            }
            if (!got) {
                if (block.isNotEmpty()) throw ApiError(400, "Permintaan diblokir oleh filter keamanan ($block).")
                if (finish.isNotEmpty() && finish != "STOP") throw ApiError(400, "Model berhenti tanpa jawaban ($finish).")
                throw EmptyReply()
            }
        } finally {
            try {
                c.disconnect()
            } catch (e: Exception) {
                // abaikan
            }
        }
    }

    // ------------------------------------------------------------ pesan error ramah

    fun friendly(e: Exception): String {
        if (e is ApiError) {
            val m = e.message ?: ""
            return when (e.code) {
                503 -> "Model sedang kewalahan (HTTP 503). Sudah dicoba ulang otomatis, tapi server masih padat. Tekan Coba lagi sebentar lagi, atau ganti model di Setelan."
                429 -> "Batas permintaan/kuota tercapai (HTTP 429). Tunggu sebentar lalu coba lagi."
                500, 502, 504 -> "Server Google sedang bermasalah (HTTP ${e.code}). Coba lagi sebentar lagi."
                401, 403 -> "API key ditolak (HTTP ${e.code}). Periksa API key di Setelan. $m"
                404 -> "Model tidak ditemukan (HTTP 404). Pilih model lain di Setelan."
                400 -> if (m.contains("API key", true)) "API key tidak valid. Periksa di Setelan." else m
                else -> "HTTP ${e.code}: $m"
            }
        }
        if (e is UnknownHostException) return "Tidak ada koneksi internet."
        if (e is SocketTimeoutException) return "Koneksi time-out. Periksa sinyal lalu coba lagi."
        if (e is EmptyReply) return "Model tidak memberi jawaban. Coba kirim ulang."
        return e.message ?: e.toString()
    }

    // ------------------------------------------------------------ uji koneksi & daftar model

    fun ping(key: String, models: List<String>, fast: Boolean = false): String {
        val sb = StringBuilder()
        var used = models.firstOrNull() ?: ""
        val contents = JSONArray().put(
            JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", "Balas hanya: OK")))
        )
        stream(key, models, "Kamu asisten singkat.", contents, ChatCall(), object : Listener {
            override fun onText(t: String) {
                sb.append(t)
            }

            override fun onStatus(s: String) {}
            override fun onModel(m: String) {
                used = m
            }
        }, fast)
        val t = sb.toString().trim()
        return "Terhubung ke $used. Balasan: " + (if (t.isEmpty()) "(kosong)" else t.take(60))
    }

    fun listModels(key: String): List<String> {
        val c = URL(BASE + "models?pageSize=200").openConnection() as HttpURLConnection
        c.connectTimeout = 20000
        c.readTimeout = 30000
        c.setRequestProperty("x-goog-api-key", key)
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        c.disconnect()
        if (code !in 200..299) throw ApiError(code, errMsg(text))
        val arr = JSONObject(text).optJSONArray("models") ?: return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val m = arr.getJSONObject(i)
            val methods = m.optJSONArray("supportedGenerationMethods") ?: continue
            var ok = false
            for (j in 0 until methods.length()) if (methods.getString(j) == "generateContent") ok = true
            if (ok) out.add(m.getString("name").removePrefix("models/"))
        }
        return out
    }
}
