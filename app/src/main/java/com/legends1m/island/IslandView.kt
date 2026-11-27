package com.legends1m.island

import android.content.Context
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.view.*
import android.view.animation.OvershootInterpolator
import android.widget.*
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce

enum class Kind { IDLE, MUSIC, NOTIF, CHARGE, CALL, DEVICE, TIMER }

class IslandView(c: Context, private val onSize: (Int, Int) -> Unit, private val onAction: (String) -> Unit) : FrameLayout(c) {
    private val d = resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = d }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val icon = ImageView(c)
    private val title = TextView(c)
    private val sub = TextView(c)
    private val wave = WaveView(c)
    private val textCol = LinearLayout(c)
    private val row = LinearLayout(c)
    private val controls = LinearLayout(c)
    private val content = LinearLayout(c)
    private val buttons = ArrayList<TextView>()
    private val playBtn: TextView
    var kind = Kind.IDLE; private set
    var expanded = false; private set
    private var accent = Color.GREEN
    private var curW = 0f
    private var curH = 0f
    private val hw = FloatValueHolder()
    private val hh = FloatValueHolder()
    private val sw = SpringAnimation(hw)
    private val sh = SpringAnimation(hh)
    private var edgeH = -1
    private val gd = GestureDetector(c, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onSingleTapUp(e: MotionEvent): Boolean { onAction("tap"); return true }
        override fun onLongPress(e: MotionEvent) {
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onAction(if (expanded) "collapse" else "expand")
        }
        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            if (vy < -400 && expanded) { onAction("collapse"); return true }
            return false
        }
    })

    private fun btn(s: String, act: String): TextView {
        val t = TextView(context).apply { text = s; textSize = 26f; gravity = Gravity.CENTER; setOnClickListener { onAction(act) } }
        buttons.add(t)
        controls.addView(t, LinearLayout.LayoutParams(0, dp(44), 1f))
        return t
    }

    init {
        layoutDirection = LAYOUT_DIRECTION_LTR
        setWillNotDraw(false)
        clipChildren = true
        icon.scaleType = ImageView.ScaleType.CENTER_CROP
        icon.clipToOutline = true
        icon.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, v.width * 0.25f) }
        }
        title.apply { textSize = 14f; typeface = Typeface.DEFAULT_BOLD; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        sub.apply { textSize = 12f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        textCol.orientation = LinearLayout.VERTICAL
        textCol.addView(title); textCol.addView(sub)
        row.gravity = Gravity.CENTER_VERTICAL
        row.addView(icon, LinearLayout.LayoutParams(dp(20), dp(20)))
        row.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10); marginEnd = dp(10) })
        row.addView(wave, LinearLayout.LayoutParams(dp(26), dp(16)))
        controls.gravity = Gravity.CENTER
        btn("⏮", "prev"); playBtn = btn("⏸", "play"); btn("⏭", "next")
        content.orientation = LinearLayout.VERTICAL
        content.gravity = Gravity.CENTER_VERTICAL
        content.addView(row, LinearLayout.LayoutParams(-1, -2))
        content.addView(controls, LinearLayout.LayoutParams(-1, -2))
        addView(content, LayoutParams(-1, -1))
        for (a in listOf(sw, sh)) {
            a.setSpring(SpringForce(0f).setStiffness(600f).setDampingRatio(0.68f))
            a.setMinimumVisibleChange(DynamicAnimation.MIN_VISIBLE_CHANGE_PIXELS)
        }
        sw.addUpdateListener { _, v, _ -> curW = v; push() }
        sh.addUpdateListener { _, v, _ -> curH = v; push() }
        applyTheme()
    }

    private fun isDark(): Boolean = when (Prefs.i("theme", 0)) {
        1 -> true
        2 -> false
        else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES || true
    }

    private fun applyTheme() {
        val fg = if (isDark()) Color.WHITE else Color.BLACK
        title.setTextColor(fg); sub.setTextColor((fg and 0x00FFFFFF) or 0xB0000000.toInt())
        buttons.forEach { it.setTextColor(fg) }
    }

    private fun push() { onSize(curW.toInt().coerceAtLeast(1), curH.toInt().coerceAtLeast(1)); invalidate() }

    private fun showText() = expanded || kind == Kind.NOTIF || kind == Kind.CHARGE || kind == Kind.DEVICE || kind == Kind.CALL || kind == Kind.TIMER

    private fun target(): Pair<Int, Int> {
        val bw = dp(Prefs.i("w", 126)); val bh = dp(Prefs.i("h", 34))
        return when {
            kind == Kind.IDLE -> if (Prefs.b("f_idle")) bw to bh else 1 to 1
            expanded && kind == Kind.MUSIC -> dp(350) to dp(150)
            expanded -> dp(350) to dp(110)
            kind == Kind.MUSIC -> (bw + dp(80)) to bh
            else -> dp(300) to dp(68)
        }
    }

    private fun layoutContent() {
        val txt = showText()
        val isz = if (expanded) dp(56) else if (txt) dp(38) else dp(18)
        icon.layoutParams = LinearLayout.LayoutParams(isz, isz)
        textCol.visibility = if (txt) VISIBLE else INVISIBLE
        sub.visibility = if (sub.text.isNullOrEmpty()) GONE else VISIBLE
        sub.maxLines = if (expanded) 3 else 1
        controls.visibility = if (expanded && kind == Kind.MUSIC) VISIBLE else GONE
        wave.visibility = if (kind == Kind.MUSIC) VISIBLE else GONE
        content.visibility = if (kind == Kind.IDLE) INVISIBLE else VISIBLE
        val ph = if (txt) dp(14) else dp(10)
        val pv = if (txt) dp(10) else dp(2)
        content.setPadding(ph, pv, ph, pv)
    }

    private fun animateSize() {
        val (tw, th) = target()
        alpha = if (kind == Kind.IDLE && !Prefs.b("f_idle")) 0f else 1f
        if (curW == 0f) {
            curW = tw.toFloat(); curH = th.toFloat(); hw.value = curW; hh.value = curH; push(); return
        }
        sw.animateToFinalPosition(tw.toFloat())
        sh.animateToFinalPosition(th.toFloat())
    }

    fun present(k: Kind, t: String, s: String, ic: Drawable?, ac: Int, exp: Boolean, waveOn: Boolean) {
        val changed = k != kind
        kind = k; expanded = exp && k != Kind.IDLE; accent = ac
        title.text = t; sub.text = s
        icon.setImageDrawable(ic); icon.visibility = if (ic == null) GONE else VISIBLE
        wave.color = ac; wave.style = Prefs.i("wstyle", 0); wave.running = waveOn
        playBtn.text = if (waveOn) "⏸" else "▶"
        layoutContent(); animateSize()
        if (changed) { content.alpha = 0f; content.animate().alpha(1f).setStartDelay(120).setDuration(200).start() }
        invalidate()
    }

    fun refreshStyle() {
        val k = 250f + Prefs.i("speed", 50) * 7f
        for (a in listOf(sw, sh)) a.spring.setStiffness(k).setDampingRatio(0.68f)
        applyTheme(); layoutContent(); animateSize(); invalidate()
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val dark = isDark()
        bg.color = if (dark) Color.BLACK else Color.WHITE
        bg.alpha = 255 * Prefs.i("alpha", 100) / 100
        val rad = Math.min(h / 2f, dp(44) * Prefs.i("r", 100) / 100f)
        rect.set(0f, 0f, w, h)
        cv.drawRoundRect(rect, rad, rad, bg)
        if (kind != Kind.IDLE) {
            glow.shader = RadialGradient(w / 2, h, w * 0.6f, (accent and 0x00FFFFFF) or 0x30000000, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            cv.drawRoundRect(rect, rad, rad, glow)
        }
        if (edgeH != height) {
            edgeH = height
            edge.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(0x66FFFFFF, 0x0AFFFFFF, 0x30FFFFFF), null, Shader.TileMode.CLAMP)
        }
        rect.inset(d / 2, d / 2)
        cv.drawRoundRect(rect, rad, rad, edge)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        gd.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> animate().scaleX(0.96f).scaleY(0.96f).setInterpolator(null).setDuration(120).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(2.5f)).setDuration(280).start()
        }
        return true
    }
}
