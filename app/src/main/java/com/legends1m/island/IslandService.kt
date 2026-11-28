package com.legends1m.island

import android.Manifest
import android.app.*
import android.app.admin.DevicePolicyManager
import android.bluetooth.BluetoothDevice
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.*
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.view.Gravity
import android.view.Surface
import android.view.WindowManager
import com.legends1m.island.engine.*
import java.util.Locale

object Bus { var service: IslandService? = null }

fun startIsland(c: Context, action: String? = null, dur: Long = 0, x: String? = null) {
    val i = Intent(c, IslandService::class.java)
    if (action != null) i.action = action
    i.putExtra("dur", dur)
    if (x != null) i.putExtra("x", x)
    c.startForegroundService(i)
}

class IslandService : Service() {
    private data class Tick(val label: String, val start: Long, val dur: Long)

    private val GREEN = 0xFF30D158.toInt()
    private val BLUE = 0xFF0A84FF.toInt()
    private val ORANGE = 0xFFFF9F0A.toInt()
    private val RED = 0xFFFF375F.toInt()
    private val GREY = 0xFF8E8E93.toInt()
    private val YELLOW = 0xFFFFD60A.toInt()

    private val main = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private lateinit var lp: WindowManager.LayoutParams
    private var view: IslandView? = null
    private val stack = ActivityStack(main) { render() }
    private val machine = IslandStateMachine { ctx() }
    private var sessions: List<MediaController> = emptyList()
    private var curCtl: MediaController? = null
    private var lastPlaying = 0L
    private var tick: Tick? = null
    private var callState = 0
    private var callNum = ""
    private var callName: String? = null
    private var callStart = 0L
    private var torchReady = false
    private var fullShown = false

    private val ticker = Runnable { checkTick(); updateCall(false); updateTimer(false); updateMusic(false); render() }
    private val musicR = Runnable { updateMusic() }
    private val autoCollapse = Runnable { render(Event.TIMEOUT) }
    private val prefL = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> applyPrefs() }
    private val msl = MediaSessionManager.OnActiveSessionsChangedListener { onSessions(it) }
    private val clipL = ClipboardManager.OnPrimaryClipChangedListener {
        if (Prefs.b("f_clip")) flash(Kind.DEVICE, "📋", "تم النسخ", "", ORANGE, 2000)
    }
    private val mcb = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) { updateMusic() }
        override fun onPlaybackStateChanged(state: PlaybackState?) { updateMusic() }
    }
    private val torchCb = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (torchReady && Prefs.b("f_torch")) flash(Kind.DEVICE, "🔦", if (enabled) "الكشاف شغّال" else "الكشاف مطفأ", "", YELLOW, 2000)
        }
    }
    private val dl = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) { render() }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun pct() = (getSystemService(BATTERY_SERVICE) as BatteryManager).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    private fun fmt(ms: Long): String {
        val s = Math.max(0L, ms) / 1000; val h = s / 3600; val m = (s % 3600) / 60; val c = s % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, c) else String.format(Locale.US, "%02d:%02d", m, c)
    }

    private fun landscape(): Boolean {
        @Suppress("DEPRECATION")
        val r = try { wm.defaultDisplay.rotation } catch (e: Exception) { 0 }
        return r == Surface.ROTATION_90 || r == Surface.ROTATION_270
    }

    private fun ctx(): Ctx {
        val p = stack.primary()
        return Ctx(Prefs.b("hide_land") && landscape(), p?.id, stack.secondary() != null, p?.autoExpand == true)
    }

    private fun render(ev: Event = Event.ACTIVITY) {
        val v = view ?: return
        machine.dispatch(ev)
        v.bind(machine.state, stack.primary(), stack.secondary())
        main.removeCallbacks(ticker)
        val p = stack.primary()
        val musicTick = machine.state == IslandState.EXPANDED && p?.kind == Kind.MUSIC && p.wave
        if (callState == 2 || tick != null || musicTick) main.postDelayed(ticker, 1000)
    }

    private fun flash(kind: Kind, glyph: String, title: String, sub: String, accent: Int, ttl: Long,
                      icon: Drawable? = null, prog: Int = -1, accessory: String = "", intent: PendingIntent? = null) {
        stack.put(LiveActivity(
            id = "evt", kind = kind, priority = 70, title = title, sub = sub, icon = icon, glyph = glyph,
            accent = accent, accessory = accessory, prog = prog, autoExpand = true, ttlMs = ttl, intent = intent
        ))
    }

    private fun nameFor(num: String): String? {
        if (num.isEmpty() || checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        return try {
            contentResolver.query(
                Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(num)),
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null
            )?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (e: Exception) { null }
    }

    private val rcv = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (isInitialStickyBroadcast) return
            when (i.action) {
                Intent.ACTION_POWER_CONNECTED -> if (Prefs.b("f_charge"))
                    flash(Kind.CHARGE, "⚡", "${pct()}%", "قيد الشحن", GREEN, 3500, accessory = "${pct()}%")
                Intent.ACTION_POWER_DISCONNECTED -> { fullShown = false; if (Prefs.b("f_charge"))
                    flash(Kind.CHARGE, "🔋", "${pct()}%", "تم فصل الشاحن", GREY, 2500, accessory = "${pct()}%") }
                Intent.ACTION_BATTERY_LOW -> if (Prefs.b("f_charge"))
                    flash(Kind.CHARGE, "🪫", "${pct()}%", "البطارية منخفضة", RED, 4000, accessory = "${pct()}%")
                Intent.ACTION_BATTERY_CHANGED -> {
                    val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                    if (plugged && lvl == 100 && !fullShown) {
                        fullShown = true
                        if (Prefs.b("f_charge")) flash(Kind.CHARGE, "🔋", "100%", "البطارية مكتملة", GREEN, 4000, accessory = "100%")
                    } else if (lvl in 0..98) fullShown = false
                }
                Intent.ACTION_HEADSET_PLUG -> if (Prefs.b("f_headset")) {
                    val on = i.getIntExtra("state", 0) == 1
                    flash(Kind.DEVICE, "🎧", if (on) "سماعة متصلة" else "تم فصل السماعة", "", BLUE, 2500)
                }
                BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED -> if (Prefs.b("f_bt")) {
                    val on = i.action == BluetoothDevice.ACTION_ACL_CONNECTED
                    val n = try { i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)?.name } catch (e: Exception) { null }
                    flash(Kind.DEVICE, "🔵", n ?: "Bluetooth", if (on) "متصل" else "تم الفصل", BLUE, 2500)
                }
                AudioManager.RINGER_MODE_CHANGED_ACTION -> if (Prefs.b("f_ringer")) {
                    when (getSystemService(AudioManager::class.java).ringerMode) {
                        AudioManager.RINGER_MODE_SILENT -> flash(Kind.DEVICE, "🔕", "صامت", "", ORANGE, 2000)
                        AudioManager.RINGER_MODE_VIBRATE -> flash(Kind.DEVICE, "📳", "اهتزاز", "", ORANGE, 2000)
                        else -> flash(Kind.DEVICE, "🔔", "رنين", "", ORANGE, 2000)
                    }
                }
                Intent.ACTION_AIRPLANE_MODE_CHANGED -> if (Prefs.b("f_airplane")) {
                    val on = i.getBooleanExtra("state", false)
                    flash(Kind.DEVICE, "✈️", if (on) "وضع الطيران: شغّال" else "وضع الطيران: مطفأ", "", BLUE, 2500)
                }
                WifiManager.WIFI_STATE_CHANGED_ACTION -> if (Prefs.b("f_wifi")) {
                    when (i.getIntExtra(WifiManager.EXTRA_WIFI_STATE, -1)) {
                        WifiManager.WIFI_STATE_ENABLED -> flash(Kind.DEVICE, "📶", "Wi‑Fi مفعّل", "", BLUE, 2000)
                        WifiManager.WIFI_STATE_DISABLED -> flash(Kind.DEVICE, "📶", "Wi‑Fi مغلق", "", GREY, 2000)
                    }
                }
                "android.media.VOLUME_CHANGED_ACTION" -> if (Prefs.b("f_volume")) {
                    val type = i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
                    val v = i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_VALUE", -1)
                    if ((type == 3 || type == 2) && v >= 0) {
                        val mx = Math.max(1, getSystemService(AudioManager::class.java).getStreamMaxVolume(type))
                        flash(Kind.DEVICE, if (type == 3) "🔊" else "🔔", if (type == 3) "الوسائط" else "الرنين",
                            "", Color.WHITE, 1800, prog = v * 1000 / mx, accessory = "${v * 100 / mx}%")
                    }
                }
                TelephonyManager.ACTION_PHONE_STATE_CHANGED -> {
                    val num = i.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
                    when (i.getStringExtra(TelephonyManager.EXTRA_STATE)) {
                        TelephonyManager.EXTRA_STATE_RINGING -> {
                            callState = 1
                            if (!num.isNullOrEmpty()) { callNum = num; callName = nameFor(num) }
                        }
                        TelephonyManager.EXTRA_STATE_OFFHOOK -> { if (callState != 2) callStart = SystemClock.elapsedRealtime(); callState = 2 }
                        TelephonyManager.EXTRA_STATE_IDLE -> { callState = 0; callNum = ""; callName = null }
                    }
                    updateCall()
                }
            }
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this); Bus.service = this
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("island", "Dynamic Island", NotificationManager.IMPORTANCE_MIN))
        Prefs.sp.registerOnSharedPreferenceChangeListener(prefL)
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_LOW); addAction(Intent.ACTION_BATTERY_CHANGED); addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED); addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION); addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION); addAction("android.media.VOLUME_CHANGED_ACTION")
        }
        registerReceiver(rcv, f)
        getSystemService(ClipboardManager::class.java).addPrimaryClipChangedListener(clipL)
        try { getSystemService(CameraManager::class.java).registerTorchCallback(torchCb, main) } catch (e: Exception) {}
        main.postDelayed({ torchReady = true }, 2500)
        try { getSystemService(DisplayManager::class.java).registerDisplayListener(dl, main) } catch (e: Exception) {}
        addIsland()
        connectMedia()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = Notification.Builder(this, "island")
            .setContentTitle("1MLEGENDS Dynamic Island")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, SettingsActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .build()
        startForeground(1, n)
        when (intent?.action) {
            "tick" -> {
                val d = intent.getLongExtra("dur", 0L)
                tick = Tick(if (d > 0) "مؤقت" else "ساعة إيقاف", SystemClock.elapsedRealtime(), d); updateTimer()
            }
            "stoptick" -> stopTimer()
            "demo" -> demo(intent.getStringExtra("x") ?: "")
        }
        return START_STICKY
    }

    private fun demo(what: String) {
        when (what) {
            "notif" -> flash(Kind.NOTIF, "", "1MLEGENDS • رسالة جديدة", "هذا إشعار تجريبي للجزيرة 🏝️", BLUE, 4500, icon = appIcon(packageName))
            "charge" -> flash(Kind.CHARGE, "⚡", "${pct()}%", "قيد الشحن", GREEN, 3500, accessory = "${pct()}%")
            "device" -> flash(Kind.DEVICE, "🎧", "سماعة متصلة", "", BLUE, 2500)
            "volume" -> flash(Kind.DEVICE, "🔊", "الوسائط", "", Color.WHITE, 2200, prog = 650, accessory = "65%")
            "call" -> {
                callState = 1; callNum = "0770 000 0000"; callName = "اتصال تجريبي"; updateCall()
                main.postDelayed({ callState = 0; callNum = ""; callName = null; updateCall() }, 6000)
            }
        }
    }

    override fun onDestroy() {
        Bus.service = null
        main.removeCallbacksAndMessages(null)
        try { unregisterReceiver(rcv) } catch (e: Exception) {}
        try { Prefs.sp.unregisterOnSharedPreferenceChangeListener(prefL) } catch (e: Exception) {}
        try { getSystemService(ClipboardManager::class.java).removePrimaryClipChangedListener(clipL) } catch (e: Exception) {}
        try { getSystemService(MediaSessionManager::class.java).removeOnActiveSessionsChangedListener(msl) } catch (e: Exception) {}
        try { getSystemService(CameraManager::class.java).unregisterTorchCallback(torchCb) } catch (e: Exception) {}
        try { getSystemService(DisplayManager::class.java).unregisterDisplayListener(dl) } catch (e: Exception) {}
        sessions.forEach { try { it.unregisterCallback(mcb) } catch (e: Exception) {} }
        try { view?.let { wm.removeView(it) } } catch (e: Exception) {}
        super.onDestroy()
    }

    private fun addIsland() {
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        lp = WindowManager.LayoutParams(
            1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; x = dp(Prefs.i("x", 0)); y = dp(Prefs.i("y", 6)) }
        val v = IslandView(this, { w, h ->
            lp.width = w; lp.height = h
            try { view?.let { wm.updateViewLayout(it, lp) } } catch (e: Exception) {}
        }, { onAction(it) })
        view = v
        wm.addView(v, lp)
        render()
    }

    private fun applyPrefs() {
        lp.x = dp(Prefs.i("x", 0)); lp.y = dp(Prefs.i("y", 6))
        view?.refreshStyle()
        updateMusic(false); updateCall(false); updateTimer(false)
        render()
        try { view?.let { wm.updateViewLayout(it, lp) } } catch (e: Exception) {}
    }

    // ---------------- مصادر البيانات ----------------
    fun connectMedia() {
        try {
            val msm = getSystemService(MediaSessionManager::class.java)
            val cn = ComponentName(this, NotifListener::class.java)
            msm.removeOnActiveSessionsChangedListener(msl)
            msm.addOnActiveSessionsChangedListener(msl, cn)
            onSessions(msm.getActiveSessions(cn))
        } catch (e: SecurityException) { /* إذن الإشعارات غير ممنوح بعد */ }
    }

    fun onSessions(list: List<MediaController>?) {
        sessions.forEach { try { it.unregisterCallback(mcb) } catch (e: Exception) {} }
        sessions = list ?: emptyList()
        sessions.forEach { it.registerCallback(mcb, main) }
        updateMusic()
    }

    private fun updateMusic(notify: Boolean = true) {
        if (!Prefs.b("f_music")) { stack.remove("music"); return }
        val now = SystemClock.elapsedRealtime()
        val playingCtl = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        val c: MediaController? = if (playingCtl != null) {
            lastPlaying = now; playingCtl
        } else {
            val p = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PAUSED }
            if (p != null && now - lastPlaying < 20000L) {
                main.removeCallbacks(musicR); main.postDelayed(musicR, 20500L); p
            } else null
        }
        curCtl = c
        if (c == null) { stack.remove("music"); return }
        val m = c.metadata
        val ps = c.playbackState
        val title = m?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "—"
        val artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: m?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: ""
        val bmp = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val ic: Drawable? = if (bmp != null) BitmapDrawable(resources, bmp) else appIcon(c.packageName)
        val playing = ps?.state == PlaybackState.STATE_PLAYING
        val dur = m?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        var prog = -1
        if (dur > 0 && ps != null) {
            var pos = ps.position
            if (playing) pos += ((SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime) * ps.playbackSpeed).toLong()
            prog = (pos * 1000 / dur).toInt().coerceIn(0, 1000)
        }
        stack.put(LiveActivity(
            id = "music", kind = Kind.MUSIC, priority = 40, title = title, sub = artist, icon = ic, glyph = "🎵",
            accent = Prefs.accent(), prog = prog, wave = playing,
            controls = listOf("⏮" to "prev", (if (playing) "⏸" else "▶") to "play", "⏭" to "next")
        ), notify)
    }

    private fun updateCall(notify: Boolean = true) {
        if (callState == 0 || !Prefs.b("f_call")) { stack.remove("call"); return }
        val ring = callState == 1
        stack.put(LiveActivity(
            id = "call", kind = Kind.CALL, priority = if (ring) 100 else 90,
            title = if (ring) "مكالمة واردة" else (callName ?: callNum.ifEmpty { "مكالمة جارية" }),
            sub = if (ring) (callName ?: callNum) else "",
            glyph = "📞", accent = GREEN,
            accessory = if (ring) "" else fmt(SystemClock.elapsedRealtime() - callStart),
            controls = if (ring) listOf("✅" to "accept", "❌" to "decline") else listOf("❌" to "end"),
            autoExpand = ring
        ), notify)
    }

    private fun updateTimer(notify: Boolean = true) {
        val k = tick
        if (k == null || !Prefs.b("f_timer")) { stack.remove("timer"); return }
        val el = SystemClock.elapsedRealtime() - k.start
        stack.put(LiveActivity(
            id = "timer", kind = Kind.TIMER, priority = 50, title = k.label, glyph = "⏱", accent = ORANGE,
            accessory = fmt(if (k.dur > 0) k.dur - el else el), controls = listOf("⏹" to "stoptick")
        ), notify)
    }

    private fun stopTimer() { tick = null; stack.remove("timer") }

    private fun checkTick() {
        val k = tick ?: return
        if (k.dur > 0 && SystemClock.elapsedRealtime() - k.start >= k.dur) {
            stopTimer()
            flash(Kind.DEVICE, "⏰", "انتهى المؤقت", k.label, ORANGE, 6000)
        }
    }

    fun onNotif(sbn: StatusBarNotification) {
        val n = sbn.notification
        if (sbn.packageName == packageName) return
        val ongoing = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = (n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: n.extras.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
        if (ongoing && n.category == "navigation") {
            if (!Prefs.b("f_nav")) return
            val ic = appIcon(sbn.packageName)
            main.post {
                stack.put(LiveActivity(
                    id = "nav:${sbn.packageName}", kind = Kind.NAV, priority = 55, title = title.ifEmpty { "الملاحة" },
                    sub = text, icon = ic, glyph = "🧭", accent = BLUE, intent = n.contentIntent
                ))
            }
            return
        }
        if (!Prefs.b("f_notif")) return
        if (ongoing || (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if (n.category == Notification.CATEGORY_TRANSPORT || n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return
        if (title.isEmpty() && text.isEmpty()) return
        val label = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString() } catch (e: Exception) { sbn.packageName }
        val ic = appIcon(sbn.packageName)
        main.post { flash(Kind.NOTIF, "", if (title.isEmpty()) label else "$label • $title", text, BLUE, 4500, icon = ic, intent = n.contentIntent) }
    }

    fun onNotifRemoved(sbn: StatusBarNotification) {
        if (sbn.notification.category == "navigation") main.post { stack.remove("nav:${sbn.packageName}") }
    }

    private fun appIcon(p: String): Drawable? = try { packageManager.getApplicationIcon(p) } catch (e: Exception) { null }

    // ---------------- الإجراءات ----------------
    private fun scheduleCollapse() {
        main.removeCallbacks(autoCollapse)
        val s = Prefs.i("acs", 8)
        if (s > 0) main.postDelayed(autoCollapse, s * 1000L)
    }

    private fun onAction(a: String) {
        when (a) {
            "tap" -> when (machine.state) {
                IslandState.IDLE -> go(Intent(this, SettingsActivity::class.java))
                IslandState.COMPACT, IslandState.COMPACT_BUBBLE -> { render(Event.TAP); scheduleCollapse() }
                IslandState.EXPANDED -> openCurrent()
                IslandState.HIDDEN -> {}
            }
            "open" -> openCurrent()
            "drag_expand" -> { render(Event.DRAG_EXPAND); scheduleCollapse() }
            "drag_collapse" -> { main.removeCallbacks(autoCollapse); render(Event.DRAG_COLLAPSE) }
            "bubble" -> {
                val s = stack.secondary()
                if (s != null) { stack.pinned = if (stack.pinned == s.id) null else s.id; render() }
            }
            "play" -> curCtl?.let { if (it.playbackState?.state == PlaybackState.STATE_PLAYING) it.transportControls.pause() else it.transportControls.play() }
            "next" -> curCtl?.transportControls?.skipToNext()
            "prev" -> curCtl?.transportControls?.skipToPrevious()
            "accept" -> try { getSystemService(TelecomManager::class.java).acceptRingingCall() } catch (e: Exception) {}
            "decline", "end" -> try { getSystemService(TelecomManager::class.java).endCall() } catch (e: Exception) {}
            "stoptick" -> stopTimer()
            "lock" -> lockScreen()
        }
    }

    private fun lockScreen() {
        try {
            val dpm = getSystemService(DevicePolicyManager::class.java)
            if (dpm.isAdminActive(ComponentName(this, AdminReceiver::class.java))) dpm.lockNow()
            else go(Intent(this, SettingsActivity::class.java))
        } catch (e: Exception) {}
    }

    private fun go(i: Intent) { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    private fun openCurrent() {
        val a = stack.primary()
        if (a == null) { go(Intent(this, SettingsActivity::class.java)); return }
        try {
            when (a.kind) {
                Kind.NOTIF, Kind.NAV -> a.intent?.send()
                Kind.MUSIC -> {
                    val pi = curCtl?.sessionActivity
                    if (pi != null) pi.send()
                    else curCtl?.packageName?.let { p -> packageManager.getLaunchIntentForPackage(p)?.let { go(it) } }
                }
                Kind.CALL -> go(Intent(Intent.ACTION_DIAL))
                Kind.TIMER -> go(Intent(AlarmClock.ACTION_SHOW_ALARMS))
                Kind.CHARGE -> go(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
                Kind.DEVICE -> go(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }
        } catch (e: Exception) {}
    }
}
