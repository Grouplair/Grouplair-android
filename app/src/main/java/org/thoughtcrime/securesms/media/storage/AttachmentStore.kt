package org.thoughtcrime.securesms.media.storage

import org.session.libsession.messaging.sending_receiving.attachments.AttachmentId

/** What the media storage feature needs from the attachment database. */
interface AttachmentStore {
    fun usagePerThread(): List<ThreadMediaUsage>

    /** Attachments that may be cleared, optionally limited to one thread and/or messages sent before a time. */
    fun clearCandidates(threadId: Long?, olderThanMillis: Long?): List<AttachmentId>

    /** Removes the local file of one attachment; returns bytes freed (0 when skipped). */
    fun clearAttachmentData(id: AttachmentId): Long

    /** Called once after a batch that cleared something (e.g. drop the image cache once, not per file). */
    fun finishClearing()
}
