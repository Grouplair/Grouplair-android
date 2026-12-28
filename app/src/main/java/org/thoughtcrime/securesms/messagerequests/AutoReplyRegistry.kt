package org.thoughtcrime.securesms.messagerequests

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Remembers the sent-timestamps of automatic replies, so that when our own copy of such a message
 * comes back (multi-device sync) it does not mark the conversation as read.
 */
@Singleton
class AutoReplyRegistry(private val maxEntries: Int) {
    @Inject constructor() : this(200)

    private val timestamps = LinkedHashSet<Long>()

    @Synchronized
    fun register(sentTimestamp: Long) {
        timestamps.add(sentTimestamp)
        while (timestamps.size > maxEntries) timestamps.remove(timestamps.first())
    }

    @Synchronized
    fun isAutoReply(sentTimestamp: Long): Boolean = sentTimestamp in timestamps
}
