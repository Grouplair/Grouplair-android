package org.thoughtcrime.securesms.media.storage

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Storage usage and clearing of downloaded media. Messages, keys and settings are never touched. */
@Singleton
class MediaStorageRepository @Inject constructor(private val store: AttachmentStore) {

    suspend fun usage(): List<ThreadMediaUsage> = withContext(Dispatchers.IO) {
        store.usagePerThread().sortedByDescending { it.bytes }
    }

    suspend fun clearAll(): Long = clear(threadId = null, olderThanMillis = null)

    suspend fun clearThread(threadId: Long): Long = clear(threadId = threadId, olderThanMillis = null)

    suspend fun clearOlderThan(cutoffMillis: Long): Long = clear(threadId = null, olderThanMillis = cutoffMillis)

    private suspend fun clear(threadId: Long?, olderThanMillis: Long?): Long = withContext(Dispatchers.IO) {
        val freed = store.clearCandidates(threadId, olderThanMillis).sumOf { store.clearAttachmentData(it) }
        if (freed > 0) store.finishClearing()
        freed
    }
}
