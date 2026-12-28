package org.thoughtcrime.securesms.conversation.v2

import android.net.ConnectivityManager
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.session.libsession.database.StorageProtocol
import org.session.libsession.messaging.jobs.AttachmentDownloadJob
import org.session.libsession.messaging.jobs.JobQueue
import org.session.libsession.messaging.sending_receiving.attachments.AttachmentId
import org.session.libsession.messaging.sending_receiving.attachments.AttachmentState
import org.session.libsession.messaging.sending_receiving.attachments.DatabaseAttachment
import org.thoughtcrime.securesms.media.download.AutoDownloadGate

/** Media in a group on mobile data: not automatic, but a tap must always download it. */
class AttachmentDownloadHandlerTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val storage = mockk<StorageProtocol>(relaxed = true) {
        every { getAllPendingJobs(*anyVararg()) } returns emptyMap()
        every { getRecipientForThread(any()) } returns null
    }
    private val queue = mockk<JobQueue>(relaxed = true)
    // Real manual list; the network choice keeps automatic downloads closed
    private val gate = AutoDownloadGate(
        application = mockk(relaxed = true) {
            every { filesDir.usableSpace } returns 1L
            // Without this the relaxed mock gives an Object, and the crash showed up in whatever test ran next
            every { getSystemService(ConnectivityManager::class.java) } returns null
        },
        settings = mockk(relaxed = true),
    )
    private val handler = AttachmentDownloadHandler(
        storage = storage,
        messageDataProvider = mockk(relaxed = true),
        scope = scope,
        downloadJobFactory = mockk(relaxed = true),
        jobQueue = { queue },
        autoRetryPolicy = AutoRetryPolicy(),
        networkConnectivity = mockk(relaxed = true) { every { networkAvailable } returns MutableStateFlow(true) },
        autoDownloadSettings = mockk(relaxed = true),
        autoDownloadGate = gate,
    )

    @After fun tearDown() = scope.cancel()

    private fun attachment(state: AttachmentState, id: Long = 7L) = mockk<DatabaseAttachment>(relaxed = true) {
        every { attachmentId } returns AttachmentId(id, 1L)
        every { mmsId } returns 3L
        every { transferState } returns state.value
    }

    @Test fun `tapping media that waits for wifi downloads it`() {
        handler.retryFailedAttachments(listOf(attachment(AttachmentState.PENDING)))
        verify(timeout = 5_000, exactly = 1) { queue.add(any<AttachmentDownloadJob>()) }
        assertTrue("the job must pass the network check", gate.isManual(7L))
    }

    @Test fun `a tap also counts when a job for it is already waiting`() {
        val waiting = mockk<AttachmentDownloadJob> { every { attachmentID } returns 7L }
        every { storage.getAllPendingJobs(*anyVararg()) } returns mapOf("1" to waiting)
        handler.retryFailedAttachments(listOf(attachment(AttachmentState.PENDING)))
        verify(timeout = 5_000) { storage.getAllPendingJobs(*anyVararg()) }
        Thread.sleep(300)
        assertTrue(gate.isManual(7L))
        verify(exactly = 0) { queue.add(any()) }
    }

    @Test fun `scrolling past media that waits for wifi does not download it`() {
        handler.downloadPendingAttachment(attachment(AttachmentState.PENDING))
        Thread.sleep(1_200)
        verify(exactly = 0) { queue.add(any()) }
        assertFalse(gate.isManual(7L))
    }
}
