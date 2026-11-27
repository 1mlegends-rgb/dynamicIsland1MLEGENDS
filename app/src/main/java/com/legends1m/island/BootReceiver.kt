package com.legends1m.island

import android.content.*
import android.provider.Settings

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Prefs.init(c)
        if (Prefs.b("autostart") && Settings.canDrawOverlays(c)) startIsland(c)
    }
}
