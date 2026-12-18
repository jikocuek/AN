package com.orbit.code

import android.app.Activity
import android.app.AlertDialog
import android.widget.EditText
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class AgentRunner(
    private val act: Activity,
    private val ws: Workspace,
    private val prefs: Prefs,
    private val ui: Listener
) {
    interface Listener {
        fun onLog(kind: String, text: String)
        fun onFilesChanged()
        fun onState(running: Boolean)
    }

    @Volatile
    private var stopFlag = false
    private var thread: Thread? = null
    private val history = JSONArray()
    private val term = Terminal(ws)

    fun isRunning(): Boolean = thread?.isAlive == true

    fun stop() {
        stopFlag = true
    }

    fun clear() {
        while (history.length() > 0) history.remove(0)
        term.cwd = ""
    }

    private fun log(kind: String, text: String) {
        act.runOnUiThread { ui.onLog(kind, text) }
    }

    private fun changed() {
        act.runOnUiThread { ui.onFilesChanged() }
    }

    fun send(text: String) {
        if (isRunning()) return
        if (prefs.apiKey.isBlank()) {
            ui.onLog("error", "Isi API key Gemini di tab Setelan dulu.")
            return
        }
        stopFlag = false
        val parts = JSONArray().put(JSONObject().put("text", text))
        history.put(JSONObject().put("role", "user").put("parts", parts))
        ui.onLog("user", text)
        ui.onState(true)
        val t = Thread {
            try {
                loop()
            } catch (e: Exception) {
                trimDangling()
                log("error", e.message ?: e.toString())
            } finally {
                act.runOnUiThread { ui.onState(false) }
            }
        }
        thread = t
        t.start()
    }

    private fun trimDangling() {
        val n = history.length()
        if (n > 0 && history.getJSONObject(n - 1).optString("role") == "model") {
            history.remove(n - 1)
        }
    }

    private fun buildSystem(): String {
        val sb = StringBuilder()
        sb.append("Kamu adalah agen coding di dalam aplikasi Android \"Orbit Code\".\n")
        sb.append("Kamu bekerja di workspace milik pengguna dan memakai tool untuk melihat, membuat, dan mengubah file.\n")
        sb.append("Aturan:\n")
        sb.append("- Baca file sebelum mengubahnya. Pakai edit_file untuk perubahan kecil dan create_file untuk file baru.\n")
        sb.append("- Untuk tugas lebih dari satu langkah, panggil update_plan dulu, lalu perbarui statusnya saat langkah selesai.\n")
        sb.append("- Terminal bukan shell Linux: tidak ada npm, pip, git, atau node.\n")
        sb.append("- Jawab singkat dan jelas, dalam bahasa yang dipakai pengguna. Panggil finish bila tugas selesai.\n")
        if (prefs.autonomous) {
            sb.append("\nMode otonom: selesaikan tugas dari awal sampai akhir tanpa bertanya, ambil asumsi yang masuk akal dan sebutkan di hasil.")
        } else {
            sb.append("\nMode interaktif: bila ada ambiguitas penting, tanyakan lewat ask_question (jangan terlalu sering).")
        }
        if (prefs.systemInstructions.isNotBlank()) {
            sb.append("\n\nInstruksi pengguna:\n").append(prefs.systemInstructions)
        }
        return sb.toString()
    }

    private fun loop() {
        val system = buildSystem()
        val tools = Tools.declarations()
        var steps = 0
        while (!stopFlag) {
            if (steps >= prefs.maxSteps) {
                log("error", "Batas langkah tercapai (" + prefs.maxSteps + "). Kirim pesan lagi untuk melanjutkan.")
                return
            }
            steps++
            val resp = Gemini.generate(prefs.apiKey, prefs.model, system, history, tools)
            val cands = resp.optJSONArray("candidates")
            if (cands == null || cands.length() == 0) {
                log("error", "Model tidak memberi jawaban. " + (resp.optJSONObject("promptFeedback")?.toString() ?: ""))
                return
            }
            val cand = cands.getJSONObject(0)
            val content = cand.optJSONObject("content")
            if (content == null) {
                log("error", "Jawaban kosong (finishReason: " + cand.optString("finishReason") + ")")
                return
            }
            val parts = content.optJSONArray("parts") ?: JSONArray()
            history.put(content)

            val calls = ArrayList<JSONObject>()
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val p = parts.getJSONObject(i)
                if (p.has("functionCall")) {
                    calls.add(p.getJSONObject("functionCall"))
                } else if (p.has("text") && !p.optBoolean("thought", false)) {
                    sb.append(p.getString("text"))
                }
            }
            val said = sb.toString().trim()
            if (said.isNotEmpty()) log("agent", said)
            if (calls.isEmpty()) return

            val respParts = JSONArray()
            var finished = false
            for (fc in calls) {
                if (stopFlag) break
                val name = fc.getString("name")
                val args = fc.optJSONObject("args") ?: JSONObject()
                log("tool", describe(name, args))
                val result: String
                if (name == "finish") {
                    finished = true
                    val s = args.optString("summary", "")
                    if (s.isNotBlank() && s.trim() != said) log("agent", s)
                    result = "ok"
                } else {
                    result = execute(name, args)
                }
                val fr = JSONObject().put("name", name).put("response", JSONObject().put("result", result))
                respParts.put(JSONObject().put("functionResponse", fr))
            }
            if (respParts.length() < calls.size) {
                trimDangling()
                return
            }
            history.put(JSONObject().put("role", "user").put("parts", respParts))
            if (finished) return
        }
    }

    private fun describe(name: String, a: JSONObject): String {
        val k = when (name) {
            "run_command" -> a.optString("command")
            "find_file" -> a.optString("pattern")
            "search_directory" -> a.optString("query")
            "ask_question" -> a.optString("question")
            "read_url_content" -> a.optString("url")
            "update_plan", "finish" -> ""
            else -> a.optString("path")
        }
        return if (k.isEmpty()) name else name + "  " + k
    }

    private fun execute(name: String, a: JSONObject): String {
        return try {
            when (name) {
                "list_directory" -> listDir(a.optString("path", ""))
                "search_directory" -> searchDir(a.optString("query", ""), a.optString("path", ""))
                "find_file" -> findFile(a.optString("pattern", ""))
                "view_file" -> viewFile(a.optString("path", ""), a.optInt("start_line", 1), a.optInt("end_line", 0))
                "create_file" -> createFile(a.optString("path", ""), a.optString("content", ""), a.optBoolean("overwrite", false))
                "edit_file" -> editFile(
                    a.optString("path", ""), a.optString("old_string", ""),
                    a.optString("new_string", ""), a.optBoolean("replace_all", false)
                )
                "run_command" -> runCommand(a.optString("command", ""))
                "ask_question" -> {
                    val opts = ArrayList<String>()
                    val arr = a.optJSONArray("options")
                    if (arr != null) {
                        for (i in 0 until arr.length()) opts.add(arr.optString(i))
                    }
                    askUser(a.optString("question", ""), opts)
                }
                "read_url_content" -> readUrl(a.optString("url", ""))
                "update_plan" -> updatePlan(a.optJSONArray("steps"))
                else -> "Tool tidak dikenal: $name"
            }
        } catch (e: Exception) {
            "Error: " + (e.message ?: e.toString())
        }
    }

    private fun listDir(path: String): String {
        val d = ws.resolve(path)
        if (!d.isDirectory) return "Bukan folder: $path"
        val items = ws.list(d)
        if (items.isEmpty()) return "(kosong)"
        return items.joinToString("\n") { (if (it.isDirectory) "[dir]  " else "[file] ") + ws.rel(it) }
    }

    private fun searchDir(query: String, path: String): String {
        if (query.isEmpty()) return "Error: query kosong"
        val base = ws.resolve(path)
        val files = if (base.isFile) listOf(base) else base.walkTopDown().filter { it.isFile }.toList()
        val q = query.lowercase()
        val out = ArrayList<String>()
        for (f in files) {
            if (f.length() > 1_000_000L) continue
            var n = 0
            for (line in f.readLines()) {
                n++
                if (line.lowercase().contains(q)) out.add(ws.rel(f) + ":" + n + ": " + line.trim().take(200))
                if (out.size >= 100) break
            }
            if (out.size >= 100) break
        }
        return if (out.isEmpty()) "(tidak ada hasil)" else out.joinToString("\n")
    }

    private fun findFile(pattern: String): String {
        if (pattern.isEmpty()) return "Error: pattern kosong"
        val re = if (pattern.contains("*")) {
            Regex("^" + pattern.split("*").joinToString(".*") { Regex.escape(it) } + "$", RegexOption.IGNORE_CASE)
        } else null
        val out = ws.allFiles().map { ws.rel(it) }.filter {
            val nm = it.substringAfterLast('/')
            if (re != null) re.matches(nm) || re.matches(it) else it.lowercase().contains(pattern.lowercase())
        }
        return if (out.isEmpty()) "(tidak ada hasil)" else out.take(200).joinToString("\n")
    }

    private fun viewFile(path: String, startLine: Int, endLine: Int): String {
        val lines = ws.read(path).lines()
        val s = if (startLine < 1) 1 else startLine
        val e = if (endLine <= 0 || endLine > lines.size) lines.size else endLine
        if (s > e) return "(rentang kosong, file punya " + lines.size + " baris)"
        val sb = StringBuilder()
        for (i in s..e) sb.append(i).append('\t').append(lines[i - 1]).append('\n')
        val out = sb.toString()
        return if (out.length > 60000) out.take(60000) + "\n...(dipotong)" else out
    }

    private fun createFile(path: String, content: String, overwrite: Boolean): String {
        if (path.isBlank()) return "Error: path kosong"
        val f = ws.resolve(path)
        if (f.isDirectory) return "Error: $path adalah folder"
        if (f.exists() && !overwrite) return "Error: file sudah ada. Pakai edit_file atau overwrite=true."
        ws.write(path, content)
        changed()
        return "File dibuat: " + ws.rel(f) + " (" + content.length + " karakter)"
    }

    private fun editFile(path: String, old: String, new: String, all: Boolean): String {
        if (old.isEmpty()) return "Error: old_string kosong"
        val text = ws.read(path)
        var count = 0
        var from = 0
        while (true) {
            val i = text.indexOf(old, from)
            if (i < 0) break
            count++
            from = i + old.length
        }
        if (count == 0) return "Error: old_string tidak ditemukan. Lihat file dengan view_file dulu."
        if (count > 1 && !all) return "Error: old_string muncul $count kali. Perluas konteks atau pakai replace_all=true."
        val updated = if (all) text.replace(old, new) else text.replaceFirst(old, new)
        ws.write(path, updated)
        changed()
        return "File diubah: $path ($count penggantian)"
    }

    private fun runCommand(cmd: String): String {
        if (cmd.isBlank()) return "Error: perintah kosong"
        if (prefs.askRun && !confirmUser("Jalankan perintah?", cmd)) return "Pengguna menolak perintah ini."
        val out = term.run(cmd)
        changed()
        return if (out.isEmpty()) "(selesai, tanpa output)" else out.take(20000)
    }

    private fun updatePlan(steps: JSONArray?): String {
        if (steps == null) return "Error: steps kosong"
        val sb = StringBuilder()
        for (i in 0 until steps.length()) {
            val s = steps.getJSONObject(i)
            sb.append(if (s.optBoolean("done", false)) "☑ " else "☐ ").append(s.optString("title")).append('\n')
        }
        log("plan", sb.toString().trim())
        return "Rencana diperbarui"
    }

    private fun readUrl(url: String): String {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return "Error: URL harus http(s)"
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("User-Agent", "OrbitCode/2.0")
        val raw = c.inputStream.bufferedReader().use { it.readText() }
        c.disconnect()
        val noScript = raw.replace(Regex("(?is)<script.*?</script>|<style.*?</style>"), " ")
        val text = noScript.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
        return text.take(20000)
    }

    private fun confirmUser(title: String, message: String): Boolean {
        val latch = CountDownLatch(1)
        val ok = booleanArrayOf(false)
        act.runOnUiThread {
            AlertDialog.Builder(act)
                .setTitle(title)
                .setMessage(message)
                .setCancelable(false)
                .setPositiveButton("Izinkan") { _, _ ->
                    ok[0] = true
                    latch.countDown()
                }
                .setNegativeButton("Tolak") { _, _ -> latch.countDown() }
                .show()
        }
        latch.await(10, TimeUnit.MINUTES)
        return ok[0]
    }

    private fun askUser(question: String, options: List<String>): String {
        val latch = CountDownLatch(1)
        val answer = arrayOf("(tidak dijawab)")
        act.runOnUiThread {
            val b = AlertDialog.Builder(act).setCancelable(false)
            if (options.isNotEmpty()) {
                b.setTitle(question)
                b.setItems(options.toTypedArray()) { _, which ->
                    answer[0] = options[which]
                    latch.countDown()
                }
            } else {
                val et = EditText(act)
                et.setTextColor(C.text)
                b.setTitle("Agen bertanya").setMessage(question).setView(et)
                b.setPositiveButton("Kirim") { _, _ ->
                    answer[0] = et.text.toString()
                    latch.countDown()
                }
                b.setNegativeButton("Lewati") { _, _ -> latch.countDown() }
            }
            b.show()
        }
        latch.await(10, TimeUnit.MINUTES)
        return answer[0]
    }
}
