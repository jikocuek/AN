package com.antigravity.chat

import android.app.AlertDialog
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** Setelan sebagai bottom sheet: geser untuk menutup, animasi naik dengan scrim. */
class SettingsSheet(private val act: MainActivity, private val onClosed: () -> Unit) {
    private val dlg = Dialog(act, android.R.style.Theme_Translucent_NoTitleBar)
    private val root = FrameLayout(act)
    private val scrim = View(act)
    private val sheet = LinearLayout(act)
    private var closing = false

    private val key = edit("API key Gemini (aistudio.google.com)", true)
    private val model = edit("gemini-flash-latest", true)
    private val persona = edit("Opsional: gaya jawab, peran, bahasa…", false)
    private val fallback = Switch(act)
    private val fastSw = Switch(act)
    private val result = TextView(act)
    private val chipViews = ArrayList<TextView>()

    private fun d(v: Int) = act.dp(v)

    private fun edit(hint: String, mono: Boolean): EditText {
        val e = EditText(act)
        e.hint = hint
        e.setHintTextColor(C.faint)
        e.setTextColor(C.text)
        e.textSize = 14.5f
        e.background = act.shape(C.surface, 14f, C.line)
        e.setPadding(d(14), d(12), d(14), d(12))
        if (mono) e.typeface = Typeface.MONOSPACE
        e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        e.setSingleLine(true)
        return e
    }

    private fun label(text: String): TextView {
        val t = TextView(act)
        t.text = text.uppercase()
        t.textSize = 11f
        t.letterSpacing = 0.08f
        t.setTextColor(C.dim)
        return t
    }

    private fun pill(text: String, filled: Boolean, onClick: () -> Unit): TextView {
        val b = TextView(act)
        b.text = text
        b.textSize = 13.5f
        b.gravity = Gravity.CENTER
        b.setTextColor(Color.WHITE)
        b.background = if (filled) act.accentGradient(20f)
        else act.ripple(act.shape(C.surface2, 20f, C.line), 20f)
        b.setPadding(d(18), d(11), d(18), d(11))
        b.setOnClickListener { onClick() }
        b.pressable(0.95f)
        return b
    }

    private fun refreshChips() {
        val cur = model.text.toString().trim().removePrefix("models/")
        for (c in chipViews) {
            val on = c.text.toString() == cur
            c.setTextColor(if (on) Color.WHITE else C.dim)
            c.background = if (on) act.accentGradient(16f) else act.shape(C.surface, 16f, C.line)
        }
    }

    private fun build() {
        scrim.setBackgroundColor(Color.argb(170, 0, 0, 0))
        scrim.setOnClickListener { close() }
        root.addView(scrim, FrameLayout.LayoutParams(MATCH, MATCH))

        val r = act.dpf(28f)
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#0A0A0E"))
        bg.cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        bg.setStroke(1, C.line)
        sheet.background = bg
        sheet.orientation = LinearLayout.VERTICAL

        // pegangan geser
        val handleBox = FrameLayout(act)
        val handle = View(act)
        handle.background = act.shape(C.line, 3f)
        handleBox.addView(handle, FrameLayout.LayoutParams(d(40), d(5), Gravity.CENTER))
        handleBox.setOnTouchListener(dragListener())
        sheet.addView(handleBox, lp(MATCH, d(28)))

        val sv = ScrollView(act)
        sv.isVerticalScrollBarEnabled = false
        val col = LinearLayout(act)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(d(20), d(2), d(20), d(22))
        sv.addView(col, FrameLayout.LayoutParams(MATCH, WRAP))
        sheet.addView(sv, lp(MATCH, WRAP))

        // judul
        val head = LinearLayout(act)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.addView(LogoView(act), lp(d(30), d(30), 0f, 0, 0, d(12), 0))
        val tt = TextView(act)
        tt.text = "Setelan"
        tt.textSize = 20f
        tt.setTypeface(null, Typeface.BOLD)
        tt.setTextColor(C.text)
        head.addView(tt, lp(0, WRAP, 1f))
        col.addView(head, lp(MATCH, WRAP, 0f, 0, 0, 0, d(18)))

        key.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        key.setText(act.prefs.apiKey)
        model.setText(act.prefs.model)
        persona.setSingleLine(false)
        persona.minLines = 3
        persona.maxLines = 6
        persona.gravity = Gravity.TOP or Gravity.START
        persona.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        persona.setText(act.prefs.systemInstructions)

        col.addView(label("API key"))
        col.addView(key, lp(MATCH, WRAP, 0f, 0, d(6), 0, d(16)))

        col.addView(label("Model"))
        col.addView(model, lp(MATCH, WRAP, 0f, 0, d(6), 0, d(8)))
        val chipScroll = HorizontalScrollView(act)
        chipScroll.isHorizontalScrollBarEnabled = false
        val chipRow = LinearLayout(act)
        chipRow.orientation = LinearLayout.HORIZONTAL
        for (m in listOf("gemini-flash-latest", "gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.5-pro")) {
            val c = TextView(act)
            c.text = m
            c.textSize = 12f
            c.typeface = Typeface.MONOSPACE
            c.setPadding(d(12), d(8), d(12), d(8))
            c.setOnClickListener {
                model.setText(m)
                refreshChips()
            }
            c.pressable(0.94f)
            chipViews.add(c)
            chipRow.addView(c, lp(WRAP, WRAP, 0f, 0, 0, d(8), 0))
        }
        chipScroll.addView(chipRow)
        col.addView(chipScroll, lp(MATCH, WRAP, 0f, 0, 0, 0, d(14)))
        model.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                refreshChips()
            }
        })
        refreshChips()

        val btnRow = LinearLayout(act)
        btnRow.orientation = LinearLayout.HORIZONTAL
        btnRow.addView(pill("Uji koneksi", false) { test() }, lp(WRAP, WRAP, 0f, 0, 0, d(8), 0))
        btnRow.addView(pill("Daftar model", false) { listModels() }, lp(WRAP, WRAP))
        col.addView(btnRow, lp(MATCH, WRAP, 0f, 0, 0, 0, d(8)))

        result.textSize = 13f
        result.visibility = View.GONE
        result.setLineSpacing(act.dpf(2f), 1f)
        col.addView(result, lp(MATCH, WRAP, 0f, 0, d(2), 0, d(8)))

        // fallback otomatis
        val fbRow = LinearLayout(act)
        fbRow.orientation = LinearLayout.HORIZONTAL
        fbRow.gravity = Gravity.CENTER_VERTICAL
        fbRow.background = act.shape(C.surface, 14f, C.line)
        fbRow.setPadding(d(14), d(12), d(10), d(12))
        val fbCol = LinearLayout(act)
        fbCol.orientation = LinearLayout.VERTICAL
        val fbT = TextView(act)
        fbT.text = "Model cadangan otomatis"
        fbT.textSize = 14.5f
        fbT.setTextColor(C.text)
        val fbS = TextView(act)
        fbS.text = "Saat HTTP 503 (server sibuk) terus berlanjut, pindah ke model lain."
        fbS.textSize = 12f
        fbS.setTextColor(C.dim)
        fbCol.addView(fbT)
        fbCol.addView(fbS, lp(MATCH, WRAP, 0f, 0, d(2), 0, 0))
        fallback.isChecked = act.prefs.fallback
        fbRow.addView(fbCol, lp(0, WRAP, 1f, 0, 0, d(10), 0))
        fbRow.addView(fallback, lp(WRAP, WRAP))
        col.addView(fbRow, lp(MATCH, WRAP, 0f, 0, d(6), 0, d(16)))

        val fRow = LinearLayout(act)
        fRow.orientation = LinearLayout.HORIZONTAL
        fRow.gravity = Gravity.CENTER_VERTICAL
        fRow.background = act.shape(C.surface, 14f, C.line)
        fRow.setPadding(d(14), d(12), d(10), d(12))
        val fCol = LinearLayout(act)
        fCol.orientation = LinearLayout.VERTICAL
        val fT = TextView(act)
        fT.text = "Mode cepat"
        fT.textSize = 14.5f
        fT.setTextColor(C.text)
        val fS = TextView(act)
        fS.text = "Jawaban mulai lebih cepat (tanpa berpikir panjang). Matikan untuk soal sulit."
        fS.textSize = 12f
        fS.setTextColor(C.dim)
        fCol.addView(fT)
        fCol.addView(fS, lp(MATCH, WRAP, 0f, 0, d(2), 0, 0))
        fastSw.isChecked = act.prefs.fast
        fRow.addView(fCol, lp(0, WRAP, 1f, 0, 0, d(10), 0))
        fRow.addView(fastSw, lp(WRAP, WRAP))
        col.addView(fRow, lp(MATCH, WRAP, 0f, 0, 0, 0, d(16)))

        col.addView(label("Instruksi tambahan"))
        col.addView(persona, lp(MATCH, WRAP, 0f, 0, d(6), 0, d(20)))

        val done = pill("Selesai", true) { close() }
        col.addView(done, lp(MATCH, WRAP))

        val ver = TextView(act)
        ver.text = "Antigravity 3.1"
        ver.textSize = 11f
        ver.setTextColor(C.faint)
        ver.gravity = Gravity.CENTER
        col.addView(ver, lp(MATCH, WRAP, 0f, 0, d(14), 0, 0))

        val sp = FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM)
        sp.topMargin = d(48)
        root.addView(sheet, sp)
    }

    private fun dragListener(): View.OnTouchListener {
        var startY = 0f
        return View.OnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startY = e.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    sheet.translationY = (e.rawY - startY).coerceAtLeast(0f)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (sheet.translationY > d(110)) {
                        close()
                    } else {
                        sheet.animate().translationY(0f).setDuration(220)
                            .setInterpolator(DecelerateInterpolator(2f)).start()
                    }
                    true
                }
                else -> false
            }
        }
    }

    fun show() {
        build()
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        dlg.setContentView(root)
        dlg.setCancelable(false)
        dlg.setOnKeyListener { _, code, ev ->
            if (code == KeyEvent.KEYCODE_BACK && ev.action == KeyEvent.ACTION_UP) {
                close()
                true
            } else false
        }
        dlg.setOnDismissListener { onClosed() }
        val w = dlg.window
        if (w != null) {
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setLayout(MATCH, MATCH)
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            w.navigationBarColor = Color.BLACK
        }
        root.fitsSystemWindows = true
        dlg.show()

        scrim.alpha = 0f
        scrim.animate().alpha(1f).setDuration(260).start()
        sheet.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                sheet.viewTreeObserver.removeOnPreDrawListener(this)
                sheet.translationY = sheet.height.toFloat()
                sheet.animate().translationY(0f).setDuration(360)
                    .setInterpolator(DecelerateInterpolator(2.2f)).start()
                return true
            }
        })
    }

    private fun commit() {
        act.prefs.apiKey = key.text.toString().trim()
        val m = model.text.toString().trim().removePrefix("models/")
        act.prefs.model = if (m.isEmpty()) Prefs.DEFAULT_MODEL else m
        act.prefs.fallback = fallback.isChecked
        act.prefs.fast = fastSw.isChecked
        act.prefs.systemInstructions = persona.text.toString()
    }

    private fun close() {
        if (closing) return
        closing = true
        commit()
        scrim.animate().alpha(0f).setDuration(220).start()
        sheet.animate().translationY(sheet.height.toFloat()).setDuration(260)
            .setInterpolator(AccelerateInterpolator(1.6f))
            .withEndAction { dlg.dismiss() }.start()
    }

    private fun showResult(text: String, ok: Boolean) {
        result.text = text
        result.setTextColor(if (ok) C.green else C.red)
        if (result.visibility != View.VISIBLE) {
            result.visibility = View.VISIBLE
            result.enter(4f, 0, 220)
        }
    }

    private fun test() {
        commit()
        val k = act.prefs.apiKey
        if (k.isEmpty()) {
            showResult("Isi API key dulu.", false)
            return
        }
        showResult("Menguji koneksi…", true)
        val chain = act.prefs.modelChain()
        Thread {
            var msg: String
            var ok = true
            try {
                msg = Gemini.ping(k, chain, act.prefs.fast)
            } catch (e: Exception) {
                msg = "Gagal: " + Gemini.friendly(e)
                ok = false
            }
            act.runOnUiThread { showResult(msg, ok) }
        }.start()
    }

    private fun listModels() {
        commit()
        val k = act.prefs.apiKey
        if (k.isEmpty()) {
            showResult("Isi API key dulu.", false)
            return
        }
        showResult("Memuat daftar model…", true)
        Thread {
            try {
                val list = Gemini.listModels(k)
                act.runOnUiThread {
                    if (list.isEmpty()) {
                        showResult("Tidak ada model tersedia.", false)
                    } else {
                        result.visibility = View.GONE
                        AlertDialog.Builder(act).setTitle("Pilih model")
                            .setItems(list.toTypedArray()) { _, which ->
                                model.setText(list[which])
                                refreshChips()
                            }.show()
                    }
                }
            } catch (e: Exception) {
                act.runOnUiThread { showResult("Gagal: " + Gemini.friendly(e), false) }
            }
        }.start()
    }
}
