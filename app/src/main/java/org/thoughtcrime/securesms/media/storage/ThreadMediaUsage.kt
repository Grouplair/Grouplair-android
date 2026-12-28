package org.thoughtcrime.securesms.media.storage

/** Downloaded media for one conversation: total bytes and number of attachments. */
data class ThreadMediaUsage(val threadId: Long, val bytes: Long, val count: Int)
