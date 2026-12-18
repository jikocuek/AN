package com.orbit.code

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object Gemini {
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta/"

    private fun errMsg(text: String): String {
        return try {
            JSONObject(text).getJSONObject("error").getString("message")
        } catch (e: Exception) {
            text.take(300)
        }
    }

    private fun request(method: String, url: String, key: String, body: String?): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 20000
        c.readTimeout = 120000
        c.setRequestProperty("x-goog-api-key", key)
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        c.disconnect()
        if (code !in 200..299) throw IOException("HTTP $code: " + errMsg(text))
        return text
    }

    private fun modelPath(model: String): String {
        return "models/" + model.trim().removePrefix("models/")
    }

    fun generate(key: String, model: String, system: String, contents: JSONArray, tools: JSONArray?): JSONObject {
        val body = JSONObject()
        body.put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
        body.put("contents", contents)
        if (tools != null) body.put("tools", tools)
        val res = request("POST", BASE + modelPath(model) + ":generateContent", key, body.toString())
        return JSONObject(res)
    }

    fun firstText(resp: JSONObject): String {
        val cands = resp.optJSONArray("candidates") ?: return ""
        if (cands.length() == 0) return ""
        val parts = cands.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val t = parts.getJSONObject(i).optString("text", "")
            sb.append(t)
        }
        return sb.toString()
    }

    fun ping(key: String, model: String): String {
        val contents = JSONArray().put(
            JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", "Balas hanya: OK")))
        )
        val r = generate(key, model, "Kamu asisten singkat.", contents, null)
        val t = firstText(r).trim()
        return "Terhubung. Balasan model: " + (if (t.isEmpty()) "(kosong)" else t.take(60))
    }

    fun listModels(key: String): List<String> {
        val res = JSONObject(request("GET", BASE + "models?pageSize=200", key, null))
        val arr = res.optJSONArray("models") ?: return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val m = arr.getJSONObject(i)
            val methods = m.optJSONArray("supportedGenerationMethods") ?: continue
            var ok = false
            for (j in 0 until methods.length()) {
                if (methods.getString(j) == "generateContent") ok = true
            }
            if (ok) out.add(m.getString("name").removePrefix("models/"))
        }
        return out
    }
}
