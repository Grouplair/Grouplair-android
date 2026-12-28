package org.thoughtcrime.securesms.accounts

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import kotlinx.coroutines.delay

/** This app's own processes, by suffix (null = main process, "s1".."s4" = account processes). */
object AppProcesses {
    fun pidsOf(context: Context, suffix: String?): List<Int> {
        val name = if (suffix == null) context.packageName else "${context.packageName}:$suffix"
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return am.runningAppProcesses.orEmpty().filter { it.processName == name }.map { it.pid }
    }

    /** Kills the given processes (repeatedly, in case the system restarts one) until none is left. */
    suspend fun killAndWait(context: Context, suffixes: List<String?>, timeoutMs: Long = 5_000): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val pids = suffixes.flatMap { pidsOf(context, it) }.filter { it != Process.myPid() }
            if (pids.isEmpty()) return true
            pids.forEach { Process.killProcess(it) }
            delay(100)
        }
        return suffixes.flatMap { pidsOf(context, it) }.none { it != Process.myPid() }
    }
}
