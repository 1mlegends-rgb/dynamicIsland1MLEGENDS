package com.legends1m.island

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.view.*
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import com.legends1m.island.engine.*

class IslandView(c: Context, private val onSize: (Int, Int) -> Unit, private val onAction: (String) -> Unit) : FrameLayout(c) {
    private class Geo(val w: Int, val h: Int, val r: Float)

    private val d = resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()
    private val main = Handler(Looper.getMainLooper())
    private val motion = IslandMotion(main) { push() }
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = d }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val maskPath = Path()
    private val bubblePath = Path()
    private val layerA = ContentLayer(c, onAction)
    private val layerB = ContentLayer(c, onAction)
    private var front = layerA
    private var back = layerB

    var state = IslandState.IDLE; private set
    private var primary: LiveActivity? = null
    private var secondary: LiveActivity? = null
    private var shownKey: String? = null
    private var edgeH = -1

    // gesture state
    private val slop = ViewConfiguration.get(c).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private var longFired = false
    private var inBubble = false
    private var vt: VelocityTracker? = null
    private var dragToExp = false
    private var dragFromG: Geo? = null
    private var dragToG: Geo? = null
    private var dragP = 0f
    private var dragLayer: ContentLayer? = null
    private var pendingVy = 0f
    private var lastTapT = 0L
    private val longR = Runnable {
        longFired = true
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        onAction("open")
    }
    private val tapR = Runnable { onAction("tap") }

    init {
        layoutDirection = LAYOUT_DIRECTION_LTR
        setWillNotDraw(false)
        addView(layerA, LayoutParams(1, 1, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        addView(layerB, LayoutParams(1, 1, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        layerA.alpha = 0f; layerB.alpha = 0f
    }

    private fun isDark() = Prefs.i("theme", 0) != 2
    private fun fg() = if (isDark()) Color.WHITE else Color.BLACK
    private fun bd() = dp(Prefs.i("h", 34))

    private fun geom(s: IslandState, a: LiveActivity?): Geo {
        val bw = dp(Prefs.i("w", 126)); val bh = dp(Prefs.i("h", 34))
        val rmax = dp(44) * Prefs.i("r", 100) / 100f
        return when (s) {
            IslandState.HIDDEN -> Geo(1, 1, 0f)
            IslandState.IDLE -> if (Prefs.b("f_idle")) Geo(bw, bh, Math.min(bh / 2f, rmax)) else Geo(1, 1, 0f)
            IslandState.COMPACT, IslandState.COMPACT_BUBBLE -> Geo(bw + dp(96), bh, Math.min(bh / 2f, rmax))
            IslandState.EXPANDED -> {
                var h = dp(76)
                if (a != null && a.controls.isNotEmpty()) h += dp(48)
                if (a != null && a.prog >= 0) h += dp(12)
                h = Math.max(h, dp(96))
                Geo(dp(350), h, Math.min(h / 2f, rmax))
            }
        }
    }

    private fun specFor(p: IslandState, n: IslandState): Spec = when {
        n == IslandState.HIDDEN -> Specs.HIDE
        p == IslandState.HIDDEN -> Specs.SHOW
        n == IslandState.EXPANDED && p != IslandState.EXPANDED -> Specs.EXPAND
        p == IslandState.EXPANDED && n != IslandState.EXPANDED -> Specs.COLLAPSE
        else -> Specs.MORPH
    }

    private fun push() {
        val extra = 2f * (dp(8) + bd()) * motion.bubble.coerceIn(0f, 1.2f)
        onSize((motion.w + extra).toInt().coerceAtLeast(1), motion.h.toInt().coerceAtLeast(1))
        invalidate()
    }

    fun refreshStyle() { edgeH = -1; invalidate() }

    /** نقطة الدخول الوحيدة من الـ Service: الحالة + primary + secondary. */
    fun bind(s: IslandState, p: LiveActivity?, sec: LiveActivity?) {
        val prev = state
        state = s; primary = p; secondary = sec
        val exp = s == IslandState.EXPANDED
        val g = geom(s, p)
        val live = s == IslandState.COMPACT || s == IslandState.COMPACT_BUBBLE || s == IslandState.EXPANDED
        if (live && p != null) {
            val key = "${p.id}|${p.kind}|$exp"
            if (key != shownKey) { shownKey = key; crossfade(p, exp, g) }
            else { front.bind(p, exp, fg()); front.setSize(g.w, g.h) }
        } else if (shownKey != null) {
            shownKey = null; fadeOut()
        }
        alpha = if (s == IslandState.HIDDEN || (s == IslandState.IDLE && !Prefs.b("f_idle"))) 0f else 1f
        val tb = if (s == IslandState.COMPACT_BUBBLE) 1f else 0f
        val v = pendingVy; pendingVy = 0f
        val dh = g.h - motion.h
        val vw = if (v != 0f && Math.abs(dh) > 1f) v * (g.w - motion.w) / dh else 0f
        motion.animateTo(g.w.toFloat(), g.h.toFloat(), g.r, tb, specFor(prev, s), Prefs.i("speed", 50), vw, v)
    }

    // ---------- Content morphing ----------
    private fun crossfade(p: LiveActivity, exp: Boolean, g: Geo) {
        val old = front; val nw = back
        front = nw; back = old
        old.cancelAnims()
        old.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f).setDuration(110).start()
        nw.cancelAnims()
        nw.bind(p, exp, fg()); nw.setSize(g.w, g.h)
        nw.alpha = 0f; nw.scaleX = 0.9f; nw.scaleY = 0.9f
        main.postDelayed({ springIn(nw) }, 60)
    }

    private fun springIn(v: ContentLayer) {
        for (prop in listOf(DynamicAnimation.ALPHA, DynamicAnimation.SCALE_X, DynamicAnimation.SCALE_Y)) {
            val sa = SpringAnimation(v, prop, 1f)
            if (prop === DynamicAnimation.ALPHA) sa.spring.setStiffness(700f).setDampingRatio(1f)
            else sa.spring.setStiffness(500f).setDampingRatio(0.65f)
            v.springs.add(sa)
            sa.start()
        }
    }

    private fun fadeOut() {
        for (l in listOf(layerA, layerB)) { l.cancelAnims(); l.animate().alpha(0f).setDuration(120).start() }
    }

    // ---------- Drawing ----------
    private fun bubbleGeo(): Triple<Float, Float, Float> {
        val bdp = bd().toFloat()
        val left = (width - motion.w) / 2f
        return Triple(left + motion.w + dp(8) + bdp / 2f, bdp / 2f, bdp / 2f)
    }

    override fun onDraw(cv: Canvas) {
        val mw = motion.w; val mh = motion.h
        val left = (width - mw) / 2f
        val rad = Math.min(motion.r, Math.min(mw, mh) / 2f)
        rect.set(left, 0f, left + mw, mh)
        bg.color = if (isDark()) Color.BLACK else Color.WHITE
        bg.alpha = 255 * Prefs.i("alpha", 100) / 100
        cv.drawRoundRect(rect, rad, rad, bg)
        val a = primary
        if (a != null && (state == IslandState.COMPACT || state == IslandState.COMPACT_BUBBLE || state == IslandState.EXPANDED)) {
            glow.shader = RadialGradient(left + mw / 2, mh, Math.max(1f, mw * 0.6f), (a.accent and 0x00FFFFFF) or 0x30000000, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            cv.drawRoundRect(rect, rad, rad, glow)
        }
        val hi = mh.toInt()
        if (edgeH != hi) {
            edgeH = hi
            edge.shader = LinearGradient(0f, 0f, 0f, mh, intArrayOf(0x77FFFFFF, 0x0AFFFFFF, 0x30FFFFFF), null, Shader.TileMode.CLAMP)
            sheen.shader = LinearGradient(0f, 0f, 0f, mh * 0.6f, 0x26FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        }
        cv.drawRoundRect(rect, rad, rad, sheen)
        rect.inset(d / 2, d / 2)
        cv.drawRoundRect(rect, rad, rad, edge)
        val sec = secondary
        if (sec != null && motion.bubble > 0.02f) drawBubble(cv, sec)
    }

    private fun drawBubble(cv: Canvas, sec: LiveActivity) {
        val (cx, cy, r0) = bubbleGeo()
        val r = r0 * motion.bubble.coerceIn(0f, 1.15f)
        bubblePaint.color = if (isDark()) Color.BLACK else Color.WHITE
        cv.drawCircle(cx, cy, r, bubblePaint)
        ringPaint.color = (sec.accent and 0x00FFFFFF) or 0x99000000.toInt()
        ringPaint.strokeWidth = d * 1.5f
        cv.drawCircle(cx, cy, Math.max(0f, r - d), ringPaint)
        val ic = sec.icon
        if (ic != null) {
            val ins = (r * 0.62f).toInt()
            ic.setBounds((cx - ins).toInt(), (cy - ins).toInt(), (cx + ins).toInt(), (cy + ins).toInt())
            cv.save()
            bubblePath.reset(); bubblePath.addCircle(cx, cy, r * 0.62f, Path.Direction.CW)
            cv.clipPath(bubblePath)
            ic.draw(cv)
            cv.restore()
        } else if (sec.glyph.isNotEmpty()) {
            textPaint.textSize = r * 0.9f
            textPaint.textAlign = Paint.Align.CENTER
            cv.drawText(sec.glyph, cx, cy + textPaint.textSize * 0.33f, textPaint)
        }
    }

    override fun dispatchDraw(cv: Canvas) {
        val mw = motion.w; val mh = motion.h
        val left = (width - mw) / 2f
        val rad = Math.min(motion.r, Math.min(mw, mh) / 2f)
        maskPath.reset()
        maskPath.addRoundRect(left, 0f, left + mw, mh, rad, rad, Path.Direction.CW)
        cv.save()
        cv.clipPath(maskPath)
        super.dispatchDraw(cv)
        cv.restore()
    }

    // ---------- Gestures ----------
    private fun hitBubble(x: Float, y: Float): Boolean {
        if (secondary == null || motion.bubble < 0.5f) return false
        val (cx, cy, r) = bubbleGeo()
        return (x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r * 1.5f
    }

    private fun dragStart(): Boolean {
        val p = primary ?: return false
        if (state != IslandState.COMPACT && state != IslandState.COMPACT_BUBBLE && state != IslandState.EXPANDED) return false
        dragToExp = state != IslandState.EXPANDED
        val toState = if (dragToExp) IslandState.EXPANDED else if (secondary != null) IslandState.COMPACT_BUBBLE else IslandState.COMPACT
        dragFromG = geom(state, p); dragToG = geom(toState, p)
        val l = back
        l.cancelAnims(); l.bind(p, dragToExp, fg()); l.setSize(dragToG!!.w, dragToG!!.h)
        l.alpha = 0f; l.scaleX = 1f; l.scaleY = 1f
        front.cancelAnims(); front.alpha = 1f; front.scaleX = 1f; front.scaleY = 1f
        dragLayer = l
        motion.snap(motion.w, motion.h, motion.r, motion.bubble)
        dragP = 0f
        return true
    }

    private fun dragMove(dy: Float) {
        val f = dragFromG ?: return
        val t = dragToG ?: return
        val range = Math.max(1f, Math.abs(t.h - f.h).toFloat())
        var p = (if (dragToExp) dy else -dy) / range
        p = if (p < 0f) p * 0.2f else if (p > 1f) 1f + (p - 1f) * 0.25f else p
        dragP = p
        val tbFrom = if (state == IslandState.COMPACT_BUBBLE) 1f else 0f
        val tbTo = if (!dragToExp && secondary != null) 1f else 0f
        motion.snap(
            f.w + (t.w - f.w) * p, f.h + (t.h - f.h) * p, f.r + (t.r - f.r) * p,
            tbFrom + (tbTo - tbFrom) * p.coerceIn(0f, 1f)
        )
        front.alpha = (1f - 1.6f * p).coerceIn(0f, 1f)
        dragLayer?.alpha = ((p - 0.3f) * 1.6f).coerceIn(0f, 1f)
    }

    private fun dragEnd(vy: Float) {
        val p = dragP
        val l = dragLayer
        val pr = primary
        dragging = false
        val dir = if (dragToExp) vy else -vy
        val commit = p > 0.4f || dir > 900f
        if (commit && l != null && pr != null) {
            val old = front
            front = l; back = old
            front.alpha = 1f; back.alpha = 0f
            shownKey = "${pr.id}|${pr.kind}|$dragToExp"
            pendingVy = vy
            onAction(if (dragToExp) "drag_expand" else "drag_collapse")
        } else {
            front.alpha = 1f
            l?.alpha = 0f
            val g = geom(state, primary)
            val tb = if (state == IslandState.COMPACT_BUBBLE) 1f else 0f
            motion.animateTo(g.w.toFloat(), g.h.toFloat(), g.r, tb, Specs.MORPH, Prefs.i("speed", 50), 0f, vy)
        }
    }

    private fun tap(t: Long) {
        if (state == IslandState.IDLE) {
            if (t - lastTapT < 300L) { main.removeCallbacks(tapR); lastTapT = 0L; onAction("lock") }
            else { lastTapT = t; main.postDelayed(tapR, 300) }
        } else onAction("tap")
    }

    private fun pressDown() { animate().scaleX(0.96f).scaleY(0.96f).setInterpolator(null).setDuration(120).start() }
    private fun pressUp() { animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(2.5f)).setDuration(280).start() }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y; dragging = false; longFired = false
                inBubble = hitBubble(e.x, e.y)
                vt?.recycle(); vt = VelocityTracker.obtain(); vt?.addMovement(e)
                if (!inBubble) main.postDelayed(longR, 450)
                pressDown()
            }
            MotionEvent.ACTION_MOVE -> {
                vt?.addMovement(e)
                if (e.pointerCount > 1) return true
                val dy = e.y - downY
                if (!dragging && !inBubble && Math.abs(dy) > slop * 1.5f && Math.abs(dy) > Math.abs(e.x - downX)) {
                    main.removeCallbacks(longR)
                    if (dragStart()) dragging = true
                }
                if (dragging) dragMove(dy)
            }
            MotionEvent.ACTION_UP -> {
                main.removeCallbacks(longR)
                vt?.addMovement(e)
                pressUp()
                if (dragging) {
                    vt?.computeCurrentVelocity(1000)
                    dragEnd(vt?.yVelocity ?: 0f)
                } else if (!longFired) {
                    if (inBubble) onAction("bubble") else tap(e.eventTime)
                }
                vt?.recycle(); vt = null
            }
            MotionEvent.ACTION_CANCEL -> {
                main.removeCallbacks(longR)
                pressUp()
                if (dragging) { dragP = 0f; dragEnd(0f) }
                vt?.recycle(); vt = null
            }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        main.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}
