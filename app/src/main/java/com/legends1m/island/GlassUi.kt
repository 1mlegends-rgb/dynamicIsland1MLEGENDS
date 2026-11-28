package com.legends1m.island

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout

/** Animated colorful blobs behind the glass cards. */
class BlobBackground(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var t = 0f
    private val cols = intArrayOf(0xFF0A84FF.toInt(), 0xFFBF5AF2.toInt(), 0xFF30D158.toInt(), 0xFFFF375F.toInt())
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 22000; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }
    override fun onDraw(cv: Canvas) {
        cv.drawColor(0xFF05060A.toInt())
        val w = width.toFloat(); val h = height.toFloat()
        for (i in cols.indices) {
            val a = (t * 2.0 * Math.PI + i * 1.6)
            val cx = w * (0.5f + 0.40f * Math.cos(a).toFloat() * (if (i % 2 == 0) 1f else -0.8f))
            val cy = h * (0.12f + 0.24f * i) + h * 0.05f * Math.sin(a).toFloat()
            val r = w * 0.75f
            p.shader = RadialGradient(cx, cy, r, (cols[i] and 0x00FFFFFF) or 0x70000000, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            cv.drawCircle(cx, cy, r, p)
        }
    }
}

/** Frosted "liquid glass" card. */
class GlassCard(c: Context) : LinearLayout(c) {
    private val d = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = d * 1.2f }
    private val r = RectF()
    init { orientation = VERTICAL; setWillNotDraw(false) }
    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val rad = 24 * d
        r.set(0f, 0f, w, h)
        fill.shader = LinearGradient(0f, 0f, 0f, h, 0x30FFFFFF, 0x10FFFFFF, Shader.TileMode.CLAMP)
        cv.drawRoundRect(r, rad, rad, fill)
        line.shader = LinearGradient(0f, 0f, w, h, intArrayOf(0x99FFFFFF.toInt(), 0x12FFFFFF, 0x55FFFFFF), null, Shader.TileMode.CLAMP)
        r.inset(d * 0.6f, d * 0.6f)
        cv.drawRoundRect(r, rad, rad, line)
    }
}
