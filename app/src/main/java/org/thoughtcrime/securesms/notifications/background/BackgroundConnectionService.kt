package org.thoughtcrime.securesms.notifications.background

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import network.loki.messenger.R
import org.session.libsession.database.StorageProtocol
import org.session.libsession.database.userAuth
import org.session.libsession.messaging.sending_receiving.pollers.OpenGroupPollerManager
import org.session.libsession.messaging.sending_receiving.pollers.PollerManager
import org.session.libsignal.utilities.Log
import org.thoughtcrime.securesms.groups.GroupPollerManager
import org.thoughtcrime.securesms.notifications.NotificationChannelManager
import org.thoughtcrime.securesms.notifications.NotificationId
import org.thoughtcrime.securesms.util.AppVisibilityManager
import org.thoughtcrime.securesms.util.NetworkConnectivity
import javax.inject.Inject

/**
 * Sucsession: fetches messages every [BackgroundConnectionSettings.INTERVAL] while the app is not
 * visible, so notifications arrive without Session's push servers. While the app is visible the
 * regular pollers already run, so the service only idles then.
 */
@AndroidEntryPoint
class BackgroundConnectionService : Service() {

    @Inject lateinit var appVisibilityManager: AppVisibilityManager
    @Inject lateinit var networkConnectivity: NetworkConnectivity
    @Inject lateinit var storage: StorageProtocol
    @Inject lateinit var pollerManager: PollerManager
    @Inject lateinit var groupPollerManager: GroupPollerManager
    @Inject lateinit var openGroupPollerManager: OpenGroupPollerManager
    @Inject lateinit var notificationChannelManager: NotificationChannelManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            ServiceCompat.startForeground(
                this,
                NotificationId.BACKGROUND_CONNECTION,
                buildNotification(),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0
            )
        } catch (e: Exception) {
            // E.g. ForegroundServiceStartNotAllowedException when started from the background.
            Log.w(TAG, "Unable to go to the foreground", e)
            stopSelf()
            return START_NOT_STICKY
        }

        if (loop?.isActive != true) {
            loop = scope.launch { pollLoop() }
            // The other accounts on this phone: a round every ten minutes, each only in memory while it fetches
            scope.launch {
                while (isActive) {
                    if (networkConnectivity.networkAvailable.value) org.thoughtcrime.securesms.accounts.SlotRounds.runAll(this@BackgroundConnectionService)
                    delay(60_000)
                }
            }
        }
        return START_STICKY
    }

    private suspend fun pollLoop() {
        val wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sucsession:background_poll")
            .apply { setReferenceCounted(false) }

        while (scope.isActive) {
            if (!appVisibilityManager.isAppVisible.value &&
                networkConnectivity.networkAvailable.value &&
                storage.userAuth != null
            ) {
                wakeLock.acquire(BackgroundConnectionSettings.ROUND_TIMEOUT.inWholeMilliseconds + 5_000)
                try {
                    val failed = runPollRound(
                        tasks = mapOf(
                            "messages" to { pollerManager.pollOnce() },
                            "groups" to { groupPollerManager.pollAllGroupsOnce() },
                            "communities" to { openGroupPollerManager.pollAllOpenGroupsOnce() },
                        ),
                        timeout = BackgroundConnectionSettings.ROUND_TIMEOUT,
                        onError = { name, e -> Log.w(TAG, "Background poll of $name failed", e) },
                    )
                    Log.d(TAG, "Background poll round done, failed: $failed")
                } finally {
                    if (wakeLock.isHeld) wakeLock.release()
                }
            }
            delay(BackgroundConnectionSettings.INTERVAL)
        }
    }

    private fun buildNotification() = NotificationCompat.Builder(
        this,
        notificationChannelManager.getNotificationChannelId(
            NotificationChannelManager.ChannelDescription.BACKGROUND_CONNECTION
        )
    )
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(getString(R.string.sucsession_background_notification_title))
        .setContentText(getString(R.string.sucsession_background_notification_text))
        .setOngoing(true)
        .setSilent(true)
        .setShowWhen(false)
        .setPriority(NotificationCompat.PRIORITY_MIN)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setContentIntent(
            packageManager.getLaunchIntentForPackage(packageName)?.let {
                PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            }
        )
        .build()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "BackgroundConnection"

        /** Only builds without Google push declare the service (see src/website/AndroidManifest.xml). */
        fun isAvailable(context: Context): Boolean = runCatching {
            context.packageManager.getServiceInfo(android.content.ComponentName(context, BackgroundConnectionService::class.java), 0)
        }.isSuccess

        fun start(context: Context) {
            if (!isAvailable(context)) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, BackgroundConnectionService::class.java))
            } catch (e: Exception) {
                // Not allowed from the background on Android 12+; we retry when the app is visible.
                Log.w(TAG, "Unable to start background connection", e)
            }
        }

        fun stop(context: Context) {
            if (!isAvailable(context)) return
            context.stopService(Intent(context, BackgroundConnectionService::class.java))
        }
    }
}
