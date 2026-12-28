package org.thoughtcrime.securesms.notifications.background

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.thoughtcrime.securesms.accounts.AccountSlots
import java.io.File

/**
 * "Check for messages in the background", one choice for every account on this phone (2026-12-25). It was a setting per
 * account that only stopped the active one: the other accounts went on, and switching account switched it back on.
 * Kept in a small file outside the account folders, so every process sees it.
 */
class BackgroundSwitch(private val file: File) {
    private val _state = MutableStateFlow(read())

    /** For this process (the settings screen and the service live in the same one). */
    val state: StateFlow<Boolean> get() = _state

    /** Read from the file: other processes may have been told since. */
    val isOn: Boolean get() = read()

    fun set(on: Boolean) {
        file.parentFile?.mkdirs()
        file.writeText(if (on) "on" else "off")
        _state.value = on
    }

    /** The old setting of the account that is active now. Only an "off" counts, and only while nothing was chosen here. */
    fun adoptOldSetting(oldValue: Boolean) {
        if (!oldValue && !file.exists()) set(false)
    }

    private fun read(): Boolean = runCatching { file.readText().trim() }.getOrNull() != "off"

    companion object {
        @Volatile private var instance: BackgroundSwitch? = null

        fun get(context: Context): BackgroundSwitch = instance ?: synchronized(this) {
            instance ?: BackgroundSwitch(File(AccountSlots.accountsDir(AccountSlots.realDataDir(context)), "background")).also { instance = it }
        }
    }
}
