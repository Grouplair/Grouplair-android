package org.thoughtcrime.securesms.accounts

/** Keeps track of what an account process is still doing, so it can end itself as soon as there is nothing left. */
class IdleTracker(private val now: () -> Long) {
    private var running = 0
    private var keepUntil = Long.MIN_VALUE

    @Synchronized fun begin() { running++ }

    /** [lingerMs]: how long to stay after this, for what the work set in motion (notifications, push registration, a call). */
    @Synchronized fun end(lingerMs: Long) {
        running--
        keepUntil = maxOf(keepUntil, now() + lingerMs)
    }

    /** 0 = done, [BUSY] = something is running, else the time left to linger. */
    @Synchronized fun idleInMs(): Long = when {
        running > 0 -> BUSY
        keepUntil == Long.MIN_VALUE -> 0
        else -> (keepUntil - now()).coerceAtLeast(0)
    }

    companion object { const val BUSY = -1L }
}
