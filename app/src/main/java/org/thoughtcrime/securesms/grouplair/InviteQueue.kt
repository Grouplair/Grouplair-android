package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/**
 * Sends invites with at most [AT_ONCE] on their way: as soon as one is sent (not once it is accepted) the next one goes.
 * Session starts them all at once, which breaks down with hundreds of people.
 */
class InviteQueue(
    /** Shared by all invite jobs, so two big invites together still have the same limit, and take turns. */
    private val slots: Semaphore = SHARED_SLOTS,
) {
    /**
     * @param stillWanted checked before every invite; false (group gone, no longer admin) stops the queue
     * @param online suspends while the phone has no network, so nobody's attempts are used up then
     * @param progress called for every person who is done: sent, or failed for the last time
     * @param checkpoint gets the results since the last checkpoint and the people still to do. Not called per person,
     *   because every checkpoint uploads the whole member list. A failure is only reported after the last attempt.
     * @return false when it stopped early because of [stillWanted]
     */
    suspend fun run(
        ids: List<String>,
        stillWanted: () -> Boolean,
        send: suspend (String) -> Unit,
        online: suspend () -> Unit = {},
        progress: (people: Int) -> Unit = {},
        checkpoint: suspend (results: Map<String, Result<Unit>>, remaining: List<String>) -> Unit,
    ): Boolean {
        val remaining = LinkedHashSet(ids)
        val unsaved = LinkedHashMap<String, Result<Unit>>()
        val lock = Mutex()

        suspend fun save() {
            if (unsaved.isEmpty()) return
            remaining -= unsaved.keys
            checkpoint(unsaved.toMap(), remaining.toList())
            unsaved.clear()
        }

        for (attempt in 0..RETRY_WAITS_MS.size) {
            if (attempt > 0) delay(RETRY_WAITS_MS[attempt - 1])
            val lastAttempt = attempt == RETRY_WAITS_MS.size
            var stopped = false

            coroutineScope {
                for (id in remaining.toList()) {
                    slots.acquire()
                    // After waiting for the slot: the network can be lost in the meantime
                    val go = try { online(); stillWanted() } catch (e: Throwable) { slots.release(); throw e }
                    if (!go) {
                        slots.release()
                        stopped = true
                        break
                    }
                    // Undispatched: from here on the slot is always given back
                    launch(start = CoroutineStart.UNDISPATCHED) {
                        val result = try { sendOne(id, send) } finally { slots.release() }
                        if (result.isSuccess || lastAttempt) lock.withLock {
                            unsaved[id] = result
                            progress(1)
                            if (unsaved.size >= CHECKPOINT_SIZE) save()
                        }
                    }
                }
            }

            if (stopped) return false
            save()
            if (remaining.isEmpty()) return true
        }
        return true
    }

    private suspend fun sendOne(id: String, send: suspend (String) -> Unit): Result<Unit> = try {
        // One send that hangs must not keep its slot
        withTimeoutOrNull(SEND_TIMEOUT_MS) { send(id); Result.success(Unit) }
            ?: Result.failure(IOException("Invite timed out"))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    companion object {
        const val AT_ONCE = 20
        const val CHECKPOINT_SIZE = 100
        /** Every send already moves on to another node after 5, 10 and 15 s (firstToFinish). */
        private const val SEND_TIMEOUT_MS = 30_000L
        private val RETRY_WAITS_MS = longArrayOf(5_000, 20_000)
        private val SHARED_SLOTS = Semaphore(AT_ONCE)

        /** People per "was added" message: with more than about 1100 IDs it no longer fits in one message (76.8 kB). */
        const val MAX_IDS_PER_NOTICE = 500
    }
}
