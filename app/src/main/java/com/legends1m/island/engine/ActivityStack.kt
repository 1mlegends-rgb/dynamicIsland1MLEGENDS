package com.legends1m.island.engine

import android.os.Handler

/** تجميع الأنشطة المتزامنة، الأولوية، TTL، واختيار primary/secondary. */
class ActivityStack(private val main: Handler, private val onChange: () -> Unit) {
    private val items = LinkedHashMap<String, LiveActivity>()
    private val timers = HashMap<String, Runnable>()
    var pinned: String? = null

    private fun cancelTimer(id: String) { timers.remove(id)?.let { main.removeCallbacks(it) } }

    fun put(a: LiveActivity, notify: Boolean = true) {
        cancelTimer(a.id)
        items.remove(a.id)
        items[a.id] = a
        if (a.ttlMs > 0) {
            val r = Runnable {
                timers.remove(a.id); items.remove(a.id)
                if (pinned == a.id) pinned = null
                onChange()
            }
            timers[a.id] = r
            main.postDelayed(r, a.ttlMs)
        }
        if (notify) onChange()
    }

    fun remove(id: String) {
        cancelTimer(id)
        if (items.remove(id) != null) {
            if (pinned == id) pinned = null
            onChange()
        }
    }

    private fun sorted(): List<LiveActivity> = items.values.reversed().sortedByDescending { it.priority }

    fun primary(): LiveActivity? = pinned?.let { items[it] } ?: sorted().firstOrNull()

    fun secondary(): LiveActivity? {
        val p = primary()
        return sorted().firstOrNull { it.id != p?.id && it.persistent }
    }
}
