package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.thoughtcrime.securesms.preferences.PreferenceKey
import org.thoughtcrime.securesms.preferences.PreferenceStorage
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Account IDs of people whose latest message carried the [GrouplairMarker], i.e. who use Grouplair.
 * They get Pro features (badge, animated display picture, long messages) in this app.
 */
@Singleton
class GrouplairUsers @Inject constructor(private val prefs: PreferenceStorage) {
    private val state = MutableStateFlow(load())

    val users: StateFlow<Set<String>> get() = state

    fun contains(accountIdHex: String): Boolean = accountIdHex in state.value

    /** Called for every incoming visible message; the latest message decides. */
    fun onVisibleMessage(senderHex: String, isSelf: Boolean, marked: Boolean) {
        if (isSelf) return
        val current = state.value
        val updated = if (marked) current + senderHex else current - senderHex
        if (updated == current) return
        synchronized(this) {
            state.value = if (marked) state.value + senderHex else state.value - senderHex
            prefs[KEY] = state.value.joinToString(",")
        }
    }

    private fun load(): Set<String> =
        prefs[KEY].orEmpty().split(',').filterTo(mutableSetOf()) { it.isNotBlank() }

    companion object {
        private val KEY = PreferenceKey.string("grouplair.users")
    }
}
