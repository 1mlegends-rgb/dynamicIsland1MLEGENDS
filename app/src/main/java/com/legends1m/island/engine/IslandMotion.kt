package com.legends1m.island.engine

import android.os.Handler
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce

/** مواصفات الـ springs (انظر ANIMATIONS.md / STATES.json). K = stiffness, D = damping ratio. */
class Spec(
    val wK: Float, val wD: Float, val hK: Float, val hD: Float,
    val rK: Float, val rD: Float, val bK: Float, val bD: Float,
    val delay: Long, val widthLeads: Boolean
)

object Specs {
    val EXPAND = Spec(380f, 0.72f, 330f, 0.74f, 300f, 0.90f, 520f, 0.60f, 30L, true)
    val COLLAPSE = Spec(560f, 0.86f, 600f, 0.86f, 420f, 0.95f, 520f, 0.60f, 30L, false)
    val MORPH = Spec(520f, 0.78f, 520f, 0.78f, 520f, 0.90f, 520f, 0.60f, 0L, true)
    val SHOW = Spec(450f, 0.85f, 450f, 0.85f, 450f, 0.85f, 450f, 0.85f, 0L, true)
    val HIDE = Spec(700f, 1.0f, 700f, 1.0f, 700f, 1.0f, 700f, 1.0f, 0L, true)
}

/** محرك فيزيائي مستقل: عرض/ارتفاع/نصف قطر/فقاعة، مع تنسيق ومقاطعة وسرعة ابتدائية. */
class IslandMotion(private val main: Handler, private val onFrame: () -> Unit) {
    var w = 0f; private set
    var h = 0f; private set
    var r = 0f; private set
    var bubble = 0f; private set

    private val hw = FloatValueHolder()
    private val hh = FloatValueHolder()
    private val hr = FloatValueHolder()
    private val hb = FloatValueHolder()
    private val sw = SpringAnimation(hw)
    private val sh = SpringAnimation(hh)
    private val sr = SpringAnimation(hr)
    private val sb = SpringAnimation(hb)
    private val all = listOf(sw, sh, sr, sb)
    private var inited = false
    private var pending: Runnable? = null

    init {
        for (a in all) {
            a.setSpring(SpringForce(0f).setStiffness(500f).setDampingRatio(0.8f))
            a.setMinimumVisibleChange(DynamicAnimation.MIN_VISIBLE_CHANGE_PIXELS)
        }
        sb.setMinimumVisibleChange(DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE)
        sw.addUpdateListener { _, v, _ -> w = v; onFrame() }
        sh.addUpdateListener { _, v, _ -> h = v; onFrame() }
        sr.addUpdateListener { _, v, _ -> r = v; onFrame() }
        sb.addUpdateListener { _, v, _ -> bubble = v; onFrame() }
    }

    fun cancel() {
        pending?.let { main.removeCallbacks(it) }
        pending = null
        for (a in all) if (a.isRunning) a.cancel()
    }

    /** ضبط مباشر بلا فيزياء (السحب التفاعلي أو أول إطار). */
    fun snap(nw: Float, nh: Float, nr: Float, nb: Float) {
        cancel()
        w = nw; h = nh; r = nr; bubble = nb
        hw.value = nw; hh.value = nh; hr.value = nr; hb.value = nb
        inited = true
        onFrame()
    }

    private fun cfg(a: SpringAnimation, k: Float, d: Float) { a.spring.setStiffness(k).setDampingRatio(d) }

    /** vw/vh: سرعة ابتدائية (px/s) عند الإفلات من سحب. */
    fun animateTo(tw: Float, th: Float, tr: Float, tb: Float, spec: Spec, speed: Int, vw: Float = 0f, vh: Float = 0f) {
        if (!inited) { snap(tw, th, tr, tb); return }
        pending?.let { main.removeCallbacks(it) }
        pending = null
        val m = (250f + speed * 7f) / 600f
        cfg(sw, spec.wK * m, spec.wD); cfg(sh, spec.hK * m, spec.hD)
        cfg(sr, spec.rK * m, spec.rD); cfg(sb, spec.bK * m, spec.bD)
        val startW: () -> Unit = {
            if (vw != 0f && !sw.isRunning) sw.setStartVelocity(vw)
            sw.animateToFinalPosition(tw)
        }
        val startH: () -> Unit = {
            if (vh != 0f && !sh.isRunning) sh.setStartVelocity(vh)
            sh.animateToFinalPosition(th)
        }
        sr.animateToFinalPosition(tr)
        sb.animateToFinalPosition(tb)
        val lead = if (spec.widthLeads) startW else startH
        val follow = if (spec.widthLeads) startH else startW
        lead()
        if (spec.delay > 0) {
            val run = Runnable { pending = null; follow() }
            pending = run
            main.postDelayed(run, spec.delay)
        } else follow()
    }
}
