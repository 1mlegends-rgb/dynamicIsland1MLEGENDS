package com.legends1m.island

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.*

class SettingsActivity : Activity() {
    private lateinit var root: LinearLayout
    private lateinit var st: TextView
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun tv(s: String, size: Float = 14f, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(0xFFFFFFFF.toInt()); if (bold) typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(10), 0, dp(4))
    }
    private fun btn(s: String, f: () -> Unit) { root.addView(Button(this).apply { text = s; setOnClickListener { f() } }) }

    private fun sw(label: String, key: String, def: Boolean = true) {
        root.addView(Switch(this).apply {
            text = label; setTextColor(0xFFFFFFFF.toInt()); isChecked = Prefs.b(key, def)
            setPadding(0, dp(6), 0, dp(6))
            setOnCheckedChangeListener { _, v -> Prefs.sp.edit().putBoolean(key, v).apply() }
        })
    }

    private fun seek(label: String, key: String, min: Int, max: Int, def: Int) {
        val t = tv("$label: ${Prefs.i(key, def)}")
        val s = SeekBar(this).apply {
            this.max = max - min; progress = Prefs.i(key, def) - min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) {
                    val v = p + min; t.text = "$label: $v"
                    if (u) Prefs.sp.edit().putInt(key, v).apply()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        root.addView(t); root.addView(s)
    }

    private fun cycle(label: String, key: String, opts: List<String>) {
        val b = Button(this)
        fun upd() { b.text = "$label: ${opts[Prefs.i(key, 0) % opts.size]}" }
        upd()
        b.setOnClickListener { Prefs.sp.edit().putInt(key, (Prefs.i(key, 0) + 1) % opts.size).apply(); upd() }
        root.addView(b)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Prefs.init(this)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(28), dp(18), dp(48)) }
        val sv = ScrollView(this).apply { setBackgroundColor(0xFF000000.toInt()); layoutDirection = View.LAYOUT_DIRECTION_RTL; addView(root) }
        setContentView(sv)

        root.addView(tv("1MLEGENDS Dynamic Island", 22f, true))
        st = tv("", 13f); root.addView(st)

        root.addView(tv("الصلاحيات", 16f, true))
        btn("1) السماح بالظهور فوق التطبيقات") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        btn("2) إذن الإشعارات والوسائط (Notification Access)") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        btn("3) إذن حالة الهاتف (للمكالمات)") { requestPermissions(arrayOf(Manifest.permission.READ_PHONE_STATE), 1) }
        btn("▶ تشغيل الجزيرة") {
            if (Settings.canDrawOverlays(this)) startIsland(this) else Toast.makeText(this, "فعّل إذن الظهور فوق التطبيقات أولاً", Toast.LENGTH_LONG).show()
        }
        btn("■ إيقاف الجزيرة") { stopService(Intent(this, IslandService::class.java)) }

        root.addView(tv("المميزات", 16f, true))
        sw("الموسيقى", "f_music"); sw("الإشعارات", "f_notif"); sw("الشحن والبطارية", "f_charge")
        sw("المكالمات", "f_call"); sw("السماعات", "f_headset"); sw("البلوتوث", "f_bt")
        sw("مؤشر النسخ (Clipboard)", "f_clip"); sw("المؤقت وساعة الإيقاف", "f_timer")
        sw("إظهار الجزيرة وهي خاملة", "f_idle"); sw("تشغيل تلقائي عند الإقلاع", "autostart")

        root.addView(tv("المؤقت وساعة الإيقاف", 16f, true))
        btn("⏱ ساعة إيقاف") { startIsland(this, "tick", 0) }
        btn("⏳ مؤقت 1 دقيقة") { startIsland(this, "tick", 60_000) }
        btn("⏳ مؤقت 5 دقائق") { startIsland(this, "tick", 300_000) }
        btn("⏳ مؤقت 10 دقائق") { startIsland(this, "tick", 600_000) }
        btn("إيقاف المؤقت") { startIsland(this, "stoptick") }

        root.addView(tv("التخصيص", 16f, true))
        seek("العرض (dp)", "w", 90, 200, 126)
        seek("الارتفاع (dp)", "h", 28, 60, 34)
        seek("استدارة الزوايا %", "r", 0, 100, 100)
        seek("الموضع الأفقي", "x", -100, 100, 0)
        seek("المسافة من الأعلى", "y", 0, 60, 6)
        seek("سرعة الأنيميشن", "speed", 0, 100, 50)
        seek("شفافية الخلفية %", "alpha", 30, 100, 100)
        cycle("المظهر", "theme", listOf("تلقائي (داكن)", "داكن", "فاتح"))
        cycle("لون المؤثرات", "color", listOf("أخضر", "أزرق", "وردي", "برتقالي", "بنفسجي", "أبيض"))
        cycle("شكل موجة الموسيقى", "wstyle", listOf("أعمدة", "نقاط"))
        root.addView(tv("ملاحظة: على EMUI عطّل تحسين البطارية لهذا التطبيق وأضفه لقائمة التشغيل التلقائي كي لا يُغلق في الخلفية.", 12f))
    }

    override fun onResume() {
        super.onResume()
        val ov = Settings.canDrawOverlays(this)
        val nl = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true
        val ph = checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        fun m(b: Boolean) = if (b) "✅" else "❌"
        st.text = "${m(ov)} الظهور فوق التطبيقات   ${m(nl)} الإشعارات/الوسائط   ${m(ph)} حالة الهاتف"
    }
}
