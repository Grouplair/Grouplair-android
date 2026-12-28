package org.thoughtcrime.securesms.conversation.v2

import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.Channel.Factory.UNLIMITED
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import org.session.libsession.database.MessageDataProvider
import org.session.libsession.database.StorageProtocol
import org.session.libsession.messaging.jobs.AttachmentDownloadJob
import org.session.libsession.messaging.jobs.AttachmentUploadJob
import org.session.libsession.messaging.jobs.JobQueue
import org.session.libsession.messaging.sending_receiving.attachments.AttachmentState
import org.session.libsession.messaging.sending_receiving.attachments.DatabaseAttachment
import org.session.libsignal.utilities.Log
import org.thoughtcrime.securesms.database.model.MessageId
import org.thoughtcrime.securesms.util.NetworkConnectivity
import org.thoughtcrime.securesms.media.download.AutoDownloadSettings
import org.thoughtcrime.securesms.util.flatten
import org.thoughtcrime.securesms.util.timedBuffer
import javax.inject.Provider

/**
 * [AttachmentDownloadHandler] is responsible for handling attachment download requests. These
 * requests will go through different level of checking before they are queued for download.
 *
 * To use this handler, call [downloadPendingAttachment] with the attachment that needs to be
 * downloaded. The call to [downloadPendingAttachment] is cheap and can be called multiple times.
 */
class AttachmentDownloadHandler @AssistedInject constructor(
    private val storage: StorageProtocol,
    private val messageDataProvider: MessageDataProvider,
    @Assisted private val scope: CoroutineScope,
    private val downloadJobFactory: AttachmentDownloadJob.Factory,
    private val jobQueue: Provider<JobQueue>,
    private val autoRetryPolicy: AutoRetryPolicy,
    private val networkConnectivity: NetworkConnectivity,
    private val autoDownloadSettings: AutoDownloadSettings,
    private val autoDownloadGate: org.thoughtcrime.securesms.media.download.AutoDownloadGate,
) {
    /** [manual] = the user tapped download/retry; automatic requests follow the auto-download settings. */
    private data class Request(val attachment: DatabaseAttachment, val manual: Boolean)

    companion object {
        private const val BUFFER_TIMEOUT_MILLS = 500L
        private const val BUFFER_MAX_ITEMS = 10
        private const val LOG_TAG = "AttachmentDownloadHelper"
    }

    private val downloadRequests = Channel<Request>(UNLIMITED)

    // Last FAILED attachments seen on screen, re-offered when the network comes back.
    private val recentFailed = object : LinkedHashMap<Long, DatabaseAttachment>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, DatabaseAttachment>?) = size > 100
    }

    init {
        // Sucsession: when the network comes back, retry failed downloads that were on screen
        scope.launch(Dispatchers.Default) {
            var wasOnline = true
            networkConnectivity.networkAvailable.collect { online ->
                if (online && !wasOnline) retryVisibleFailed()
                wasOnline = online
            }
        }

        scope.launch(Dispatchers.Default) {
            downloadRequests
                .receiveAsFlow()
                .timedBuffer(BUFFER_TIMEOUT_MILLS, BUFFER_MAX_ITEMS)
                .map(::filterEligibleAttachments)
                .flatten()
                .collect { attachment ->
                    jobQueue.get().add(
                        downloadJobFactory.create(
                            attachmentID = attachment.attachmentId.rowId,
                            mmsMessageId = attachment.mmsId
                        )
                    )
                }
        }
    }

    /**
     * Filter attachments that are eligible for creating download jobs.
     *
     */
    private fun filterEligibleAttachments(attachments: List<Request>): List<DatabaseAttachment> {
        val pendingAttachmentIDs = storage
            .getAllPendingJobs(AttachmentDownloadJob.KEY, AttachmentUploadJob.KEY)
            .values
            .mapNotNull {
                (it as? AttachmentUploadJob)?.attachmentID
                    ?: (it as? AttachmentDownloadJob)?.attachmentID
            }
            .toSet()


        return attachments.filter { request ->
            eligibleForDownloadTask(
                request,
                pendingAttachmentIDs,
            )
        }.map { it.attachment }
    }

    /**
     * Check if the attachment is eligible for download task.
     */
    private fun eligibleForDownloadTask(
        request: Request,
        pendingJobsAttachmentRowIDs: Set<Long>,
    ): Boolean {
        val attachment = request.attachment
        // Before the check below: a job that is already waiting must also pass the network check after a tap
        if (request.manual) autoDownloadGate.markManual(attachment.attachmentId.rowId)
        if (attachment.attachmentId.rowId in pendingJobsAttachmentRowIDs) {
            return false
        }

        val threadID = storage.getThreadIdForMms(attachment.mmsId)

        if (request.manual) {
            // The user asked for it: record the per-chat opt-in so the job is allowed to run.
            // (An explicit per-chat "off" still blocks *automatic* downloads.)
            storage.getRecipientForThread(threadID)?.let { r ->
                if (r.autoDownloadAttachments != true && !autoDownloadSettings.shouldAutoDownload(r)) storage.setAutoDownloadAttachments(r.address, true)
            }
            return true
        }

        val isGroup = storage.getRecipientForThread(threadID)?.isGroupOrCommunityRecipient == true
        return autoDownloadGate.isOpen(isGroup) && AttachmentDownloadJob.eligibleForAutoDownload(
            threadID = threadID,
            storage = storage,
            messageDataProvider = messageDataProvider,
            mmsId = attachment.mmsId,
            autoDownloadSettings = autoDownloadSettings,
        )
    }


    fun downloadPendingAttachment(attachment: DatabaseAttachment) {
        if (attachment.transferState == AttachmentState.FAILED.value) {
            autoRetryFailed(attachment)
            return
        }
        if (attachment.transferState != AttachmentState.PENDING.value) {
            Log.i(
                LOG_TAG,
                "Attachment ${attachment.attachmentId} is not pending nor failed, skipping download (state = ${attachment.transferState})}"
            )
            return
        }

        downloadRequests.trySend(Request(attachment, manual = false))
    }

    /**
     * Sucsession: a FAILED incoming attachment that is on screen is retried automatically
     * (throttled by [AutoRetryPolicy]); outgoing ones failed to *upload* and are left alone.
     */
    private fun autoRetryFailed(attachment: DatabaseAttachment) {
        if (messageDataProvider.isOutgoingMessage(MessageId(attachment.mmsId, true))) return
        synchronized(recentFailed) { recentFailed[attachment.attachmentId.rowId] = attachment }
        if (autoRetryPolicy.shouldAutoRetry(attachment.attachmentId.rowId)) {
            Log.i(LOG_TAG, "Auto-retrying failed attachment ${attachment.attachmentId}")
            downloadRequests.trySend(Request(attachment, manual = false))
        }
    }

    /** Called when the network comes back: retry the failed attachments that were on screen. */
    fun retryVisibleFailed() {
        val items = synchronized(recentFailed) { recentFailed.values.toList() }
        items.forEach { attachment ->
            val current = messageDataProvider.getDatabaseAttachment(attachment.attachmentId.rowId) ?: return@forEach
            if (current.transferState == AttachmentState.FAILED.value) autoRetryFailed(current)
            else synchronized(recentFailed) { recentFailed.remove(attachment.attachmentId.rowId) }
        }
    }

    /** The user tapped these: download what failed, was cleared, or is still waiting (e.g. for Wi-Fi). */
    fun retryFailedAttachments(attachments: List<DatabaseAttachment>){
        attachments.forEach { attachment ->
            if (attachment.transferState != AttachmentState.FAILED.value &&
                attachment.transferState != AttachmentState.CLEARED.value &&
                attachment.transferState != AttachmentState.PENDING.value) {
                Log.d(
                    LOG_TAG,
                    "Attachment ${attachment.attachmentId} is not waiting nor failed, skipping download"
                )

                return@forEach
            }

            autoRetryPolicy.reset(attachment.attachmentId.rowId)
            downloadRequests.trySend(Request(attachment, manual = true))
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)): AttachmentDownloadHandler
    }
}
