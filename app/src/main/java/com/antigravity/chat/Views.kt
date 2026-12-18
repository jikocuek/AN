package com.antigravity.chat

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Logo Antigravity (desain orisinal): cincin terbuka dengan bola yang melayang bebas
 * keluar dari celahnya. Bisa beranimasi: bola mengambang, cincin berputar saat "berpikir".
 */
class LogoView(ctx: Context, autoStart: Boolean = false) : View(ctx) {
    var thinking: Boolean = false

    private val ring = Paint(Paint.ANTI_ALIAS_FLAG)
    private val orb = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()
    private val mx = Matrix()
    private var sweep: SweepGradient? = null
    private var t = 0f
    private var spin = 20f
    private var last = 0L
    private var anim: ValueAnimator? = null
    private var wantActive = autoStart

    init {
        ring.style = Paint.Style.STROKE
        ring.strokeCap = Paint.Cap.ROUND
    }

    fun setActive(on: Boolean) {
        wantActive = on
        if (on) startAnim() else stopAnim()
    }

    private fun startAnim() {
        if (anim != null || !isAttachedToWindow) return
        last = System.nanoTime()
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.duration = 1000
        a.repeatCount = ValueAnimator.INFINITE
        a.interpolator = LinearInterpolator()
        a.addUpdateListener {
            val now = System.nanoTime()
            val dt = (now - last) / 1_000_000_000f
            last = now
            t += dt * 2.2f
            spin += dt * (if (thinking) 260f else 22f)
            if (spin > 3600f) spin -= 3600f
            invalidate()
        }
        anim = a
        a.start()
    }

    private fun stopAnim() {
        anim?.cancel()
        anim = null
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (wantActive) startAnim()
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        anim = null
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val s = min(w, h).toFloat()
        val cx = w / 2f
        val cy = h / 2f + s * 0.06f
        sweep = SweepGradient(cx, cy, intArrayOf(C.blue, C.violet, C.pink, C.violet, C.blue), null)
        val orbR = s * 0.17f
        orb.shader = RadialGradient(
            -orbR * 0.3f, -orbR * 0.3f, orbR * 1.25f,
            intArrayOf(Color.WHITE, Color.parseColor("#FFC9E6")), null, Shader.TileMode.CLAMP
        )
        glow.shader = RadialGradient(
            0f, 0f, orbR * 2.8f,
            intArrayOf(Color.argb(150, 255, 107, 181), Color.argb(0, 255, 107, 181)), null, Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val s = min(w, h)
        if (s <= 0f) return
        val cx = w / 2f
        val cy = h / 2f + s * 0.06f
        val r = s * 0.30f
        val bob = if (wantActive) sin(t) * s * 0.03f else 0f
        val pulse = if (thinking) 0.5f + 0.5f * sin(t * 3f) else 0f

        ring.strokeWidth = s * 0.115f
        mx.setRotate(spin, cx, cy)
        sweep?.setLocalMatrix(mx)
        ring.shader = sweep
        oval.set(cx - r, cy - r, cx + r, cy + r)
        canvas.drawArc(oval, 310f, 280f, false, ring)

        val orbR = s * 0.17f
        val ox = cx
        val oy = cy - r * 1.05f + bob
        canvas.save()
        canvas.translate(ox, oy)
        glow.alpha = (190 + 65 * pulse).toInt().coerceAtMost(255)
        canvas.drawCircle(0f, 0f, orbR * 2.8f, glow)
        canvas.drawCircle(0f, 0f, orbR * (1f + 0.08f * pulse), orb)
        canvas.restore()
    }
}

/** Tiga titik "mengetik" dengan animasi gelombang. */
class TypingDots(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var t = 0f
    private var anim: ValueAnimator? = null
    private var last = 0L
    private val colors = intArrayOf(C.blue, C.violet, C.pink)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        last = System.nanoTime()
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.duration = 1000
        a.repeatCount = ValueAnimator.INFINITE
        a.interpolator = LinearInterpolator()
        a.addUpdateListener {
            val now = System.nanoTime()
            t += (now - last) / 1_000_000_000f * 6f
            last = now
            invalidate()
        }
        anim = a
        a.start()
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        anim = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val h = height / 2f
        val base = height * 0.26f
        val gap = width / 3f
        for (i in 0..2) {
            val k = 0.5f + 0.5f * sin(t - i * 0.9f)
            p.color = colors[i]
            p.alpha = (90 + 165 * k).toInt()
            canvas.drawCircle(gap * (i + 0.5f), h - k * base * 0.5f, base * (0.7f + 0.4f * k), p)
        }
    }
}

/** Ikon vektor kecil yang digambar lewat Canvas (tanpa aset gambar). */
class IconView(ctx: Context, var kind: Int, var tint: Int = C.text, private val strokeDp: Float = 2f) : View(ctx) {
    companion object {
        const val PLUS = 0
        const val TUNE = 1
        const val ARROW_UP = 2
        const val STOP = 3
        const val COPY = 4
        const val REFRESH = 5
        const val CHEVRON = 6
        const val CHECK = 7
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    fun set(newKind: Int, newTint: Int = tint) {
        kind = newKind
        tint = newTint
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val s = min(width, height).toFloat()
        if (s <= 0f) return
        val ox = (width - s) / 2f
        val oy = (height - s) / 2f
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        p.strokeWidth = context.dpf(strokeDp)
        p.color = tint
        fun x(f: Float) = ox + f * s
        fun y(f: Float) = oy + f * s

        when (kind) {
            PLUS -> {
                canvas.drawLine(x(.30f), y(.5f), x(.70f), y(.5f), p)
                canvas.drawLine(x(.5f), y(.30f), x(.5f), y(.70f), p)
            }
            TUNE -> {
                val ys = floatArrayOf(.32f, .5f, .68f)
                val ks = floatArrayOf(.64f, .36f, .58f)
                for (i in 0..2) {
                    canvas.drawLine(x(.24f), y(ys[i]), x(.76f), y(ys[i]), p)
                    p.style = Paint.Style.FILL
                    p.color = C.bg
                    canvas.drawCircle(x(ks[i]), y(ys[i]), s * 0.075f, p)
                    p.style = Paint.Style.STROKE
                    p.color = tint
                    canvas.drawCircle(x(ks[i]), y(ys[i]), s * 0.075f, p)
                }
            }
            ARROW_UP -> {
                canvas.drawLine(x(.5f), y(.72f), x(.5f), y(.30f), p)
                canvas.drawLine(x(.31f), y(.48f), x(.5f), y(.29f), p)
                canvas.drawLine(x(.69f), y(.48f), x(.5f), y(.29f), p)
            }
            STOP -> {
                p.style = Paint.Style.FILL
                rect.set(x(.34f), y(.34f), x(.66f), y(.66f))
                canvas.drawRoundRect(rect, s * 0.07f, s * 0.07f, p)
            }
            COPY -> {
                rect.set(x(.36f), y(.30f), x(.72f), y(.72f))
                canvas.drawRoundRect(rect, s * 0.07f, s * 0.07f, p)
                rect.set(x(.28f), y(.40f), x(.64f), y(.80f))
                p.color = C.bg
                p.style = Paint.Style.FILL
                canvas.drawRoundRect(rect, s * 0.07f, s * 0.07f, p)
                p.color = tint
                p.style = Paint.Style.STROKE
                canvas.drawRoundRect(rect, s * 0.07f, s * 0.07f, p)
            }
            REFRESH -> {
                val r = s * 0.22f
                val cx = x(.5f)
                val cy = y(.5f)
                rect.set(cx - r, cy - r, cx + r, cy + r)
                canvas.drawArc(rect, -50f, 280f, false, p)
                val a = Math.toRadians(230.0)
                val px = cx + r * cos(a).toFloat()
                val py = cy + r * sin(a).toFloat()
                val tx = -sin(a).toFloat()
                val ty = cos(a).toFloat()
                val len = s * 0.15f
                for (sign in intArrayOf(-1, 1)) {
                    val th = Math.toRadians(sign * 38.0)
                    val bx = -tx * cos(th).toFloat() + ty * sin(th).toFloat()
                    val by = -tx * sin(th).toFloat() - ty * cos(th).toFloat()
                    canvas.drawLine(px, py, px + bx * len, py + by * len, p)
                }
            }
            CHEVRON -> {
                canvas.drawLine(x(.30f), y(.42f), x(.5f), y(.62f), p)
                canvas.drawLine(x(.70f), y(.42f), x(.5f), y(.62f), p)
            }
            CHECK -> {
                canvas.drawLine(x(.28f), y(.52f), x(.44f), y(.68f), p)
                canvas.drawLine(x(.44f), y(.68f), x(.74f), y(.34f), p)
            }
        }
    }
}
