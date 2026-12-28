package org.thoughtcrime.securesms.media.storage

import org.session.libsession.database.StorageProtocol
import org.session.libsession.messaging.sending_receiving.attachments.AttachmentId
import org.thoughtcrime.securesms.database.AttachmentDatabase
import javax.inject.Inject
import javax.inject.Singleton

/** [AttachmentStore] backed by the real attachment table; applies [ClearRules] to every candidate. */
@Singleton
class DatabaseAttachmentStore @Inject constructor(
    private val attachmentDatabase: AttachmentDatabase,
    private val storage: StorageProtocol,
    private val savedMedia: SavedMedia,
) : AttachmentStore {

    override fun usagePerThread(): List<ThreadMediaUsage> = attachmentDatabase.getMediaUsagePerThread()

    override fun clearCandidates(threadId: Long?, olderThanMillis: Long?): List<AttachmentId> {
        val saved = savedMedia.all()
        return attachmentDatabase.getClearCandidates(threadId, olderThanMillis)
            .filter { c ->
                ClearRules.canClear(
                    state = c.transferState,
                    url = c.url,
                    hasPendingUpload = storage.getAttachmentUploadJob(c.id.rowId) != null,
                    saved = SavedMedia.key(c.id) in saved
                )
            }
            .map { it.id }
    }

    override fun clearAttachmentData(id: AttachmentId): Long = attachmentDatabase.clearAttachmentData(id)

    override fun finishClearing() = attachmentDatabase.clearImageCache()
}
