package org.thoughtcrime.securesms.media.storage

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** Clears media in the background (all, or one conversation) so the UI never waits on it. */
@HiltWorker
class MediaClearWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: MediaStorageRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val threadId = inputData.getLong(KEY_THREAD_ID, ALL)
        val freed = if (threadId == ALL) repository.clearAll() else repository.clearThread(threadId)
        return Result.success(workDataOf(KEY_FREED_BYTES to freed))
    }

    companion object {
        const val WORK_NAME = "sucsession-media-clear"
        const val KEY_FREED_BYTES = "freed_bytes"
        private const val KEY_THREAD_ID = "thread_id"
        private const val ALL = -1L

        /** Queues a clear; requests made while one runs are appended and run after it. */
        fun enqueue(context: Context, threadId: Long?) {
            val request = OneTimeWorkRequestBuilder<MediaClearWorker>()
                .setInputData(workDataOf(KEY_THREAD_ID to (threadId ?: ALL)))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
