package org.thoughtcrime.securesms.media.download

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Runs at most [parallel] items at a time, the most recently added first. Keeps a backlog of hundreds of
 * media downloads from starting all at once, and shows what is new before what is old.
 */
class NewestFirstPool<T>(
    private val scope: CoroutineScope,
    private val parallel: Int,
    private val block: suspend (T) -> Unit,
) {
    private val waiting = ArrayDeque<T>()
    private var workers = 0

    fun submit(item: T) {
        val startWorker = synchronized(waiting) {
            waiting.addLast(item)
            (workers < parallel).also { if (it) workers++ }
        }
        if (startWorker) scope.launch { work() }
    }

    private suspend fun work() {
        while (true) {
            val next = synchronized(waiting) {
                if (waiting.isEmpty()) {
                    workers--
                    return
                }
                waiting.removeLast()
            }
            block(next)
        }
    }
}
