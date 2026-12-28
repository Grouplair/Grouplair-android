package org.thoughtcrime.securesms.conversation.v2

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decides when a FAILED attachment download may be retried automatically (when it comes into view or
 * the network returns), so the user does not have to keep tapping "retry". Limits: at most one
 * automatic retry per attachment every [MIN_INTERVAL_MS], and [MAX_AUTO_RETRIES] per process.
 * A manual retry calls [reset].
 */
@Singleton
class AutoRetryPolicy(private val clock: () -> Long) {

    @Inject
    constructor() : this(System::currentTimeMillis)

    private class History(var count: Int, var lastAt: Long)

    private val history = HashMap<Long, History>()

    @Synchronized
    fun shouldAutoRetry(attachmentRowId: Long): Boolean {
        val now = clock()
        val h = history[attachmentRowId]
        if (h == null) {
            history[attachmentRowId] = History(1, now)
            return true
        }
        if (h.count >= MAX_AUTO_RETRIES || now - h.lastAt < MIN_INTERVAL_MS) return false
        h.count++
        h.lastAt = now
        return true
    }

    @Synchronized
    fun reset(attachmentRowId: Long) {
        history.remove(attachmentRowId)
    }

    companion object {
        const val MIN_INTERVAL_MS = 30_000L
        const val MAX_AUTO_RETRIES = 5
    }
}
