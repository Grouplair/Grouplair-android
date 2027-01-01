package org.thoughtcrime.securesms.database

import org.session.libsession.messaging.sending_receiving.MessageParser.Companion.CLOCK_MARGIN_MS

/** Grouplair: limits for "read up to here". [now] = network time, null while we don't have it (then nothing is limited). */
internal object LastRead {
    private const val DAY_MS = 24 * 3_600_000L

    fun cap(time: Long, now: Long?): Long = if (now == null) time else minOf(time, now + CLOCK_MARGIN_MS)

    /** A stored marker far ahead hides everything new; it may be set back. */
    fun isAhead(stored: Long, now: Long?): Boolean = now != null && stored > now + DAY_MS
}
