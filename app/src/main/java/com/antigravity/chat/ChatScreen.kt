package com.antigravity.chat

import android.animation.ArgbEvaluator
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Layar chat tunggal: header, daftar pesan, dan kolom input. */
class ChatScreen(private val act: MainActivity) : LinearLayout(act) {
    private val ui = Handler(Looper.getMainLooper())
    private val messages = ArrayList<Msg>()

    // header
    private val logo = LogoView(act)
    private val title = TextView(act)
    private val subtitle = TextView(act)
    private val dot = View(act)
    private var dotPulse: ObjectAnimator? = null

    // daftar pesan
    private val scroll = ScrollView(act)
    private val list = LinearLayout(act)
    private val stage = FrameLayout(act)
    private val empty = LinearLayout(act)
    private val emptyViews = ArrayList<View>()
    private val fab = FrameLayout(act)
    private var fabShown = false
    private val toastPill = TextView(act)

    // input
    private val input = EditText(act)
    private val pillBg = act.shape(C.surface, 26f, C.line)
    private val sendBtn = FrameLayout(act)
    private val sendIcon = IconView(act, IconView.ARROW_UP, Color.WHITE, 2.2f)

    // status berjalan
    private var running = false
    private var runId = 0
    private var call: ChatCall? = null
    private var currentBubble: AiBubble? = null
    private var lastAi: AiBubble? = null
    private val buf = StringBuilder()
    private var gotText = false
    private var flushQueued = false
    private var usedModel = ""
    private var stick = true

    private val flush = Runnable {
        flushQueued = false
        currentBubble?.render(buf.toString(), true)
    }

    private fun d(v: Int) = act.dp(v)

    init {
        orientation = VERTICAL
        setBackgroundColor(C.bg)
        buildHeader()
        buildStage()
        buildInput()
        messages.addAll(act.store.load())
        restore()
        setIdle()
        updateSendState()
    }

    // ------------------------------------------------------------ pembangunan UI

    private fun gradientText(tv: TextView) {
        val w = tv.paint.measureText(tv.text.toString())
        tv.paint.shader = LinearGradient(
            0f, 0f, w, 0f, intArrayOf(C.blue, C.violet, C.pink), null, Shader.TileMode.CLAMP
        )
    }

    private fun iconButton(kind: Int, onClick: () -> Unit): FrameLayout {
        val f = FrameLayout(act)
        f.background = act.ripple(act.oval(Color.TRANSPARENT), 22f)
        f.addView(IconView(act, kind, C.text, 1.9f), FrameLayout.LayoutParams(d(22), d(22), Gravity.CENTER))
        f.setOnClickListener { onClick() }
        f.pressable(0.88f)
        return f
    }

    private fun buildHeader() {
        val h = LinearLayout(act)
        h.orientation = HORIZONTAL
        h.gravity = Gravity.CENTER_VERTICAL
        h.setPadding(d(16), 0, d(8), 0)
        h.addView(logo, lp(d(34), d(34), 0f, 0, 0, d(12), 0))

        val col = LinearLayout(act)
        col.orientation = VERTICAL
        title.text = "Antigravity"
        title.textSize = 18f
        title.setTypeface(null, Typeface.BOLD)
        gradientText(title)
        col.addView(title, lp(WRAP, WRAP))

        val sub = LinearLayout(act)
        sub.orientation = HORIZONTAL
        sub.gravity = Gravity.CENTER_VERTICAL
        sub.addView(dot, lp(d(7), d(7), 0f, 0, 0, d(6), 0))
        subtitle.textSize = 11.5f
        subtitle.setTextColor(C.dim)
        subtitle.isSingleLine = true
        subtitle.ellipsize = TextUtils.TruncateAt.END
        sub.addView(subtitle, lp(0, WRAP, 1f))
        col.addView(sub, lp(MATCH, WRAP, 0f, 0, d(1), 0, 0))
        h.addView(col, lp(0, WRAP, 1f))

        h.addView(iconButton(IconView.PLUS) { newChat() }, lp(d(44), d(44)))
        h.addView(iconButton(IconView.TUNE) { act.openSettings() }, lp(d(44), d(44)))
        addView(h, lp(MATCH, d(60)))

        val line = View(act)
        line.setBackgroundColor(Color.parseColor("#101015"))
        addView(line, lp(MATCH, 1))
    }

    private fun buildStage() {
        list.orientation = VERTICAL
        list.setPadding(d(16), d(14), d(16), d(22))
        scroll.addView(list, FrameLayout.LayoutParams(MATCH, WRAP))
        scroll.isVerticalScrollBarEnabled = false
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        stage.addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))

        buildEmpty()
        stage.addView(empty, FrameLayout.LayoutParams(MATCH, MATCH))

        // tombol "ke bawah"
        fab.background = act.shape(C.surface2, 20f, C.line)
        fab.addView(IconView(act, IconView.CHEVRON, C.text, 2f), FrameLayout.LayoutParams(d(20), d(20), Gravity.CENTER))
        fab.visibility = View.GONE
        fab.setOnClickListener {
            stick = true
            scroll.smoothScrollTo(0, (list.height - scroll.height).coerceAtLeast(0))
        }
        val fp = FrameLayout.LayoutParams(d(40), d(40), Gravity.BOTTOM or Gravity.END)
        fp.setMargins(0, 0, d(16), d(12))
        stage.addView(fab, fp)

        // pil info singkat ("Disalin")
        toastPill.textSize = 13f
        toastPill.setTextColor(C.text)
        toastPill.background = act.shape(C.surface2, 20f, C.line)
        toastPill.setPadding(d(16), d(8), d(16), d(8))
        toastPill.visibility = View.GONE
        val tp = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        tp.setMargins(0, 0, 0, d(14))
        stage.addView(toastPill, tp)

        scroll.setOnScrollChangeListener { _, _, y, _, _ ->
            val dist = list.bottom - (y + scroll.height)
            stick = dist < d(70)
            updateFab()
        }
        list.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, orr, ob ->
            if (stick && (b - t) != (ob - ot)) follow()
        }
        scroll.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, orr, ob ->
            if (stick && (b - t) != (ob - ot)) follow()
        }
        addView(stage, lp(MATCH, 0, 1f))
    }

    private fun follow() {
        scroll.scrollTo(0, (list.height - scroll.height).coerceAtLeast(0))
    }

    private fun buildEmpty() {
        empty.orientation = VERTICAL
        empty.gravity = Gravity.CENTER
        empty.setPadding(d(28), 0, d(28), d(24))

        val big = LogoView(act, true)
        empty.addView(big, lp(d(104), d(104)))
        emptyViews.add(big)

        val t = TextView(act)
        t.text = "Antigravity"
        t.textSize = 30f
        t.setTypeface(null, Typeface.BOLD)
        t.gravity = Gravity.CENTER
        gradientText(t)
        empty.addView(t, lp(MATCH, WRAP, 0f, 0, d(8), 0, 0))
        emptyViews.add(t)

        val s = TextView(act)
        s.text = "Tanya apa saja. Aku siap membantu."
        s.textSize = 15f
        s.setTextColor(C.dim)
        s.gravity = Gravity.CENTER
        empty.addView(s, lp(MATCH, WRAP, 0f, 0, d(6), 0, d(22)))
        emptyViews.add(s)

        val labels = listOf(
            "✨  Jelaskan cara kerja AI dengan sederhana",
            "💡  Beri 5 ide proyek akhir pekan",
            "🧑‍💻  Bantu aku debug kode",
            "✍️  Tulis email profesional singkat"
        )
        val prompts = listOf(
            "Jelaskan cara kerja AI dengan sederhana",
            "Beri 5 ide proyek akhir pekan",
            "Bantu aku debug kode. Tanyakan dulu kodenya.",
            "Tulis contoh email profesional singkat untuk meminta jadwal rapat"
        )
        for (i in labels.indices) {
            val c = TextView(act)
            c.text = labels[i]
            c.textSize = 14f
            c.setTextColor(C.text)
            c.gravity = Gravity.CENTER
            c.background = act.ripple(act.shape(C.surface, 20f, C.line), 20f)
            c.setPadding(d(18), d(11), d(18), d(11))
            val p = prompts[i]
            c.setOnClickListener { send(p) }
            c.pressable(0.96f)
            empty.addView(c, lp(WRAP, WRAP, 0f, 0, d(10), 0, 0))
            emptyViews.add(c)
        }
    }

    private fun buildInput() {
        val bar = LinearLayout(act)
        bar.orientation = VERTICAL
        bar.setPadding(d(12), d(8), d(12), d(8))

        val pill = LinearLayout(act)
        pill.orientation = HORIZONTAL
        pill.gravity = Gravity.BOTTOM
        pill.background = pillBg
        pill.setPadding(d(18), d(5), d(5), d(5))

        input.hint = "Pesan ke Antigravity"
        input.setHintTextColor(C.faint)
        input.setTextColor(C.text)
        input.textSize = 16f
        input.background = null
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        input.maxLines = 6
        input.setPadding(0, d(10), d(8), d(10))
        input.gravity = Gravity.CENTER_VERTICAL
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                updateSendState()
            }
        })
        input.setOnFocusChangeListener { _, focused ->
            val from = if (focused) C.line else C.violet
            val to = if (focused) C.violet else C.line
            val va = ValueAnimator.ofObject(ArgbEvaluator(), from, to)
            va.duration = 240
            va.addUpdateListener { pillBg.setStroke(d(1), it.animatedValue as Int) }
            va.start()
        }

        sendBtn.background = act.accentGradient(0f, true)
        sendBtn.addView(sendIcon, FrameLayout.LayoutParams(d(24), d(24), Gravity.CENTER))
        sendBtn.alpha = 0.35f
        sendBtn.setOnClickListener { if (running) stop() else send(input.text.toString()) }
        sendBtn.pressable(0.9f)

        pill.addView(input, lp(0, WRAP, 1f))
        pill.addView(sendBtn, lp(d(42), d(42)))
        bar.addView(pill, lp(MATCH, WRAP))

        val hint = TextView(act)
        hint.text = "Antigravity bisa keliru. Periksa info penting."
        hint.textSize = 10.5f
        hint.setTextColor(C.faint)
        hint.gravity = Gravity.CENTER
        bar.addView(hint, lp(MATCH, WRAP, 0f, 0, d(6), 0, 0))
        addView(bar, lp(MATCH, WRAP))
    }

    // ------------------------------------------------------------ status & animasi kecil

    private fun setState(text: String, busy: Boolean, error: Boolean = false) {
        subtitle.text = text
        val color = if (error) C.red else if (busy) C.violet else C.green
        dot.background = act.oval(color)
        dotPulse?.cancel()
        dotPulse = null
        dot.alpha = 1f
        if (busy) {
            val a = ObjectAnimator.ofFloat(dot, View.ALPHA, 1f, 0.25f)
            a.duration = 650
            a.repeatCount = ValueAnimator.INFINITE
            a.repeatMode = ValueAnimator.REVERSE
            a.start()
            dotPulse = a
        }
        logo.thinking = busy && !gotText
        logo.setActive(busy)
    }

    private fun setIdle() {
        val m = if (usedModel.isNotEmpty()) usedModel else act.prefs.modelChain().first()
        setState("Siap · $m", false)
    }

    fun onSettingsChanged() {
        usedModel = ""
        if (!running) setIdle()
    }

    private fun updateSendState() {
        val active = running || input.text.toString().isNotBlank()
        val target = if (active) 1f else 0.35f
        if (sendBtn.alpha != target) {
            sendBtn.animate().setStartDelay(0).alpha(target).setDuration(160).start()
        }
        val want = if (running) IconView.STOP else IconView.ARROW_UP
        if (sendIcon.kind != want) {
            sendIcon.set(want)
            sendIcon.scaleX = 0.4f
            sendIcon.scaleY = 0.4f
            sendIcon.animate().setStartDelay(0).scaleX(1f).scaleY(1f).setDuration(260)
                .setInterpolator(OvershootInterpolator(2.4f)).start()
        }
    }

    private fun updateFab() {
        val want = !stick && messages.isNotEmpty()
        if (want == fabShown) return
        fabShown = want
        fab.animate().cancel()
        if (want) {
            fab.visibility = View.VISIBLE
            fab.alpha = 0f
            fab.scaleX = 0.6f
            fab.scaleY = 0.6f
            fab.animate().setStartDelay(0).alpha(1f).scaleX(1f).scaleY(1f).setDuration(220)
                .setInterpolator(OvershootInterpolator()).start()
        } else {
            fab.animate().setStartDelay(0).alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(160)
                .withEndAction { if (!fabShown) fab.visibility = View.GONE }.start()
        }
    }

    fun flash(msg: String) {
        toastPill.animate().cancel()
        toastPill.text = msg
        toastPill.visibility = View.VISIBLE
        toastPill.alpha = 0f
        toastPill.translationY = act.dpf(10f)
        toastPill.animate().setStartDelay(0).alpha(1f).translationY(0f).setDuration(200)
            .withEndAction {
                toastPill.animate().setStartDelay(1100).alpha(0f).translationY(act.dpf(6f)).setDuration(240)
                    .withEndAction { toastPill.visibility = View.GONE }.start()
            }.start()
    }

    private fun showEmpty() {
        empty.animate().cancel()
        empty.alpha = 1f
        empty.visibility = View.VISIBLE
        for ((i, v) in emptyViews.withIndex()) v.enter(18f, 70L * i, 440L)
    }

    private fun hideEmpty() {
        if (empty.visibility != View.VISIBLE) return
        empty.animate().cancel()
        empty.animate().setStartDelay(0).alpha(0f).setDuration(180)
            .withEndAction { empty.visibility = View.GONE }.start()
    }

    // ------------------------------------------------------------ daftar pesan

    private fun addRow(v: View, animate: Boolean) {
        list.addView(v, lp(MATCH, WRAP, 0f, 0, 0, 0, d(18)))
        if (animate) v.enter(16f, 0, 340)
    }

    private fun removeRow(v: View) {
        v.animate().setStartDelay(0).alpha(0f).setDuration(140).withEndAction { list.removeView(v) }.start()
    }

    private fun addUserView(text: String, animate: Boolean) {
        val row = LinearLayout(act)
        row.gravity = Gravity.END
        val tv = TextView(act)
        tv.text = text
        tv.textSize = 15.5f
        tv.setTextColor(Color.WHITE)
        tv.setLineSpacing(act.dpf(3f), 1f)
        tv.setPadding(d(16), d(11), d(16), d(11))
        val r = act.dpf(20f)
        val sm = act.dpf(6f)
        val g = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(C.userA, C.userB))
        g.cornerRadii = floatArrayOf(r, r, r, r, sm, sm, r, r)
        tv.background = g
        tv.maxWidth = (resources.displayMetrics.widthPixels * 0.8f).toInt()
        tv.setOnLongClickListener {
            act.copy(text, "Pesan disalin")
            true
        }
        row.addView(tv, lp(WRAP, WRAP))
        addRow(row, animate)
    }

    private fun restore() {
        if (messages.isEmpty()) {
            showEmpty()
            return
        }
        empty.visibility = View.GONE
        for (m in messages) {
            if (m.role == "user") {
                addUserView(m.text, false)
            } else {
                val b = AiBubble(act)
                b.render(m.text, false)
                b.finish(m.text) { regenerate(b) }
                lastAi?.hideRegen()
                lastAi = b
                addRow(b, false)
            }
        }
        scroll.post { follow() }
    }

    // ------------------------------------------------------------ alur kirim & balas

    private fun systemPrompt(): String {
        val sb = StringBuilder()
        sb.append("Kamu adalah Antigravity, asisten AI yang cerdas, ramah, dan ringkas. ")
        sb.append("Jawab dalam bahasa yang dipakai pengguna (default Bahasa Indonesia). ")
        sb.append("Gunakan Markdown seperlunya: **tebal**, daftar, dan blok kode dengan bahasa, misalnya ```kotlin. ")
        sb.append("Langsung ke inti, tidak bertele-tele. Bila tidak yakin, katakan terus terang.")
        val extra = act.prefs.systemInstructions.trim()
        if (extra.isNotEmpty()) sb.append("\n\nInstruksi pengguna:\n").append(extra)
        return sb.toString()
    }

    fun send(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || running) return
        if (act.prefs.apiKey.isBlank()) {
            flash("Isi API key dulu di Setelan")
            act.openSettings()
            return
        }
        hideEmpty()
        stick = true
        messages.add(Msg("user", text))
        addUserView(text, true)
        act.store.save(messages)
        input.setText("")
        reply()
    }

    private fun reply() {
        val id = ++runId
        running = true
        buf.setLength(0)
        gotText = false
        usedModel = ""
        stick = true
        lastAi?.hideRegen()

        val bubble = AiBubble(act)
        currentBubble = bubble
        addRow(bubble, true)
        bubble.showWaiting(true)
        bubble.setLive(true, true)
        setState("Berpikir…", true)
        updateSendState()

        val key = act.prefs.apiKey
        val models = act.prefs.modelChain()
        val system = systemPrompt()
        val contents = Gemini.contents(messages)
        val c = ChatCall()
        call = c

        Thread {
            try {
                Gemini.stream(key, models, system, contents, c, object : Gemini.Listener {
                    override fun onText(t: String) {
                        ui.post { if (id == runId) onChunk(bubble, t) }
                    }

                    override fun onStatus(s: String) {
                        ui.post {
                            if (id == runId && !gotText) {
                                bubble.setStatus(s)
                                setState(s, true)
                            }
                        }
                    }

                    override fun onModel(m: String) {
                        ui.post { if (id == runId) usedModel = m }
                    }
                })
                ui.post { if (id == runId) done(bubble, c.cancelled, null) }
            } catch (e: Exception) {
                ui.post { if (id == runId) done(bubble, c.cancelled, e) }
            }
        }.start()
    }

    private fun onChunk(b: AiBubble, t: String) {
        buf.append(t)
        if (!gotText) {
            gotText = true
            b.setLive(true, false)
            setState("Menulis…", true)
            b.render(buf.toString(), true)
            return
        }
        if (!flushQueued) {
            flushQueued = true
            ui.postDelayed(flush, 45)
        }
    }

    private fun done(b: AiBubble, cancelled: Boolean, err: Exception?) {
        ui.removeCallbacks(flush)
        flushQueued = false
        running = false
        call = null
        currentBubble = null
        b.showWaiting(false)
        b.setLive(false, false)
        val text = buf.toString().trim()
        if (err != null && !cancelled) {
            if (text.isNotEmpty()) b.render(text, false)
            b.showError(Gemini.friendly(err)) { retry(b) }
            setState("Gagal · ketuk Coba lagi", false, true)
        } else if (text.isEmpty()) {
            removeRow(b)
            setIdle()
        } else {
            b.render(text, false)
            messages.add(Msg("ai", text))
            act.store.save(messages)
            b.finish(text) { regenerate(b) }
            lastAi = b
            setIdle()
        }
        updateSendState()
    }

    private fun stop() {
        call?.cancel()
    }

    private fun retry(b: AiBubble) {
        if (running) return
        removeRow(b)
        reply()
    }

    private fun regenerate(b: AiBubble) {
        if (running) return
        if (messages.isNotEmpty() && messages[messages.size - 1].role == "ai") {
            messages.removeAt(messages.size - 1)
            act.store.save(messages)
        }
        lastAi = null
        removeRow(b)
        reply()
    }

    fun newChat() {
        if (messages.isEmpty() && !running) return
        call?.cancel()
        runId++
        ui.removeCallbacks(flush)
        flushQueued = false
        running = false
        currentBubble = null
        lastAi = null
        messages.clear()
        act.store.save(messages)
        list.removeAllViews()
        stick = true
        updateFab()
        showEmpty()
        setIdle()
        updateSendState()
    }

    fun shutdown() {
        call?.cancel()
    }
}
