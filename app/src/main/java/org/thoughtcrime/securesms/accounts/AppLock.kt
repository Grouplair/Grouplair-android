package org.thoughtcrime.securesms.accounts

import android.content.Context
import org.session.libsession.utilities.TextSecurePreferences
import java.io.File

/**
 * Grouplair: Lock App counts for the whole app, not per account. The choice is kept next to the account folders, so it stays where
 * it is when accounts are switched. As long as that file is not there (older versions), it is on when any account had it on.
 */
class AppLock(private val dataDir: File, private val ownChoice: () -> Boolean) {
    private val file = File(AccountSlots.accountsDir(dataDir), FILE)

    fun isOn(): Boolean = saved() ?: (ownChoice() || AccountSlots.SLOTS.any(::hadLock)).also { runCatching { set(it) } }

    fun set(on: Boolean) {
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(if (on) "1" else "0")
        check(tmp.renameTo(file)) { "Could not save the lock setting" }
    }

    /** The last account is removed from this phone: the next one starts without a choice. */
    fun forgetIfOnlyAccount() {
        if (AccountSlots.SLOTS.none { AccountSlots.slotDir(dataDir, it).exists() }) file.delete()
    }

    private fun saved(): Boolean? = when (runCatching { file.readText().trim() }.getOrNull()) {
        "1" -> true
        "0" -> false
        else -> null
    }

    private fun hadLock(slot: String): Boolean = File(AccountSlots.slotDir(dataDir, slot), "shared_prefs")
        .listFiles { f -> f.name.endsWith("_preferences.xml") }.orEmpty()
        .any { f -> runCatching { SAVED_ON.containsMatchIn(f.readText()) }.getOrDefault(false) }

    companion object {
        private const val FILE = "app_lock"
        private val SAVED_ON = Regex("name=\"${TextSecurePreferences.SCREEN_LOCK}\"\\s+value=\"true\"")

        fun of(context: Context): AppLock = AppLock(AccountSlots.realDataDir(context)) {
            TextSecurePreferences.getBooleanPreference(context, TextSecurePreferences.SCREEN_LOCK, false)
        }
    }
}
