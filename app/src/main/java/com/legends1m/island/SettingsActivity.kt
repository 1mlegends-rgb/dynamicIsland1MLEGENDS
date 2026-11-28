package com.legends1m.island

import android.Manifest
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.*

class SettingsActivity : Activity() {
    private val W = 0xFFFFFFFF.toInt()
    private lateinit var col: LinearLayout
    private lateinit var cur: LinearLayout
    private lateinit var st: TextView
    private var wizard = false
    private val tried = HashSet<String>()
    private val rt = arrayOf(
        Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CONTACTS,
        Manifest.permission.READ_CALL_LOG, Manifest.permission.ANSWER_PHONE_CALLS
    )

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun dpf(v: Int) = v * resources.displayMetrics.density

    private fun tv(s: String, size: Float = 14f, bold: Boolean = false, color: Int = W) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(6), 0, dp(4))
    }

    private fun card(title: String) {
        val c = GlassCard(this)
        c.setPadding(dp(16), dp(12), dp(16), dp(16))
        col.addView(c, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        cur = c
        if (title.isNotEmpty()) c.addView(tv(title, 16f, true))
    }

    private fun glassBtn(s: String, f: () -> Unit): TextView = TextView(this).apply {
        text = s; textSize = 14f; setTextColor(W); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background = GradientDrawable().apply { cornerRadius = dpf(16); setColor(0x2AFFFFFF); setStroke(dp(1), 0x66FFFFFF) }
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(3f)).setDuration(220).start()
            }
            false
        }
        setOnClickListener { f() }
    }

    private fun btn(s: String, f: () -> Unit) {
        cur.addView(glassBtn(s, f), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    }

    private fun row2(a: String, fa: () -> Unit, b: String, fb: () -> Unit) {
        val r = LinearLayout(this)
        r.addView(glassBtn(a, fa), LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) })
        r.addView(glassBtn(b, fb), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(4) })
        cur.addView(r, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    }

    private fun sw(label: String, key: String, def: Boolean = true) {
        val s = Switch(this)
        s.text = label; s.setTextColor(W); s.isChecked = Prefs.b(key, def); s.setPadding(0, dp(8), 0, dp(8))
        val on = intArrayOf(android.R.attr.state_checked)
        s.thumbTintList = ColorStateList(arrayOf(on, intArrayOf()), intArrayOf(0xFFFFFFFF.toInt(), 0xFFB0B0B0.toInt()))
        s.trackTintList = ColorStateList(arrayOf(on, intArrayOf()), intArrayOf(0xFF30D158.toInt(), 0x55FFFFFF))
        s.setOnCheckedChangeListener { _, v -> Prefs.sp.edit().putBoolean(key, v).apply() }
        cur.addView(s)
    }

    private fun seek(label: String, key: String, min: Int, max: Int, def: Int) {
        val t = tv("$label: ${Prefs.i(key, def)}")
        val s = SeekBar(this)
        s.max = max - min; s.progress = Prefs.i(key, def) - min
        s.progressTintList = ColorStateList.valueOf(0xFF0A84FF.toInt())
        s.thumbTintList = ColorStateList.valueOf(W)
        s.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) {
                val v = p + min; t.text = "$label: $v"
                if (u) Prefs.sp.edit().putInt(key, v).apply()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        cur.addView(t); cur.addView(s)
    }

    private fun cycle(label: String, key: String, opts: List<String>) {
        lateinit var b: TextView
        fun upd() { b.text = "$label: ${opts[Prefs.i(key, 0) % opts.size]}" }
        b = glassBtn("") {
            Prefs.sp.edit().putInt(key, (Prefs.i(key, 0) + 1) % opts.size).apply(); upd()
        }
        upd()
        cur.addView(b, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Prefs.init(this)
        window.statusBarColor = 0xFF05060A.toInt()
        window.navigationBarColor = 0xFF05060A.toInt()
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(28), dp(16), dp(48)) }
        val sv = ScrollView(this).apply { addView(col) }
        val fl = FrameLayout(this).apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            addView(BlobBackground(this@SettingsActivity), FrameLayout.LayoutParams(-1, -1))
            addView(sv, FrameLayout.LayoutParams(-1, -1))
        }
        setContentView(fl)

        col.addView(tv("🏝️ 1MLEGENDS", 28f, true))
        col.addView(tv("Dynamic Island • Liquid Glass", 14f, false, 0xB3FFFFFF.toInt()))

        card("الحالة والصلاحيات")
        st = tv("", 14f); cur.addView(st)
        btn("🔓 منح كل الصلاحيات (خطوة بخطوة)") { wizard = true; tried.clear(); step() }
        row2("▶ تشغيل الجزيرة", {
            if (Settings.canDrawOverlays(this)) startIsland(this)
            else Toast.makeText(this, "فعّل إذن الظهور فوق التطبيقات أولاً", Toast.LENGTH_LONG).show()
        }, "■ إيقاف", { stopService(Intent(this, IslandService::class.java)) })

        card("👆 الإيماءات")
        cur.addView(tv("• ضغطة واحدة: توسيع الجزيرة وعرض التفاصيل (مثل الموسيقى)\n• سحب لأسفل: توسيع تفاعلي يتبع إصبعك، وسحب لأعلى: طيّ\n• ضغطة ثانية على الجزيرة الموسّعة أو ضغط مطوّل: فتح التطبيق\n• ضغطة على الفقاعة الصغيرة: تبديل النشاط الرئيسي\n• ضغطتان على الجزيرة الخاملة: قفل الشاشة", 13f, false, 0xCCFFFFFF.toInt()))

        card("✨ المميزات")
        sw("🎵 الموسيقى", "f_music"); sw("🔔 الإشعارات", "f_notif"); sw("⚡ الشحن والبطارية", "f_charge")
        sw("📞 المكالمات (رد/رفض/إنهاء)", "f_call"); sw("🎧 السماعات", "f_headset"); sw("🔵 البلوتوث", "f_bt")
        sw("🔊 مستوى الصوت", "f_volume"); sw("🔔 وضع الرنين/الصامت", "f_ringer"); sw("✈️ وضع الطيران", "f_airplane")
        sw("📶 Wi‑Fi", "f_wifi"); sw("🔦 الكشاف", "f_torch"); sw("📋 مؤشر النسخ", "f_clip"); sw("🧭 الملاحة (إشعارات مستمرة)", "f_nav")
        sw("⏱ المؤقت وساعة الإيقاف", "f_timer"); sw("إظهار الجزيرة وهي خاملة", "f_idle")
        sw("إخفاء الجزيرة في الوضع الأفقي", "hide_land"); sw("تشغيل تلقائي عند الإقلاع", "autostart")

        card("🧪 جرّب الجزيرة")
        row2("🔔 إشعار", { startIsland(this, "demo", 0, "notif") }, "⚡ شحن", { startIsland(this, "demo", 0, "charge") })
        row2("🎧 سماعة", { startIsland(this, "demo", 0, "device") }, "🔊 صوت", { startIsland(this, "demo", 0, "volume") })
        btn("📞 مكالمة تجريبية") { startIsland(this, "demo", 0, "call") }

        card("⏱ المؤقت")
        btn("⏱ ساعة إيقاف") { startIsland(this, "tick", 0) }
        row2("⏳ 1 دقيقة", { startIsland(this, "tick", 60_000) }, "⏳ 5 دقائق", { startIsland(this, "tick", 300_000) })
        row2("⏳ 10 دقائق", { startIsland(this, "tick", 600_000) }, "إيقاف", { startIsland(this, "stoptick") })

        card("🎨 التخصيص")
        seek("العرض (dp)", "w", 90, 200, 126)
        seek("الارتفاع (dp)", "h", 28, 60, 34)
        seek("استدارة الزوايا %", "r", 0, 100, 100)
        seek("الموضع الأفقي", "x", -100, 100, 0)
        seek("المسافة من الأعلى", "y", 0, 60, 6)
        seek("سرعة الأنيميشن", "speed", 0, 100, 50)
        seek("شفافية الخلفية %", "alpha", 30, 100, 100)
        seek("إغلاق التفاصيل تلقائياً بعد (ثانية، 0 = أبداً)", "acs", 0, 30, 8)
        cycle("المظهر", "theme", listOf("داكن (تلقائي)", "داكن", "فاتح"))
        cycle("لون المؤثرات", "color", listOf("🟢 أخضر", "🔵 أزرق", "🩷 وردي", "🟠 برتقالي", "🟣 بنفسجي", "⚪ أبيض"))
        cycle("شكل موجة الموسيقى", "wstyle", listOf("أعمدة", "نقاط"))
        col.addView(tv("ملاحظة: لحذف التطبيق لاحقاً ألغِ تفعيل «مسؤول الجهاز» أولاً من إعدادات الأمان.", 12f, false, 0x99FFFFFF.toInt()))
    }

    private fun adminCn() = ComponentName(this, AdminReceiver::class.java)
    private fun isAdmin() = getSystemService(DevicePolicyManager::class.java).isAdminActive(adminCn())
    private fun batteryOk() = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
    private fun listenerOn() = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true
    private fun rtMissing() = rt.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

    private fun step() {
        fun once(k: String) = tried.add(k)
        when {
            !Settings.canDrawOverlays(this) && once("ov") ->
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            !listenerOn() && once("nl") ->
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            rtMissing().isNotEmpty() && once("rt") ->
                requestPermissions(rtMissing().toTypedArray(), 7)
            !isAdmin() && once("ad") ->
                startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminCn())
                    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "لقفل الشاشة بضغطتين على الجزيرة"))
            !batteryOk() && once("bt") ->
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            else -> {
                wizard = false
                Toast.makeText(this, "✅ انتهت خطوات الصلاحيات", Toast.LENGTH_SHORT).show()
                if (Settings.canDrawOverlays(this)) startIsland(this)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        fun m(b: Boolean) = if (b) "✅" else "❌"
        st.text = "${m(Settings.canDrawOverlays(this))} الظهور فوق التطبيقات\n" +
            "${m(listenerOn())} الإشعارات والوسائط\n" +
            "${m(rtMissing().isEmpty())} الهاتف وجهات الاتصال وسجل المكالمات\n" +
            "${m(isAdmin())} مسؤول الجهاز (قفل الشاشة)\n" +
            "${m(batteryOk())} استثناء من توفير البطارية"
        if (wizard) step()
    }
}
