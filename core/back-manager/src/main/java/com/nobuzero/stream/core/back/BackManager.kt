package com.nobuzero.stream.core.back

/**
 * Priority-based Back dispatch stack.
 * Highest-priority active micro-zone consumes Back first:
 * DIALOG(100) > PLAYER_POPUP(95) > SETTINGS_POPUP(92) > PLAYER_CONTROLS(90) > PLAYER(85) > DETAIL(70) > SETTINGS(60) > ZONE(50) > NAVIGATION(10).
 */
class BackManager {
    enum class Layer(val priority: Int) {
        DIALOG(100),
        PLAYER_POPUP(95),
        SETTINGS_POPUP(92),
        PLAYER_CONTROLS(90),
        PLAYER(85),
        DETAIL(70),
        SETTINGS(60),
        ZONE(50),
        NAVIGATION(10)
    }

    private data class Entry(val layer: Layer, val handler: () -> Boolean)
    private val handlers = mutableMapOf<Layer, Entry>()

    fun register(layer: Layer, handler: () -> Boolean) {
        handlers[layer] = Entry(layer, handler)
    }

    fun unregister(layer: Layer) {
        handlers.remove(layer)
    }

    fun hasHandlers(): Boolean = handlers.isNotEmpty()

    fun dispatchBack(): Boolean {
        val ordered = handlers.values.sortedByDescending { it.layer.priority }
        for (entry in ordered) {
            if (entry.handler()) return true
        }
        return false
    }
}
