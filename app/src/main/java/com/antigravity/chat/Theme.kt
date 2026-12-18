package com.antigravity.chat

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/** Palet AMOLED: latar hitam murni, aksen biru-ungu-pink. */
object C {
    val bg: Int = Color.parseColor("#000000")
    val surface: Int = Color.parseColor("#0E0E12")
    val surface2: Int = Color.parseColor("#17171D")
    val line: Int = Color.parseColor("#1F1F28")
    val text: Int = Color.parseColor("#ECECF2")
    val dim: Int = Color.parseColor("#8B8B99")
    val faint: Int = Color.parseColor("#5C5C68")
    val blue: Int = Color.parseColor("#5B8CFF")
    val violet: Int = Color.parseColor("#9A6BFF")
    val pink: Int = Color.parseColor("#FF6BB5")
    val green: Int = Color.parseColor("#4ADE9A")
    val red: Int = Color.parseColor("#FF6B81")
    val userA: Int = Color.parseColor("#3347E0")
    val userB: Int = Color.parseColor("#7C3AED")
    val codeFg: Int = Color.parseColor("#D6D9F5")
    val codeBg: Int = Color.parseColor("#14141B")
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
fun Context.dpf(v: Float): Float = v * resources.displayMetrics.density

fun Context.shape(color: Int, radiusDp: Float, strokeColor: Int = 0, strokeDp: Float = 1f): GradientDrawable {
    val d = GradientDrawable()
    d.setColor(color)
    d.cornerRadius = dpf(radiusDp)
    if (strokeColor != 0) d.setStroke((dpf(strokeDp) + 0.5f).toInt().coerceAtLeast(1), strokeColor)
    return d
}

fun Context.oval(color: Int): GradientDrawable {
    val d = GradientDrawable()
    d.shape = GradientDrawable.OVAL
    d.setColor(color)
    return d
}

fun Context.accentGradient(radiusDp: Float, circle: Boolean = false): GradientDrawable {
    val d = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(C.blue, C.violet))
    if (circle) d.shape = GradientDrawable.OVAL else d.cornerRadius = dpf(radiusDp)
    return d
}

fun Context.ripple(content: Drawable, radiusDp: Float): RippleDrawable {
    val mask = GradientDrawable()
    mask.setColor(Color.WHITE)
    mask.cornerRadius = dpf(radiusDp)
    return RippleDrawable(ColorStateList.valueOf(Color.argb(40, 255, 255, 255)), content, mask)
}

fun lp(
    w: Int = MATCH, h: Int = WRAP, weight: Float = 0f,
    l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0
): LinearLayout.LayoutParams {
    val p = LinearLayout.LayoutParams(w, h, weight)
    p.setMargins(l, t, r, b)
    return p
}

/** Efek tekan: mengecil lalu memantul kembali. */
fun View.pressable(scale: Float = 0.94f) {
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                v.animate().setStartDelay(0).scaleX(scale).scaleY(scale).setDuration(90)
                    .setInterpolator(DecelerateInterpolator()).start()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                v.animate().setStartDelay(0).scaleX(1f).scaleY(1f).setDuration(260)
                    .setInterpolator(OvershootInterpolator(2.2f)).start()
            }
        }
        false
    }
}

/** Animasi masuk: geser sedikit dari bawah sambil memudar. */
fun View.enter(dyDp: Float = 14f, delay: Long = 0L, dur: Long = 320L) {
    alpha = 0f
    translationY = context.dpf(dyDp)
    animate().setStartDelay(delay).alpha(1f).translationY(0f).setDuration(dur)
        .setInterpolator(DecelerateInterpolator(1.7f)).start()
}
