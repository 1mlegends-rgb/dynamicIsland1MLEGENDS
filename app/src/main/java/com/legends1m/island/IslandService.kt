package com.legends1m.island

import android.app.*
import android.bluetooth.BluetoothDevice
import android.content.*
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.*
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.telephony.TelephonyManager
import android.view.Gravity
import android.view.WindowManager
import java.util.Locale

object Bus { var service: IslandService? = null }

fun startIsland(c: Context, action: String? = null, dur: Long = 0) {
    val i = Intent(c, IslandService::class.java)
    if (action != null) i.action = action
    i.putExtra("dur", dur)
    c.startForegroundService(i)
}

class IslandService : Service() {
    private data class T(val kind: Kind, val title: String, val sub: String, val icon: Drawable?, val accent: Int, val intent: PendingIntent?)
    private data class Tick(val label: String, val start: Long, val dur: Long)

    private val main = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private lateinit var lp: WindowManager.LayoutParams
    private var view: IslandView? = null
    private var sessions: List<MediaController> = emptyList()
    private var curCtl: MediaController? = null
    private var trans: T? = null
    private var tick: Tick? = null
    private var callState = 0
    private var callNum = ""
    private var callStart = 0L
    private var userExpanded = false

    private val clearTrans = Runnable { trans = null; refresh() }
    private val ticker = Runnable { checkTick(); refresh() }
    private val prefL = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> applyPrefs() }
    private val msl = MediaSessionManager.OnActiveSessionsChangedListener { onSessions(it) }
    private val clipL = ClipboardManager.OnPrimaryClipChangedListener {
        if (Prefs.b("f_clip")) flash(T(Kind.DEVICE, "📋 تم النسخ", "", null, 0xFFFF9F0A.toInt(), null), 2000)
    }
    private val mcb = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) { refresh() }
        override fun onPlaybackStateChanged(state: PlaybackState?) { refresh() }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun pct() = (getSystemService(BATTERY_SERVICE) as BatteryManager).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    private fun fmt(ms: Long): String {
        val s = Math.max(0L, ms) / 1000; val h = s / 3600; val m = (s % 3600) / 60; val c = s % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, c) else String.format(Locale.US, "%02d:%02d", m, c)
    }

    private val rcv = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (isInitialStickyBroadcast) return
            when (i.action) {
                Intent.ACTION_POWER_CONNECTED -> if (Prefs.b("f_charge")) flash(T(Kind.CHARGE, "⚡ ${pct()}%", "قيد الشحن", null, 0xFF30D158.toInt(), null), 3500)
                Intent.ACTION_POWER_DISCONNECTED -> if (Prefs.b("f_charge")) flash(T(Kind.CHARGE, "🔋 ${pct()}%", "تم فصل الشاحن", null, 0xFF8E8E93.toInt(), null), 2500)
                Intent.ACTION_BATTERY_LOW -> if (Prefs.b("f_charge")) flash(T(Kind.CHARGE, "🪫 ${pct()}%", "البطارية منخفضة", null, 0xFFFF375F.toInt(), null), 4000)
                Intent.ACTION_HEADSET_PLUG -> if (Prefs.b("f_headset")) {
                    val on = i.getIntExtra("state", 0) == 1
                    flash(T(Kind.DEVICE, if (on) "🎧 سماعة متصلة" else "🎧 تم فصل السماعة", "", null, 0xFF0A84FF.toInt(), null), 2500)
                }
                BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED -> if (Prefs.b("f_bt")) {
                    val on = i.action == BluetoothDevice.ACTION_ACL_CONNECTED
                    val n = try { i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)?.name } catch (e: Exception) { null }
                    flash(T(Kind.DEVICE, "🔵 ${n ?: "Bluetooth"}", if (on) "متصل" else "تم الفصل", null, 0xFF0A84FF.toInt(), null), 2500)
                }
                TelephonyManager.ACTION_PHONE_STATE_CHANGED -> {
                    val num = i.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
                    when (i.getStringExtra(TelephonyManager.EXTRA_STATE)) {
                        TelephonyManager.EXTRA_STATE_RINGING -> { callState = 1; if (num != null) callNum = num }
                        TelephonyManager.EXTRA_STATE_OFFHOOK -> { if (callState != 2) callStart = SystemClock.elapsedRealtime(); callState = 2 }
                        TelephonyManager.EXTRA_STATE_IDLE -> { callState = 0; callNum = "" }
                    }
                    refresh()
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
            addAction(Intent.ACTION_BATTERY_LOW); addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED); addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        }
        registerReceiver(rcv, f)
        getSystemService(ClipboardManager::class.java).addPrimaryClipChangedListener(clipL)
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
                tick = Tick(if (d > 0) "مؤقت" else "ساعة إيقاف", SystemClock.elapsedRealtime(), d); refresh()
            }
            "stoptick" -> { tick = null; refresh() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        Bus.service = null
        main.removeCallbacksAndMessages(null)
        try { unregisterReceiver(rcv) } catch (e: Exception) {}
        try { Prefs.sp.unregisterOnSharedPreferenceChangeListener(prefL) } catch (e: Exception) {}
        try { getSystemService(ClipboardManager::class.java).removePrimaryClipChangedListener(clipL) } catch (e: Exception) {}
        try { getSystemService(MediaSessionManager::class.java).removeOnActiveSessionsChangedListener(msl) } catch (e: Exception) {}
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
        v.refreshStyle(); refresh()
    }

    private fun applyPrefs() {
        lp.x = dp(Prefs.i("x", 0)); lp.y = dp(Prefs.i("y", 6))
        view?.refreshStyle(); refresh()
        try { view?.let { wm.updateViewLayout(it, lp) } } catch (e: Exception) {}
    }

    fun connectMedia() {
        try {
            val msm = getSystemService(MediaSessionManager::class.java)
            val cn = ComponentName(this, NotifListener::class.java)
            msm.removeOnActiveSessionsChangedListener(msl)
            msm.addOnActiveSessionsChangedListener(msl, cn)
            onSessions(msm.getActiveSessions(cn))
        } catch (e: SecurityException) { /* notification access not granted yet */ }
    }

    fun onSessions(list: List<MediaController>?) {
        sessions.forEach { try { it.unregisterCallback(mcb) } catch (e: Exception) {} }
        sessions = list ?: emptyList()
        sessions.forEach { it.registerCallback(mcb, main) }
        refresh()
    }

    fun onNotif(sbn: StatusBarNotification) {
        if (!Prefs.b("f_notif") || sbn.packageName == packageName) return
        val n = sbn.notification
        if ((n.flags and Notification.FLAG_ONGOING_EVENT) != 0 || (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if (n.category == Notification.CATEGORY_TRANSPORT || n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = (n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: n.extras.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
        if (title.isEmpty() && text.isEmpty()) return
        val label = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString() } catch (e: Exception) { sbn.packageName }
        val ic = appIcon(sbn.packageName)
        main.post { flash(T(Kind.NOTIF, if (title.isEmpty()) label else "$label • $title", text, ic, 0xFF0A84FF.toInt(), n.contentIntent), 4500) }
    }

    private fun appIcon(p: String): Drawable? = try { packageManager.getApplicationIcon(p) } catch (e: Exception) { null }

    private fun flash(t: T, ms: Long) { trans = t; main.removeCallbacks(clearTrans); main.postDelayed(clearTrans, ms); refresh() }

    private fun pickCtl(): MediaController? =
        sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: if (userExpanded) sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PAUSED } else null

    private fun checkTick() {
        val k = tick ?: return
        if (k.dur > 0 && SystemClock.elapsedRealtime() - k.start >= k.dur) {
            tick = null
            flash(T(Kind.DEVICE, "⏰ انتهى المؤقت", k.label, null, 0xFFFF9F0A.toInt(), null), 6000)
        }
    }

    private fun refresh() {
        val v = view ?: return
        val ue = userExpanded
        val t = trans
        val k = tick
        val c = pickCtl()
        curCtl = null
        when {
            callState != 0 && Prefs.b("f_call") -> v.present(
                Kind.CALL, if (callState == 1) "📞 مكالمة واردة" else "📞 مكالمة جارية",
                if (callState == 1) callNum else fmt(SystemClock.elapsedRealtime() - callStart), null, 0xFF30D158.toInt(), ue, false)
            t != null -> v.present(t.kind, t.title, t.sub, t.icon, t.accent, ue, false)
            k != null && Prefs.b("f_timer") -> {
                val el = SystemClock.elapsedRealtime() - k.start
                v.present(Kind.TIMER, "⏱ ${k.label}", fmt(if (k.dur > 0) k.dur - el else el), null, 0xFFFF9F0A.toInt(), ue, false)
            }
            c != null && Prefs.b("f_music") -> {
                curCtl = c
                val m = c.metadata
                val title = m?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "—"
                val artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: m?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: ""
                val bmp = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
                val ic: Drawable? = if (bmp != null) BitmapDrawable(resources, bmp) else appIcon(c.packageName)
                v.present(Kind.MUSIC, title, artist, ic, Prefs.accent(), ue, c.playbackState?.state == PlaybackState.STATE_PLAYING)
            }
            else -> { userExpanded = false; v.present(Kind.IDLE, "", "", null, Color.WHITE, false, false) }
        }
        main.removeCallbacks(ticker)
        if (callState == 2 || tick != null) main.postDelayed(ticker, 1000)
    }

    private fun onAction(a: String) {
        when (a) {
            "expand" -> if (view?.kind != Kind.IDLE) { userExpanded = true; refresh() }
            "collapse" -> { userExpanded = false; refresh() }
            "play" -> curCtl?.let { if (it.playbackState?.state == PlaybackState.STATE_PLAYING) it.transportControls.pause() else it.transportControls.play() }
            "next" -> curCtl?.transportControls?.skipToNext()
            "prev" -> curCtl?.transportControls?.skipToPrevious()
            "tap" -> openCurrent()
        }
    }

    private fun go(i: Intent) { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    private fun openCurrent() {
        val v = view ?: return
        try {
            when (v.kind) {
                Kind.NOTIF -> trans?.intent?.send()
                Kind.MUSIC -> {
                    val pi = curCtl?.sessionActivity
                    if (pi != null) pi.send()
                    else curCtl?.packageName?.let { p -> packageManager.getLaunchIntentForPackage(p)?.let { go(it) } }
                }
                Kind.CALL -> go(Intent(Intent.ACTION_DIAL))
                Kind.TIMER -> { tick = null; refresh() }
                Kind.CHARGE -> go(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
                Kind.DEVICE -> go(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                Kind.IDLE -> go(Intent(this, SettingsActivity::class.java))
            }
        } catch (e: Exception) {}
    }
}
