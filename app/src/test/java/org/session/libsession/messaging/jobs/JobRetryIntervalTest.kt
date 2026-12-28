package org.session.libsession.messaging.jobs

import org.junit.Assert.assertEquals
import org.junit.Test

class JobRetryIntervalTest {

    @Test
    fun fixedIntervalIsUsedForEveryAttempt() {
        (1..7).forEach { count ->
            assertEquals(10_000L, JobQueue.retryIntervalFor(failureCount = count, fixedIntervalMs = 10_000L))
        }
    }

    @Test
    fun withoutFixedIntervalKeepsExponentialBackoff() {
        assertEquals(500L, JobQueue.retryIntervalFor(failureCount = 1, fixedIntervalMs = null))
        assertEquals(1_000L, JobQueue.retryIntervalFor(failureCount = 2, fixedIntervalMs = null))
        assertEquals(16_000L, JobQueue.retryIntervalFor(failureCount = 6, fixedIntervalMs = null))
    }

    @Test
    fun attachmentDownloadRetriesEvery10sUpTo8Attempts() {
        assertEquals(10_000L, AttachmentDownloadJob.RETRY_INTERVAL_MS)
        assertEquals(8, AttachmentDownloadJob.MAX_ATTEMPTS)
    }
}
