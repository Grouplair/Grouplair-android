package org.thoughtcrime.securesms.video

/**
 * Holds at most one player. Replacing or clearing it always releases the previous one, so a recycled
 * page can never leave an orphaned player playing in the background.
 */
class PlayerSlot<P : Any>(private val release: (P) -> Unit) {
    var current: P? = null
        private set

    fun replace(player: P): P {
        current?.let(release)
        current = player
        return player
    }

    fun clear() {
        current?.let(release)
        current = null
    }
}
