package org.thoughtcrime.securesms.accounts

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.IBinder
import android.os.Parcel
import android.os.SystemClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.session.libsignal.utilities.Log

/**
 * Main process only: lets every inactive account fetch its messages once, one after the other, so at most one of them is
 * in memory next to the active account. Binding (not starting) works from the background too.
 */
object SlotRounds {
    private const val TAG = "SlotRounds"
    private const val CONNECT_TIMEOUT = 20_000L
    private val oneAtATime = Mutex()
    private val connections = mutableMapOf<String, ServiceConnection>()
    private var lastRun = Long.MIN_VALUE

    /** [minGapMs]: skipped when the last run started more recently (service, worker and app start all ask). */
    suspend fun runAll(ctx: Context, minGapMs: Long = SlotService.POLL_INTERVAL.inWholeMilliseconds - 60_000) = oneAtATime.withLock {
        val now = SystemClock.elapsedRealtime()
        if (lastRun != Long.MIN_VALUE && now - lastRun < minGapMs) return@withLock
        lastRun = now
        val context = ctx.applicationContext
        AccountDirectory(AccountSlots.realDataDir(context)).list()
            .filter { it.slot != AccountSlots.MAIN && it.isSetUp }
            .forEach { run(context, it.slot) }
    }

    private suspend fun run(context: Context, slot: String) {
        val binder = CompletableDeferred<IBinder?>()
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) { binder.complete(service) }
            override fun onServiceDisconnected(name: ComponentName?) { binder.complete(null); release(context, slot) }
            override fun onBindingDied(name: ComponentName?) { binder.complete(null); release(context, slot) }
        }
        try {
            synchronized(connections) { connections[slot] = conn }
            if (!context.bindService(SlotService.intent(context, slot), conn, Context.BIND_AUTO_CREATE)) return
            val service = withTimeoutOrNull(CONNECT_TIMEOUT) { binder.await() } ?: return
            withContext(Dispatchers.IO) {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                try { service.transact(SlotService.TRANSACTION_ROUND, data, reply, 0) } finally { data.recycle(); reply.recycle() }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Round of slot $slot ended early", e)
        } finally {
            release(context, slot)
        }
    }

    /** Also before removing an account, or Android would start its process again. */
    fun release(ctx: Context, slot: String) {
        synchronized(connections) { connections.remove(slot) }?.let { runCatching { ctx.applicationContext.unbindService(it) } }
    }
}
