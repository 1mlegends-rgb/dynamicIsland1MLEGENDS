package com.legends1m.island

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.animation.LinearInterpolator

class WaveView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    var color = Color.GREEN
    var style = 0
    private val anim = ValueAnimator.ofFloat(0f, (Math.PI * 2).toFloat()).apply {
        duration = 900; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
        addUpdateListener { phase = it.animatedValue as Float; invalidate() }
    }
    var running = false
        set(v) { field = v; if (v) { if (!anim.isStarted) anim.start() } else anim.cancel(); invalidate() }

    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }

    override fun onDraw(cv: Canvas) {
        p.color = color
        val n = 5; val w = width.toFloat(); val h = height.toFloat()
        val bw = w / (n * 2f - 1)
        for (i in 0 until n) {
            val f = if (running) 0.3f + 0.7f * Math.abs(Math.sin((phase + i * 0.9f).toDouble())).toFloat() else 0.22f
            val bh = h * f; val x = i * bw * 2
            if (style == 1) cv.drawCircle(x + bw / 2, h / 2, bw / 2 + f * bw * 0.6f, p)
            else cv.drawRoundRect(x, (h - bh) / 2, x + bw, (h + bh) / 2, bw / 2, bw / 2, p)
        }
    }
}
