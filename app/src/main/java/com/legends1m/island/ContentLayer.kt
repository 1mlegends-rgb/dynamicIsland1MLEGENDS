package com.legends1m.island

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Outline
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.*
import androidx.dynamicanimation.animation.SpringAnimation
import com.legends1m.island.engine.Kind
import com.legends1m.island.engine.LiveActivity

/** طبقة محتوى بمناطق leading / center / trailing / bottom. حجمها ثابت ويُقصّ بقناع الجزيرة. */
class ContentLayer(c: Context, private val onAction: (String) -> Unit) : LinearLayout(c) {
    private val d = resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()
    private val icon = ImageView(c)
    private val glyph = TextView(c)
    private val title = TextView(c)
    private val sub = TextView(c)
    private val center = LinearLayout(c)
    private val wave = WaveView(c)
    private val acc = TextView(c)
    private val row = LinearLayout(c)
    private val bar = ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal)
    private val controls = LinearLayout(c)
    private var lastCtl: List<Pair<String, String>>? = null
    private var lastFg = 0
    val springs = ArrayList<SpringAnimation>()

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        layoutDirection = LAYOUT_DIRECTION_LTR
        icon.scaleType = ImageView.ScaleType.CENTER_CROP
        icon.clipToOutline = true
        icon.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, v.width * 0.25f) }
        }
        title.apply { textSize = 14f; typeface = Typeface.DEFAULT_BOLD; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        sub.apply { textSize = 12f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        acc.apply { typeface = Typeface.DEFAULT_BOLD; maxLines = 1 }
        center.orientation = VERTICAL
        center.addView(title); center.addView(sub)
        row.gravity = Gravity.CENTER_VERTICAL
        row.addView(icon, LayoutParams(dp(18), dp(18)))
        row.addView(glyph, LayoutParams(-2, -2))
        row.addView(center, LayoutParams(0, -2, 1f).apply { marginStart = dp(10); marginEnd = dp(10) })
        row.addView(wave, LayoutParams(dp(26), dp(16)))
        row.addView(acc, LayoutParams(-2, -2))
        bar.max = 1000
        bar.isIndeterminate = false
        bar.progressBackgroundTintList = ColorStateList.valueOf(0x33FFFFFF)
        controls.gravity = Gravity.CENTER
        addView(row, LayoutParams(-1, -2))
        addView(bar, LayoutParams(-1, dp(4)).apply { topMargin = dp(6) })
        addView(controls, LayoutParams(-1, -2))
    }

    fun cancelAnims() {
        for (s in springs) if (s.isRunning) s.cancel()
        springs.clear()
        animate().cancel()
    }

    fun setSize(w: Int, h: Int) {
        val lp = layoutParams as FrameLayout.LayoutParams
        if (lp.width != w || lp.height != h) {
            lp.width = w; lp.height = h; lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            layoutParams = lp
        }
    }

    private fun rebuild(list: List<Pair<String, String>>, fg: Int) {
        controls.removeAllViews()
        for ((lbl, act) in list) {
            val t = TextView(context).apply {
                text = lbl; textSize = 26f; gravity = Gravity.CENTER; setTextColor(fg)
                setOnClickListener { onAction(act) }
            }
            controls.addView(t, LayoutParams(0, dp(44), 1f))
        }
    }

    fun bind(a: LiveActivity, expanded: Boolean, fg: Int) {
        val isz = if (expanded) dp(56) else dp(18)
        val li = icon.layoutParams as LayoutParams
        if (li.width != isz) { li.width = isz; li.height = isz; icon.layoutParams = li }
        if (a.icon != null) {
            icon.setImageDrawable(a.icon); icon.visibility = VISIBLE; glyph.visibility = GONE
        } else {
            icon.visibility = GONE
            glyph.text = a.glyph; glyph.textSize = if (expanded) 34f else 15f
            glyph.visibility = if (a.glyph.isEmpty()) GONE else VISIBLE
        }
        center.visibility = if (expanded) VISIBLE else INVISIBLE
        title.text = a.title; sub.text = a.sub
        sub.visibility = if (a.sub.isEmpty()) GONE else VISIBLE
        sub.maxLines = if (expanded) 3 else 1
        title.setTextColor(fg); sub.setTextColor((fg and 0x00FFFFFF) or 0xB0000000.toInt()); acc.setTextColor(fg)
        wave.visibility = if (a.kind == Kind.MUSIC) VISIBLE else GONE
        wave.color = a.accent; wave.style = Prefs.i("wstyle", 0); wave.running = a.wave
        acc.visibility = if (a.kind != Kind.MUSIC && a.accessory.isNotEmpty()) VISIBLE else GONE
        acc.text = a.accessory; acc.textSize = if (expanded) 20f else 12f
        val showBar = expanded && a.prog >= 0
        bar.visibility = if (showBar) VISIBLE else GONE
        bar.progress = a.prog.coerceAtLeast(0)
        bar.progressTintList = ColorStateList.valueOf(a.accent)
        if (a.controls != lastCtl || fg != lastFg) { lastCtl = a.controls; lastFg = fg; rebuild(a.controls, fg) }
        controls.visibility = if (expanded && a.controls.isNotEmpty()) VISIBLE else GONE
        val ph = if (expanded) dp(14) else dp(10)
        val pv = if (expanded) dp(10) else dp(2)
        setPadding(ph, pv, ph, pv)
    }
}
