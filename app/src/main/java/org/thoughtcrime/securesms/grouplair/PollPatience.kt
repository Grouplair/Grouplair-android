package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/**
 * How long a poll waits for one node before the next poll tries another one. A node that hangs would otherwise hold up all
 * messages for two minutes. Doubles after every time-out (up to those two minutes), so a slow connection still gets through.
 */
class PollPatience(private val startMs: Long = 12_000, private val maxMs: Long = 120_000) {
    @Volatile private var waitMs = startMs

    fun answered() { waitMs = startMs }

    suspend fun <T : Any> orGiveUp(block: suspend () -> T): T {
        val limit = waitMs
        return withTimeoutOrNull(limit) { block() } ?: run {
            waitMs = (limit * 2).coerceAtMost(maxMs)
            throw IOException("No answer from this node in $limit ms")
        }
    }
}
