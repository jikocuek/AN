package com.antigravity.chat

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView

/** Blok kode dengan label bahasa, tombol Salin, dan gulir horizontal. */
class CodeBlockView(ctx: Context) : LinearLayout(ctx) {
    private val langTv = TextView(ctx)
    private val copyTv = TextView(ctx)
    private val codeTv = TextView(ctx)
    private var code = ""

    init {
        orientation = VERTICAL
        background = ctx.shape(C.codeBg, 14f, C.line)

        val head = LinearLayout(ctx)
        head.orientation = HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(ctx.dp(14), ctx.dp(6), ctx.dp(6), 0)
        langTv.setTextColor(C.dim)
        langTv.textSize = 11f
        langTv.typeface = Typeface.MONOSPACE
        langTv.letterSpacing = 0.06f
        copyTv.text = "Salin"
        copyTv.textSize = 12f
        copyTv.setTextColor(C.blue)
        copyTv.setPadding(ctx.dp(10), ctx.dp(8), ctx.dp(10), ctx.dp(8))
        copyTv.setOnClickListener { copy() }
        copyTv.pressable(0.9f)
        head.addView(langTv, lp(0, WRAP, 1f))
        head.addView(copyTv, lp(WRAP, WRAP))
        addView(head, lp(MATCH, WRAP))

        val hs = HorizontalScrollView(ctx)
        hs.isHorizontalScrollBarEnabled = false
        hs.overScrollMode = View.OVER_SCROLL_NEVER
        codeTv.typeface = Typeface.MONOSPACE
        codeTv.textSize = 12.5f
        codeTv.setTextColor(C.codeFg)
        codeTv.setPadding(ctx.dp(14), ctx.dp(2), ctx.dp(14), ctx.dp(14))
        hs.addView(codeTv, FrameLayout.LayoutParams(WRAP, WRAP))
        addView(hs, lp(MATCH, WRAP))
    }

    fun set(lang: String, newCode: String) {
        val l = if (lang.isBlank()) "kode" else lang.lowercase()
        if (langTv.text.toString() != l) langTv.text = l
        if (code != newCode) {
            code = newCode
            codeTv.text = newCode
        }
    }

    private fun copy() {
        (context as MainActivity).copy(code, "Kode disalin")
        copyTv.text = "Disalin ✓"
        postDelayed({ copyTv.text = "Salin" }, 1500)
    }
}

/** Satu jawaban AI: avatar logo, titik mengetik/status, isi Markdown, aksi, dan kartu error. */
class AiBubble(private val act: MainActivity) : LinearLayout(act) {
    private val logo = LogoView(act)
    private val col = LinearLayout(act)
    private val waitRow = LinearLayout(act)
    private val dots = TypingDots(act)
    private val status = TextView(act)
    private val body = LinearLayout(act)
    private val errorBox = LinearLayout(act)
    private val actions = LinearLayout(act)
    private val copyIcon = IconView(act, IconView.COPY, C.dim, 1.7f)
    private val regenIcon = IconView(act, IconView.REFRESH, C.dim, 1.7f)
    private val regenBox = FrameLayout(act)
    private val density = act.resources.displayMetrics.density
    private var waiting = false

    private fun d(v: Int) = act.dp(v)

    init {
        orientation = HORIZONTAL
        addView(logo, lp(d(28), d(28), 0f, 0, d(1), d(10), 0))

        col.orientation = VERTICAL
        addView(col, lp(0, WRAP, 1f, 0, 0, d(4), 0))

        waitRow.orientation = HORIZONTAL
        waitRow.gravity = Gravity.CENTER_VERTICAL
        waitRow.visibility = View.GONE
        waitRow.addView(dots, lp(d(34), d(18)))
        status.textSize = 12.5f
        status.setTextColor(C.dim)
        status.visibility = View.GONE
        waitRow.addView(status, lp(WRAP, WRAP, 0f, d(8), 0, 0, 0))
        col.addView(waitRow, lp(MATCH, d(28)))

        body.orientation = VERTICAL
        col.addView(body, lp(MATCH, WRAP))

        errorBox.visibility = View.GONE
        col.addView(errorBox, lp(MATCH, WRAP, 0f, 0, d(10), 0, 0))

        actions.orientation = HORIZONTAL
        actions.visibility = View.GONE
        actions.addView(iconBtn(copyIcon), lp(d(32), d(32), 0f, d(-6), 0, 0, 0))
        regenBox.addView(iconBtn(regenIcon), FrameLayout.LayoutParams(d(32), d(32)))
        actions.addView(regenBox, lp(d(32), d(32)))
        col.addView(actions, lp(MATCH, WRAP, 0f, 0, d(4), 0, 0))
    }

    private fun iconBtn(ic: IconView): FrameLayout {
        val f = FrameLayout(act)
        f.background = act.ripple(act.oval(Color.TRANSPARENT), 16f)
        f.addView(ic, FrameLayout.LayoutParams(d(18), d(18), Gravity.CENTER))
        f.pressable(0.85f)
        return f
    }

    fun showWaiting(on: Boolean) {
        if (waiting == on) return
        waiting = on
        waitRow.visibility = if (on) View.VISIBLE else View.GONE
        if (!on) status.visibility = View.GONE
    }

    fun setStatus(s: String) {
        status.text = s
        status.visibility = View.VISIBLE
    }

    fun setLive(on: Boolean, thinking: Boolean) {
        logo.thinking = thinking
        logo.setActive(on)
    }

    private fun newText(): TextView {
        val tv = TextView(act)
        tv.tag = "t"
        tv.textSize = 16f
        tv.setTextColor(C.text)
        tv.setLineSpacing(act.dpf(3.5f), 1f)
        return tv
    }

    private fun placeAt(i: Int, v: View) {
        if (i < body.childCount) body.removeViewAt(i)
        body.addView(v, i, lp(MATCH, WRAP, 0f, 0, if (i == 0) d(3) else d(10), 0, 0))
        if (i > 0) v.enter(6f, 0, 240)
    }

    /** Render ulang isi jawaban; dipakai berulang selama streaming. */
    fun render(src: String, streaming: Boolean) {
        if (src.isBlank()) return
        showWaiting(false)
        val blocks = Md.parse(src, density)
        val last = blocks.lastOrNull()
        if (streaming && last is Md.Block.Text) {
            val st = last.text.length
            last.text.append("▍")
            last.text.setSpan(ForegroundColorSpan(C.violet), st, last.text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        for ((i, b) in blocks.withIndex()) {
            val existing = if (i < body.childCount) body.getChildAt(i) else null
            if (b is Md.Block.Text) {
                val tv: TextView
                if (existing is TextView && existing.tag == "t") {
                    tv = existing
                } else {
                    tv = newText()
                    placeAt(i, tv)
                }
                tv.text = b.text
            } else if (b is Md.Block.Code) {
                val cv: CodeBlockView
                if (existing is CodeBlockView) {
                    cv = existing
                } else {
                    cv = CodeBlockView(act)
                    placeAt(i, cv)
                }
                cv.set(b.lang, b.code)
            }
        }
        while (body.childCount > blocks.size) body.removeViewAt(body.childCount - 1)
    }

    fun finish(text: String, onRegen: (() -> Unit)?) {
        (copyIcon.parent as View).setOnClickListener { act.copy(text, "Jawaban disalin") }
        if (onRegen != null) {
            (regenIcon.parent as View).setOnClickListener { onRegen() }
            regenBox.visibility = View.VISIBLE
        } else {
            regenBox.visibility = View.GONE
        }
        if (actions.visibility != View.VISIBLE) {
            actions.visibility = View.VISIBLE
            actions.enter(4f, 0, 240)
        }
    }

    fun hideRegen() {
        regenBox.visibility = View.GONE
    }

    fun showError(msg: String, onRetry: () -> Unit) {
        errorBox.removeAllViews()
        errorBox.orientation = VERTICAL
        errorBox.background = act.shape(Color.parseColor("#14080B"), 14f, Color.parseColor("#3A1822"))
        errorBox.setPadding(d(14), d(12), d(14), d(12))
        val m = TextView(act)
        m.text = msg
        m.textSize = 13.5f
        m.setTextColor(Color.parseColor("#FF9AAB"))
        m.setLineSpacing(act.dpf(2f), 1f)
        val b = TextView(act)
        b.text = "Coba lagi"
        b.textSize = 13f
        b.setTextColor(Color.WHITE)
        b.gravity = Gravity.CENTER
        b.background = act.accentGradient(16f)
        b.setPadding(d(18), d(8), d(18), d(8))
        b.setOnClickListener { onRetry() }
        b.pressable(0.92f)
        errorBox.addView(m, lp(MATCH, WRAP))
        errorBox.addView(b, lp(WRAP, WRAP, 0f, 0, d(10), 0, 0))
        errorBox.visibility = View.VISIBLE
        errorBox.enter(6f, 0, 260)
    }
}
