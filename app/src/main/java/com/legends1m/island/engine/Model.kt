package com.legends1m.island.engine

import android.app.PendingIntent
import android.graphics.drawable.Drawable

enum class Kind { MUSIC, NOTIF, CHARGE, CALL, DEVICE, TIMER, NAV }
enum class IslandState { HIDDEN, IDLE, COMPACT, COMPACT_BUBBLE, EXPANDED }
enum class Event { ACTIVITY, TAP, DRAG_EXPAND, DRAG_COLLAPSE, SWIPE_UP, TIMEOUT, HIDE, SHOW }

/** نشاط حي واحد يغذّيه مصدر بيانات حقيقي (انظر EVENTS.md). */
data class LiveActivity(
    val id: String,
    val kind: Kind,
    val priority: Int,
    val title: String,
    val sub: String = "",
    val icon: Drawable? = null,
    val glyph: String = "",
    val accent: Int = 0xFF30D158.toInt(),
    val accessory: String = "",
    val controls: List<Pair<String, String>> = emptyList(),
    val prog: Int = -1,
    val wave: Boolean = false,
    val autoExpand: Boolean = false,
    val ttlMs: Long = 0,
    val intent: PendingIntent? = null
) {
    val persistent: Boolean get() = kind == Kind.MUSIC || kind == Kind.TIMER || kind == Kind.CALL || kind == Kind.NAV
}
