package org.thoughtcrime.securesms.accounts

import java.io.File

object AccountStartup {
    /**
     * Called before anything opens storage. While an account switch is running (lock or journal present) we wait;
     * if the journal is still there after [timeoutMs] the switcher died, so we finish the switch ourselves.
     * Returns true if a switch was recovered.
     */
    fun awaitSwitch(dataDir: File, timeoutMs: Long = 10_000, pollMs: Long = 50): Boolean {
        val switcher = AccountSwitcher(dataDir)
        val deadline = System.currentTimeMillis() + timeoutMs
        while ((switcher.isLocked() || switcher.journalExists()) && System.currentTimeMillis() < deadline) {
            Thread.sleep(pollMs)
        }
        return runCatching { switcher.recover() }.getOrDefault(false)
    }
}
