package org.thoughtcrime.securesms.accounts

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Parcel
import android.os.SystemClock
import android.os.IBinder
import android.os.PowerManager
import android.os.Process
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.session.libsession.database.StorageProtocol
import org.session.libsession.database.userAuth
import org.session.libsession.messaging.sending_receiving.pollers.OpenGroupPollerManager
import org.session.libsession.messaging.sending_receiving.pollers.PollerManager
import org.session.libsignal.utilities.Log
import org.thoughtcrime.securesms.groups.GroupPollerManager
import org.thoughtcrime.securesms.notifications.NotificationPreferences
import org.thoughtcrime.securesms.notifications.PushReceiver
import org.thoughtcrime.securesms.notifications.background.BackgroundConnectionSettings
import org.thoughtcrime.securesms.notifications.background.runPollRound
import org.thoughtcrime.securesms.preferences.PreferenceStorage
import javax.inject.Inject
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.thoughtcrime.securesms.grouplair.InviteProgress

/**
 * Runs an inactive account headless in its own process (`:s1`..`:s4`, see the manifest). Its storage is the
 * slot folder (the Application's base context is a [SlotContext]); messages go through the normal pipeline,
 * so they are stored and notified exactly as for the active account.
 *
 * The process only exists while it has something to do (2026-12-25): one fetch round, or a push. It used to stay loaded
 * for ever, a complete second app in memory per account, also with everything in the background switched off.
 */
@AndroidEntryPoint
open class SlotService : Service() {

    @Inject lateinit var storage: StorageProtocol
    @Inject lateinit var pollerManager: PollerManager
    @Inject lateinit var groupPollerManager: GroupPollerManager
    @Inject lateinit var openGroupPollerManager: OpenGroupPollerManager
    @Inject lateinit var pushReceiver: PushReceiver
    @Inject lateinit var prefs: PreferenceStorage
    @Inject lateinit var inviteProgress: InviteProgress

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val roundLock = Mutex()
    private val tracker = IdleTracker(SystemClock::elapsedRealtime)
    private var lastStartId = 0
    private var stopper: Job? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(SlotContext.wrap(base))
    }

    /** The main process binds for one round ([SlotRounds]) and unbinds when the call returns. */
    override fun onBind(intent: Intent?): IBinder = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code != TRANSACTION_ROUND) return super.onTransact(code, data, reply, flags)
            if (getCallingUid() != Process.myUid()) return false
            work(ROUND_LINGER) { pollRound() }
            val deadline = SystemClock.elapsedRealtime() + ROUND_MAX
            while (tracker.idleInMs() != 0L && SystemClock.elapsedRealtime() < deadline) Thread.sleep(250)
            return true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        when (intent?.action) {
            ACTION_PUSH -> {
                @Suppress("UNCHECKED_CAST", "DEPRECATION")
                val data = intent.getSerializableExtra(EXTRA_DATA) as? HashMap<String, String>
                // Every account gets every push it might own; the others are gone again in a moment
                val ours = data != null && runCatching { pushReceiver.canDecrypt(data) }.getOrDefault(false)
                work(if (ours) PUSH_LINGER else NOT_OURS_LINGER) {
                    if (ours) runCatching { pushReceiver.onPushDataReceived(data!!, fromOtherProcess = true) }
                        .onFailure { Log.w(TAG, "Forwarded push failed", it) }
                }
            }
            ACTION_REMOVE -> scope.launch { remove() }
            else -> work(START_LINGER) {
                pollRound()
                // Switched away while a big group was being filled: finish that first
                withTimeoutOrNull(INVITES_MAX) {
                    inviteProgress.states.first { all -> all.values.none { it is InviteProgress.Sending } }
                }
            }
        }
        if (intent?.action != ACTION_REMOVE) stopWhenIdle()
        return START_NOT_STICKY
    }

    private fun work(lingerMs: Long, block: suspend () -> Unit) {
        tracker.begin()
        scope.launch { try { block() } finally { tracker.end(lingerMs) } }
    }

    private fun stopWhenIdle() {
        if (stopper?.isActive == true) return
        stopper = scope.launch(Dispatchers.Main) {
            while (true) {
                val idleIn = tracker.idleInMs()
                // false: another start came in meanwhile, carry on for that one
                if (idleIn == 0L && stopSelfResult(lastStartId)) break
                delay(if (idleIn == IdleTracker.BUSY) 1_000 else idleIn.coerceAtLeast(250))
            }
        }
    }

    private suspend fun pollRound() = roundLock.withLock {
        if (storage.userAuth == null) return@withLock // Empty slot: onboarding never finished.
        val wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "grouplair:slot_poll")
            .apply { setReferenceCounted(false) }
        wakeLock.acquire(BackgroundConnectionSettings.ROUND_TIMEOUT.inWholeMilliseconds + 5_000)
        try {
            val failed = runPollRound(
                tasks = mapOf(
                    "messages" to { pollerManager.pollOnce() },
                    "groups" to { groupPollerManager.pollAllGroupsOnce() },
                    "communities" to { openGroupPollerManager.pollAllOpenGroupsOnce() },
                ),
                timeout = BackgroundConnectionSettings.ROUND_TIMEOUT,
                onError = { name, e -> Log.w(TAG, "Slot poll of $name failed", e) },
            )
            Log.d(TAG, "Slot ${CurrentProcess.slot} poll round done, failed: $failed")
        } finally {
            if (wakeLock.isHeld) wakeLock.release()
        }
    }

    /** Best effort: turn push off so this account's subscriptions are dropped, then end the process. */
    private suspend fun remove() {
        runCatching { prefs[NotificationPreferences.PUSH_ENABLED] = false }
        delay(REMOVE_GRACE)
        stopSelf()
        Process.killProcess(Process.myPid())
    }

    /** Nothing uses this account any more: give its memory back now instead of leaving an empty process around. */
    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
        Process.killProcess(Process.myPid())
    }

    companion object {
        private const val TAG = "SlotService"
        const val ACTION_POLL = "grouplair.slot.POLL"
        const val ACTION_PUSH = "grouplair.slot.PUSH"
        const val ACTION_REMOVE = "grouplair.slot.REMOVE"
        const val EXTRA_DATA = "data"

        const val TRANSACTION_ROUND = IBinder.FIRST_CALL_TRANSACTION
        val POLL_INTERVAL = 10.minutes

        // How long the process stays after its work: long enough for notifications, a push registration, a ringing call
        private const val ROUND_LINGER = 12_000L
        private const val START_LINGER = 30_000L
        private const val PUSH_LINGER = 90_000L
        private const val NOT_OURS_LINGER = 2_000L
        private const val ROUND_MAX = 100_000L
        private const val INVITES_MAX = 30 * 60_000L
        private val REMOVE_GRACE = 8.seconds

        fun serviceClass(slot: String): Class<out SlotService> = when (slot) {
            "s1" -> SlotService1::class.java
            "s2" -> SlotService2::class.java
            "s3" -> SlotService3::class.java
            "s4" -> SlotService4::class.java
            else -> throw IllegalArgumentException("Unknown slot '$slot'")
        }

        fun intent(context: Context, slot: String, action: String = ACTION_POLL): Intent =
            Intent(context, serviceClass(slot)).setAction(action)

        /** Plain start (one round, or a push): allowed from the foreground and during a high-priority FCM message. */
        fun start(context: Context, slot: String, action: String = ACTION_POLL, data: HashMap<String, String>? = null) {
            try {
                context.startService(intent(context, slot, action).apply { data?.let { putExtra(EXTRA_DATA, it) } })
            } catch (e: Exception) {
                Log.w(TAG, "Unable to start slot $slot", e)
            }
        }
    }
}

class SlotService1 : SlotService()
class SlotService2 : SlotService()
class SlotService3 : SlotService()
class SlotService4 : SlotService()
