package com.legends1m.island.engine

data class Ctx(val hidden: Boolean, val primaryId: String?, val hasSecondary: Boolean, val forceExpand: Boolean)

/** State Machine صريحة. الانتقالات الموثّقة في STATES.json. */
class IslandStateMachine(private val ctx: () -> Ctx) {
    var state = IslandState.IDLE
        private set
    private var expandedFor: String? = null

    fun dispatch(e: Event): IslandState {
        val c = ctx()
        val base = when {
            c.primaryId == null -> IslandState.IDLE
            c.hasSecondary -> IslandState.COMPACT_BUBBLE
            else -> IslandState.COMPACT
        }
        val next: IslandState = if (c.hidden) {
            expandedFor = null
            IslandState.HIDDEN
        } else when (state) {
            IslandState.HIDDEN -> {
                if (c.forceExpand && c.primaryId != null) { expandedFor = c.primaryId; IslandState.EXPANDED } else base
            }
            IslandState.IDLE -> {
                if (c.forceExpand && c.primaryId != null) { expandedFor = c.primaryId; IslandState.EXPANDED } else base
            }
            IslandState.COMPACT, IslandState.COMPACT_BUBBLE -> {
                if ((e == Event.TAP || e == Event.DRAG_EXPAND) && c.primaryId != null) {
                    expandedFor = c.primaryId; IslandState.EXPANDED
                } else if (c.forceExpand && c.primaryId != null) {
                    expandedFor = c.primaryId; IslandState.EXPANDED
                } else base
            }
            IslandState.EXPANDED -> {
                if (e == Event.SWIPE_UP || e == Event.DRAG_COLLAPSE || e == Event.TIMEOUT) {
                    expandedFor = null; base
                } else if (c.primaryId != null && (c.forceExpand || c.primaryId == expandedFor)) {
                    IslandState.EXPANDED
                } else {
                    expandedFor = null; base
                }
            }
        }
        state = next
        return next
    }
}
