package org.thoughtcrime.securesms.media.storage

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.preference.PreferenceManager
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import org.session.libsignal.utilities.Log
import java.util.concurrent.TimeUnit

/** Daily: removes the local copy of media older than the "Keep media" setting. */
@HiltWorker
class MediaCleanupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: MediaStorageRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val period = keepMediaPeriod(applicationContext)
        val cutoff = period.cutoffFor(System.currentTimeMillis()) ?: return Result.success()
        val freed = repository.clearOlderThan(cutoff)
        Log.i(TAG, "Keep media ${period.name}: freed $freed bytes")
        return Result.success()
    }

    companion object {
        private const val TAG = "MediaCleanupWorker"
        private const val WORK_NAME = "sucsession-media-cleanup"

        fun keepMediaPeriod(context: Context): KeepMediaPeriod = KeepMediaPeriod.fromKey(
            PreferenceManager.getDefaultSharedPreferences(context).getString(KeepMediaPeriod.PREF_KEY, null)
        )

        /** Saves the setting and (re)schedules or cancels the daily cleanup. */
        fun setKeepMediaPeriod(context: Context, period: KeepMediaPeriod) {
            PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putString(KeepMediaPeriod.PREF_KEY, period.name).apply()
            val wm = WorkManager.getInstance(context)
            if (period == KeepMediaPeriod.FOREVER) {
                wm.cancelUniqueWork(WORK_NAME)
            } else {
                wm.enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    PeriodicWorkRequestBuilder<MediaCleanupWorker>(1, TimeUnit.DAYS).build()
                )
            }
        }
    }
}
