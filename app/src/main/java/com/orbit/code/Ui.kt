package com.orbit.code

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

object C {
    val bg: Int = Color.parseColor("#0B0E14")
    val panel: Int = Color.parseColor("#131824")
    val panel2: Int = Color.parseColor("#1A2133")
    val line: Int = Color.parseColor("#252E44")
    val text: Int = Color.parseColor("#D8DEE9")
    val dim: Int = Color.parseColor("#7F8AA3")
    val accent: Int = Color.parseColor("#7AA2F7")
    val accentDim: Int = Color.parseColor("#22345E")
    val green: Int = Color.parseColor("#9ECE6A")
    val red: Int = Color.parseColor("#F7768E")
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun Context.bg(color: Int, radius: Int = 10, stroke: Int = 0): GradientDrawable {
    val d = GradientDrawable()
    d.setColor(color)
    d.cornerRadius = dp(radius).toFloat()
    if (stroke != 0) d.setStroke(dp(1), stroke)
    return d
}

fun Context.tv(text: String, size: Float = 14f, color: Int = C.text, mono: Boolean = false): TextView {
    val t = TextView(this)
    t.text = text
    t.textSize = size
    t.setTextColor(color)
    if (mono) t.typeface = Typeface.MONOSPACE
    return t
}

fun Context.btn(text: String, accent: Boolean = false, onClick: () -> Unit): TextView {
    val b = TextView(this)
    b.text = text
    b.textSize = 13f
    b.gravity = Gravity.CENTER
    b.setTextColor(if (accent) C.bg else C.text)
    b.background = bg(if (accent) C.accent else C.panel2, 10, if (accent) 0 else C.line)
    b.setPadding(dp(14), dp(9), dp(14), dp(9))
    b.setOnClickListener { onClick() }
    return b
}

fun Context.edit(hint: String, multi: Boolean = false, mono: Boolean = false): EditText {
    val e = EditText(this)
    e.hint = hint
    e.setHintTextColor(C.dim)
    e.setTextColor(C.text)
    e.textSize = 14f
    e.background = bg(C.panel, 10, C.line)
    e.setPadding(dp(12), dp(10), dp(12), dp(10))
    if (mono) e.typeface = Typeface.MONOSPACE
    if (multi) {
        e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        e.gravity = Gravity.TOP or Gravity.START
    } else {
        e.inputType = InputType.TYPE_CLASS_TEXT
        e.setSingleLine(true)
    }
    return e
}

fun lp(
    w: Int = MATCH, h: Int = WRAP, weight: Float = 0f,
    l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0
): LinearLayout.LayoutParams {
    val p = LinearLayout.LayoutParams(w, h, weight)
    p.setMargins(l, t, r, b)
    return p
}

fun Activity.promptText(title: String, initial: String, onOk: (String) -> Unit) {
    val et = EditText(this)
    et.setText(initial)
    et.setTextColor(C.text)
    et.setSingleLine(true)
    AlertDialog.Builder(this)
        .setTitle(title)
        .setView(et)
        .setPositiveButton("OK") { _, _ ->
            val v = et.text.toString().trim()
            if (v.isNotEmpty()) onOk(v)
        }
        .setNegativeButton("Batal", null)
        .show()
}
