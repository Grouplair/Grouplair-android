package org.thoughtcrime.securesms.media.storage

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.session.libsession.messaging.sending_receiving.attachments.AttachmentId

class MediaStorageRepositoryTest {

    /** In-memory store: id -> (threadId, messageDate, bytes, clearable). */
    private class FakeStore : AttachmentStore {
        data class Row(val threadId: Long, val date: Long, val bytes: Long, val clearable: Boolean, var cleared: Boolean = false)
        val rows = linkedMapOf<AttachmentId, Row>()
        var finishCalls = 0

        override fun usagePerThread(): List<ThreadMediaUsage> =
            rows.values.filter { !it.cleared }.groupBy { it.threadId }
                .map { (t, r) -> ThreadMediaUsage(t, r.sumOf { it.bytes }, r.size) }

        override fun clearCandidates(threadId: Long?, olderThanMillis: Long?): List<AttachmentId> =
            rows.filter { (_, r) ->
                !r.cleared && (threadId == null || r.threadId == threadId) &&
                    (olderThanMillis == null || r.date < olderThanMillis)
            }.keys.toList()

        override fun clearAttachmentData(id: AttachmentId): Long {
            val r = rows.getValue(id)
            if (!r.clearable) return 0
            r.cleared = true
            return r.bytes
        }

        override fun finishClearing() { finishCalls++ }
    }

    private fun id(n: Long) = AttachmentId(n, n)

    private val store = FakeStore().apply {
        rows[id(1)] = FakeStore.Row(threadId = 10, date = 1_000, bytes = 100, clearable = true)
        rows[id(2)] = FakeStore.Row(threadId = 10, date = 5_000, bytes = 200, clearable = true)
        rows[id(3)] = FakeStore.Row(threadId = 20, date = 1_000, bytes = 400, clearable = false) // e.g. uploading
        rows[id(4)] = FakeStore.Row(threadId = 20, date = 2_000, bytes = 800, clearable = true)
    }
    private val repo = MediaStorageRepository(store)

    @Test
    fun clearAllSumsFreedBytesAndSkipsNonClearable() = runTest {
        assertEquals(1_100L, repo.clearAll())
        assertEquals(listOf(ThreadMediaUsage(20, 400, 1)), repo.usage())
    }

    @Test
    fun clearThreadOnlyTouchesThatThread() = runTest {
        assertEquals(300L, repo.clearThread(10))
        assertEquals(listOf(ThreadMediaUsage(20, 1_200, 2)), repo.usage())
    }

    @Test
    fun clearOlderThanUsesMessageDate() = runTest {
        assertEquals(900L, repo.clearOlderThan(3_000))
        assertEquals(setOf(id(2), id(3)), store.rows.filterValues { !it.cleared }.keys)
    }

    @Test
    fun cacheCleanupRunsOnceAfterABatch() = runTest {
        repo.clearAll()
        assertEquals(1, store.finishCalls)
    }

    @Test
    fun noCacheCleanupWhenNothingWasCleared() = runTest {
        repo.clearAll()
        repo.clearAll() // nothing left to clear
        assertEquals(1, store.finishCalls)
    }

    @Test
    fun usageSortedLargestFirst() = runTest {
        assertEquals(listOf(20L, 10L), repo.usage().map { it.threadId })
    }
}
