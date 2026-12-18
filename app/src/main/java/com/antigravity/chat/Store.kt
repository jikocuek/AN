package com.antigravity.chat

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Msg(val role: String, val text: String)

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("antigravity", Context.MODE_PRIVATE)

    companion object {
        const val DEFAULT_MODEL = "gemini-flash-latest"
        val FALLBACKS = listOf("gemini-2.5-flash", "gemini-flash-lite-latest", "gemini-2.5-flash-lite")
    }

    var apiKey: String
        get() = sp.getString("apiKey", "") ?: ""
        set(v) { sp.edit().putString("apiKey", v).apply() }

    var model: String
        get() = sp.getString("model", DEFAULT_MODEL) ?: DEFAULT_MODEL
        set(v) { sp.edit().putString("model", v).apply() }

    /** Otomatis pindah model cadangan saat model utama terus-menerus 503. */
    var fallback: Boolean
        get() = sp.getBoolean("fallback", true)
        set(v) { sp.edit().putBoolean("fallback", v).apply() }

    /** Matikan "berpikir panjang" pada model flash supaya jawaban mulai lebih cepat. */
    var fast: Boolean
        get() = sp.getBoolean("fast", true)
        set(v) { sp.edit().putBoolean("fast", v).apply() }

    var systemInstructions: String
        get() = sp.getString("systemInstructions", "") ?: ""
        set(v) { sp.edit().putString("systemInstructions", v).apply() }

    fun modelChain(): List<String> {
        val first = model.trim().removePrefix("models/").ifEmpty { DEFAULT_MODEL }
        val out = LinkedHashSet<String>()
        out.add(first)
        if (fallback) for (m in FALLBACKS) out.add(m)
        return out.toList()
    }
}

/** Riwayat chat disimpan di file JSON supaya tetap ada setelah aplikasi ditutup. */
class ChatStore(ctx: Context) {
    private val file = File(ctx.filesDir, "chat.json")

    fun load(): MutableList<Msg> {
        val out = ArrayList<Msg>()
        try {
            if (!file.exists()) return out
            val arr = JSONArray(file.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Msg(o.optString("role"), o.optString("text")))
            }
        } catch (e: Exception) {
            // file rusak: mulai kosong
        }
        return out
    }

    fun save(list: List<Msg>) {
        try {
            val arr = JSONArray()
            for (m in list) arr.put(JSONObject().put("role", m.role).put("text", m.text))
            val tmp = File(file.parentFile, "chat.json.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(arr.toString())
                tmp.delete()
            }
        } catch (e: Exception) {
            // abaikan
        }
    }
}
