package com.orbit.code

import android.app.AlertDialog
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

fun MainActivity.toast(msg: String) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

// ---------------------------------------------------------------- Berkas
class FilesPage(private val act: MainActivity) : LinearLayout(act) {
    private var dir: String = ""
    private val pathLabel = act.tv("/", 13f, C.dim, true)
    private val list = LinearLayout(act)

    init {
        orientation = VERTICAL
        setPadding(act.dp(12), act.dp(12), act.dp(12), act.dp(4))

        val bar = LinearLayout(act)
        bar.orientation = HORIZONTAL
        bar.addView(act.btn("File baru") { newItem(false) }, lp(WRAP, WRAP, 0f, 0, 0, act.dp(8), 0))
        bar.addView(act.btn("Folder baru") { newItem(true) }, lp(WRAP, WRAP, 0f, 0, 0, act.dp(8), 0))
        addView(bar, lp(MATCH, WRAP, 0f, 0, 0, 0, act.dp(8)))
        addView(pathLabel, lp(MATCH, WRAP, 0f, 0, 0, 0, act.dp(6)))

        list.orientation = VERTICAL
        val sv = ScrollView(act)
        sv.addView(list)
        addView(sv, lp(MATCH, 0, 1f))
        refresh()
    }

    private fun row(text: String, onClick: () -> Unit): TextView {
        val t = act.tv(text, 15f, C.text)
        t.setPadding(act.dp(12), act.dp(12), act.dp(12), act.dp(12))
        t.background = act.bg(C.panel, 8)
        t.setOnClickListener { onClick() }
        return t
    }

    fun refresh() {
        list.removeAllViews()
        var d = act.ws.resolve(dir)
        if (!d.isDirectory) {
            dir = ""
            d = act.ws.resolve("")
        }
        pathLabel.text = "/" + dir
        if (dir.isNotEmpty()) {
            list.addView(row("..") {
                dir = dir.substringBeforeLast('/', "")
                refresh()
            }, lp(MATCH, WRAP, 0f, 0, 0, 0, act.dp(4)))
        }
        for (f in act.ws.list(d)) {
            val rel = act.ws.rel(f)
            val label = (if (f.isDirectory) "\uD83D\uDCC1  " else "\uD83D\uDCC4  ") + f.name
            val r = row(label) {
                if (f.isDirectory) {
                    dir = rel
                    refresh()
                } else {
                    act.openFile(rel)
                }
            }
            r.setOnLongClickListener {
                itemMenu(f)
                true
            }
            list.addView(r, lp(MATCH, WRAP, 0f, 0, 0, 0, act.dp(4)))
        }
        if (list.childCount == 0) list.addView(act.tv("Folder kosong", 14f, C.dim))
    }

    private fun newItem(folder: Boolean) {
        act.promptText(if (folder) "Nama folder" else "Nama file (boleh a/b.txt)", "") { name ->
            try {
                val path = (if (dir.isEmpty()) name else "$dir/$name").trim('/')
                if (folder) {
                    act.ws.resolve(path).mkdirs()
                } else {
                    val f = act.ws.resolve(path)
                    if (!f.exists()) act.ws.write(path, "")
                }
                act.filesChanged()
                if (!folder) act.openFile(path)
            } catch (e: Exception) {
                act.toast(e.message ?: "Gagal")
            }
        }
    }

    private fun itemMenu(f: File) {
        val items = arrayOf("Ganti nama", "Hapus")
        AlertDialog.Builder(act).setTitle(f.name).setItems(items) { _, which ->
            if (which == 0) {
                act.promptText("Nama baru", f.name) { nn ->
                    try {
                        val target = File(f.parentFile, nn)
                        act.ws.resolve(act.ws.rel(target))
                        if (!f.renameTo(target)) act.toast("Gagal mengganti nama")
                        act.filesChanged()
                    } catch (e: Exception) {
                        act.toast(e.message ?: "Gagal")
                    }
                }
            } else {
                AlertDialog.Builder(act).setTitle("Hapus " + f.name + "?")
                    .setPositiveButton("Hapus") { _, _ ->
                        f.deleteRecursively()
                        act.filesChanged()
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
        }.show()
    }
}

// ---------------------------------------------------------------- Editor
class EditorPage(private val act: MainActivity) : LinearLayout(act) {
    private val tabs = LinearLayout(act)
    private val editor = EditText(act)
    private val openPaths = ArrayList<String>()
    private val buffers = HashMap<String, String>()
    private val dirty = HashSet<String>()
    private var current: String? = null
    private var loading = false

    init {
        orientation = VERTICAL
        val scroll = HorizontalScrollView(act)
        tabs.orientation = HORIZONTAL
        scroll.addView(tabs)
        scroll.isHorizontalScrollBarEnabled = false
        addView(scroll, lp(MATCH, WRAP))

        val bar = LinearLayout(act)
        bar.orientation = HORIZONTAL
        bar.setPadding(act.dp(8), act.dp(6), act.dp(8), act.dp(6))
        bar.addView(act.btn("Simpan", true) { save() }, lp(WRAP, WRAP, 0f, 0, 0, act.dp(8), 0))
        bar.addView(act.btn("Tutup tab") { closeCurrent() })
        addView(bar, lp(MATCH, WRAP))

        editor.setTextColor(C.text)
        editor.setHintTextColor(C.dim)
        editor.hint = "Buka file dari tab Berkas"
        editor.typeface = Typeface.MONOSPACE
        editor.textSize = 13f
        editor.setBackgroundColor(C.bg)
        editor.gravity = Gravity.TOP or Gravity.START
        editor.setPadding(act.dp(12), act.dp(8), act.dp(12), act.dp(8))
        editor.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        editor.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val cur = current
                if (!loading && cur != null && dirty.add(cur)) renderTabs()
            }
        })
        addView(editor, lp(MATCH, 0, 1f))
        renderTabs()
    }

    private fun setEditorText(t: String) {
        loading = true
        editor.setText(t)
        loading = false
    }

    private fun renderTabs() {
        tabs.removeAllViews()
        for (p in openPaths) {
            val name = p.substringAfterLast('/') + (if (dirty.contains(p)) " •" else "")
            val t = act.tv(name, 13f, if (p == current) C.accent else C.dim)
            t.setPadding(act.dp(14), act.dp(10), act.dp(14), act.dp(10))
            if (p == current) t.background = act.bg(C.panel2, 8)
            t.setOnClickListener { switchTo(p) }
            tabs.addView(t)
        }
    }

    fun openFile(path: String) {
        if (!openPaths.contains(path)) {
            try {
                buffers[path] = act.ws.read(path)
            } catch (e: Exception) {
                act.toast(e.message ?: "Gagal membuka file")
                return
            }
            openPaths.add(path)
        }
        switchTo(path)
    }

    private fun switchTo(path: String) {
        val cur = current
        if (cur != null) buffers[cur] = editor.text.toString()
        current = path
        setEditorText(buffers[path] ?: "")
        renderTabs()
    }

    private fun save() {
        val p = current ?: return
        val txt = editor.text.toString()
        try {
            act.ws.write(p, txt)
            buffers[p] = txt
            dirty.remove(p)
            renderTabs()
            act.toast("Tersimpan")
        } catch (e: Exception) {
            act.toast(e.message ?: "Gagal menyimpan")
        }
    }

    private fun closeCurrent() {
        val p = current ?: return
        openPaths.remove(p)
        buffers.remove(p)
        dirty.remove(p)
        current = null
        if (openPaths.isNotEmpty()) {
            switchTo(openPaths[openPaths.size - 1])
        } else {
            setEditorText("")
            renderTabs()
        }
    }

    fun onFilesChanged() {
        val gone = openPaths.filter { !act.ws.resolve(it).exists() }
        for (p in gone) {
            openPaths.remove(p)
            buffers.remove(p)
            dirty.remove(p)
        }
        val cur = current
        if (cur != null && gone.contains(cur)) {
            current = null
            if (openPaths.isNotEmpty()) switchTo(openPaths[openPaths.size - 1]) else setEditorText("")
        }
        for (p in openPaths) {
            if (dirty.contains(p)) continue
            try {
                val t = act.ws.read(p)
                buffers[p] = t
                if (p == current && editor.text.toString() != t) setEditorText(t)
            } catch (e: Exception) {
                // abaikan
            }
        }
        renderTabs()
    }
}

// ---------------------------------------------------------------- Agen
class AgentPage(private val act: MainActivity) : LinearLayout(act) {
    private val logBox = LinearLayout(act)
    private val scroll = ScrollView(act)
    private val input = act.edit("Ketik tugas untuk agen…", true)
    private val sendBtn = act.btn("Kirim", true) { }
    private var running = false

    init {
        orientation = VERTICAL
        val top = LinearLayout(act)
        top.orientation = HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(act.dp(12), act.dp(10), act.dp(12), act.dp(6))
        top.addView(act.tv("Agen Gemini", 16f, C.text), lp(0, WRAP, 1f))
        top.addView(act.btn("Percakapan baru") {
            if (!act.agent.isRunning()) {
                act.agent.clear()
                logBox.removeAllViews()
                intro()
            }
        })
        addView(top, lp(MATCH, WRAP))

        logBox.orientation = VERTICAL
        logBox.setPadding(act.dp(12), act.dp(4), act.dp(12), act.dp(8))
        scroll.addView(logBox)
        addView(scroll, lp(MATCH, 0, 1f))

        input.maxLines = 4
        sendBtn.setOnClickListener { onSend() }
        val row = LinearLayout(act)
        row.orientation = HORIZONTAL
        row.gravity = Gravity.BOTTOM
        row.setPadding(act.dp(10), act.dp(6), act.dp(10), act.dp(8))
        row.addView(input, lp(0, WRAP, 1f, 0, 0, act.dp(8), 0))
        row.addView(sendBtn, lp(WRAP, WRAP))
        addView(row, lp(MATCH, WRAP))
        intro()
    }

    private fun intro() {
        addLog("agent", "Halo! Aku agen coding Orbit Code. Contoh: \"buat halaman HTML to-do list di folder web\".")
    }

    private fun onSend() {
        if (running) {
            act.agent.stop()
            return
        }
        val t = input.text.toString().trim()
        if (t.isEmpty()) return
        input.setText("")
        act.agent.send(t)
    }

    fun setRunning(r: Boolean) {
        running = r
        sendBtn.text = if (r) "Stop" else "Kirim"
    }

    fun addLog(kind: String, text: String) {
        val t: TextView
        val params = lp(MATCH, WRAP, 0f, 0, act.dp(4), 0, act.dp(4))
        when (kind) {
            "user" -> {
                t = act.tv(text, 14f, C.text)
                t.background = act.bg(C.accentDim, 12)
                params.leftMargin = act.dp(40)
            }
            "tool" -> {
                t = act.tv("⚙ " + text, 12f, C.dim, true)
            }
            "plan" -> {
                t = act.tv(text, 13f, C.green, true)
                t.background = act.bg(C.panel, 12, C.line)
            }
            "error" -> {
                t = act.tv(text, 13f, C.red)
                t.background = act.bg(C.panel, 12, C.red)
            }
            else -> {
                t = act.tv(text, 14f, C.text)
                t.background = act.bg(C.panel, 12, C.line)
                params.rightMargin = act.dp(24)
            }
        }
        if (kind != "tool") t.setPadding(act.dp(12), act.dp(10), act.dp(12), act.dp(10))
        t.setTextIsSelectable(true)
        logBox.addView(t, params)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }
}

// ---------------------------------------------------------------- Terminal
class TerminalPage(private val act: MainActivity) : LinearLayout(act) {
    private val term = Terminal(act.ws)
    private val termOut = act.tv("Orbit Terminal. Ketik help.\n", 13f, C.text, true)
    private val scroll = ScrollView(act)
    private val input = act.edit("perintah…", false, true)

    init {
        orientation = VERTICAL
        termOut.setTextIsSelectable(true)
        termOut.setPadding(act.dp(12), act.dp(12), act.dp(12), act.dp(12))
        scroll.addView(termOut)
        addView(scroll, lp(MATCH, 0, 1f))
        input.imeOptions = EditorInfo.IME_ACTION_SEND
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        input.setOnEditorActionListener { _, _, _ ->
            runLine()
            true
        }
        val row = LinearLayout(act)
        row.orientation = HORIZONTAL
        row.setPadding(act.dp(10), act.dp(6), act.dp(10), act.dp(8))
        row.addView(input, lp(0, WRAP, 1f, 0, 0, act.dp(8), 0))
        row.addView(act.btn("Jalan", true) { runLine() }, lp(WRAP, WRAP))
        addView(row, lp(MATCH, WRAP))
    }

    private fun runLine() {
        val line = input.text.toString()
        if (line.isBlank()) return
        input.setText("")
        if (line.trim() == "clear") {
            termOut.text = ""
            return
        }
        termOut.append(term.prompt() + line + "\n")
        val res = term.run(line)
        if (res.isNotEmpty()) termOut.append(res + "\n")
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        act.filesChanged()
    }
}

// ---------------------------------------------------------------- Setelan
class SettingsPage(private val act: MainActivity) : ScrollView(act) {
    private val key = act.edit("API key Gemini", false, true)
    private val model = act.edit("Model, mis. gemini-flash-latest", false, true)
    private val steps = act.edit("Maks. langkah agen", false)
    private val persona = act.edit("Instruksi tambahan untuk agen (opsional)", true)
    private val auto = CheckBox(act)
    private val askRun = CheckBox(act)

    init {
        val col = LinearLayout(act)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(act.dp(14), act.dp(14), act.dp(14), act.dp(24))
        addView(col)

        key.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        steps.inputType = InputType.TYPE_CLASS_NUMBER
        persona.minLines = 3

        key.setText(act.prefs.apiKey)
        model.setText(act.prefs.model)
        steps.setText(act.prefs.maxSteps.toString())
        persona.setText(act.prefs.systemInstructions)
        auto.text = "Mode otonom (agen tidak bertanya)"
        auto.setTextColor(C.text)
        auto.isChecked = act.prefs.autonomous
        askRun.text = "Tanya dulu sebelum run_command"
        askRun.setTextColor(C.text)
        askRun.isChecked = act.prefs.askRun

        col.addView(act.tv("Gemini", 16f, C.text), lp(MATCH, WRAP, 0f, 0, 0, 0, act.dp(8)))
        col.addView(act.tv("API key (dari aistudio.google.com)", 12f, C.dim))
        col.addView(key, lp(MATCH, WRAP, 0f, 0, act.dp(4), 0, act.dp(10)))
        col.addView(act.tv("Model", 12f, C.dim))
        col.addView(model, lp(MATCH, WRAP, 0f, 0, act.dp(4), 0, act.dp(10)))

        val row = LinearLayout(act)
        row.orientation = LinearLayout.HORIZONTAL
        row.addView(act.btn("Uji koneksi") { test() }, lp(WRAP, WRAP, 0f, 0, 0, act.dp(8), 0))
        row.addView(act.btn("Daftar model") { models() })
        col.addView(row, lp(MATCH, WRAP, 0f, 0, 0, 0, act.dp(16)))

        col.addView(act.tv("Agen", 16f, C.text), lp(MATCH, WRAP, 0f, 0, 0, 0, act.dp(8)))
        col.addView(auto)
        col.addView(askRun)
        col.addView(act.tv("Maks. langkah per tugas", 12f, C.dim), lp(MATCH, WRAP, 0f, 0, act.dp(8), 0, 0))
        col.addView(steps, lp(MATCH, WRAP, 0f, 0, act.dp(4), 0, act.dp(10)))
        col.addView(act.tv("Instruksi tambahan", 12f, C.dim))
        col.addView(persona, lp(MATCH, WRAP, 0f, 0, act.dp(4), 0, act.dp(14)))
        col.addView(act.btn("Simpan", true) {
            commit()
            act.toast("Tersimpan")
        })
    }

    fun commit() {
        act.prefs.apiKey = key.text.toString().trim()
        val m = model.text.toString().trim()
        act.prefs.model = if (m.isEmpty()) "gemini-flash-latest" else m
        val n = steps.text.toString().trim().toIntOrNull() ?: 25
        act.prefs.maxSteps = if (n < 1) 1 else if (n > 100) 100 else n
        act.prefs.systemInstructions = persona.text.toString()
        act.prefs.autonomous = auto.isChecked
        act.prefs.askRun = askRun.isChecked
    }

    private fun test() {
        commit()
        val k = act.prefs.apiKey
        val m = act.prefs.model
        if (k.isEmpty()) {
            act.toast("Isi API key dulu")
            return
        }
        act.toast("Menguji…")
        Thread {
            val msg = try {
                Gemini.ping(k, m)
            } catch (e: Exception) {
                "Gagal: " + (e.message ?: e.toString())
            }
            act.runOnUiThread {
                AlertDialog.Builder(act).setMessage(msg).setPositiveButton("OK", null).show()
            }
        }.start()
    }

    private fun models() {
        commit()
        val k = act.prefs.apiKey
        if (k.isEmpty()) {
            act.toast("Isi API key dulu")
            return
        }
        act.toast("Memuat…")
        Thread {
            try {
                val list = Gemini.listModels(k)
                act.runOnUiThread {
                    if (list.isEmpty()) {
                        act.toast("Tidak ada model")
                    } else {
                        AlertDialog.Builder(act).setTitle("Pilih model")
                            .setItems(list.toTypedArray()) { _, which ->
                                model.setText(list[which])
                                commit()
                            }.show()
                    }
                }
            } catch (e: Exception) {
                act.runOnUiThread {
                    AlertDialog.Builder(act).setMessage("Gagal: " + (e.message ?: e.toString()))
                        .setPositiveButton("OK", null).show()
                }
            }
        }.start()
    }
}
