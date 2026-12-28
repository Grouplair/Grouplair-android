package org.thoughtcrime.securesms.media.download

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.session.libsession.database.StorageProtocol
import org.session.libsession.messaging.jobs.AttachmentDownloadJob
import org.session.libsession.messaging.jobs.JobQueue
import org.session.libsignal.utilities.Log
import org.thoughtcrime.securesms.database.AttachmentDatabase
import org.thoughtcrime.securesms.dependencies.ManagerScope
import org.thoughtcrime.securesms.dependencies.OnAppStartupComponent
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/** Downloads media that was skipped on mobile data (or when space was low) as soon as it is allowed again. */
@Singleton
class AutoDownloadCatchUp @Inject constructor(
    private val application: Application,
    private val settings: AutoDownloadSettings,
    private val gate: AutoDownloadGate,
    private val attachments: AttachmentDatabase,
    private val storage: StorageProtocol,
    private val jobQueue: Provider<JobQueue>,
    private val jobFactory: AttachmentDownloadJob.Factory,
    @param:ManagerScope private val scope: CoroutineScope,
) : OnAppStartupComponent {

    private fun metered() = callbackFlow {
        val manager = application.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                trySend(!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
            }
            override fun onLost(network: Network) { trySend(null) }
        }
        manager.registerDefaultNetworkCallback(callback)
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }

    @OptIn(FlowPreview::class)
    override fun onPostAppStarted() {
        scope.launch(Dispatchers.IO) {
            combine(metered().distinctUntilChanged(), settings.changes) { metered, _ -> metered }
                .debounce(3_000)
                .collect { metered -> if (metered != null) runCatching { run() }.onFailure { Log.w(TAG, "Catch-up failed", it) } }
        }
    }

    private fun run() {
        val queued = storage.getAllPendingJobs(AttachmentDownloadJob.KEY).values
            .mapNotNullTo(hashSetOf()) { (it as? AttachmentDownloadJob)?.attachmentID }
        val allowed = HashMap<Long, Boolean>()
        var added = 0
        // Oldest of the selection first: the download pool starts with what was added last
        attachments.getPendingDownloads(System.currentTimeMillis() - MAX_AGE_MS, MAX_ITEMS).asReversed().forEach { p ->
            if (p.attachmentRowId in queued) return@forEach
            val ok = allowed.getOrPut(p.threadId) {
                storage.getRecipientForThread(p.threadId)?.let {
                    settings.shouldAutoDownload(it) && gate.isOpen(it.isGroupOrCommunityRecipient)
                } ?: false
            }
            if (ok) {
                jobQueue.get().add(jobFactory.create(attachmentID = p.attachmentRowId, mmsMessageId = p.messageId))
                added++
            }
        }
        if (added > 0) Log.i(TAG, "Catching up on $added downloads")
    }

    data class Pending(val attachmentRowId: Long, val messageId: Long, val threadId: Long)

    private companion object {
        const val TAG = "AutoDownloadCatchUp"
        const val MAX_AGE_MS = 14L * 24 * 60 * 60 * 1000   // files are gone from the network after that
        const val MAX_ITEMS = 1_000
    }
}
