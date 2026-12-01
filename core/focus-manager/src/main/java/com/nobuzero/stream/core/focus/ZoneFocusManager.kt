package com.nobuzero.stream.core.focus

/**
 * Platform-neutral focus history, directional zone routing, and modal focus-return stack.
 * Guarantees deterministic D-pad navigation on TV and predictable focus restoration on Mobile/Desktop.
 */
class ZoneFocusManager {
    enum class Direction { UP, DOWN, LEFT, RIGHT }

    data class FocusTarget(val zone: String, val itemKey: String?)

    private val lastFocused = linkedMapOf<String, String>()
    private val routes = mutableMapOf<Pair<String, Direction>, String>()
    private val modalReturnStack = ArrayDeque<FocusTarget>()

    var activeZone: String? = null
        private set

    fun registerRoute(fromZone: String, direction: Direction, toZone: String) {
        routes[fromZone to direction] = toZone
    }

    fun enter(zone: String): String? {
        activeZone = zone
        return lastFocused[zone]
    }

    fun remember(zone: String, itemKey: String) {
        lastFocused[zone] = itemKey
        activeZone = zone
    }

    fun lastFocusedKey(zone: String): String? = lastFocused[zone]

    fun transfer(direction: Direction): FocusTarget? {
        val nextZone = activeZone?.let { routes[it to direction] } ?: return null
        activeZone = nextZone
        return FocusTarget(nextZone, lastFocused[nextZone])
    }

    /**
     * Enters a modal/popup micro-zone (e.g., Player Quality/Subtitle/Audio popup or Detail overlay)
     * while pushing the exact caller zone + item key onto the return stack.
     */
    fun pushModalZone(modalZone: String, returnZone: String? = activeZone, returnItemKey: String? = null): String? {
        val originZone = returnZone ?: activeZone
        if (originZone != null) {
            val keyToRestore = returnItemKey ?: lastFocused[originZone]
            modalReturnStack.addLast(FocusTarget(originZone, keyToRestore))
        }
        activeZone = modalZone
        return lastFocused[modalZone]
    }

    /**
     * Exits the current modal/popup micro-zone and returns the exact zone + item key that opened it.
     */
    fun popModalZone(): FocusTarget? {
        val previous = modalReturnStack.removeLastOrNull() ?: return null
        activeZone = previous.zone
        return previous
    }

    fun restore(zone: String): String? = enter(zone)

    fun clearModalStack() {
        modalReturnStack.clear()
    }
}
