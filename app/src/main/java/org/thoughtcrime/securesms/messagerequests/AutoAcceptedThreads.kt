package org.thoughtcrime.securesms.messagerequests

import android.content.Context
import androidx.preference.PreferenceManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.session.libsession.utilities.Address
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Grouplair: chats that were accepted automatically and have not been opened yet.
 * The chat list shows an icon and the other person's last message for these.
 */
@Singleton
class AutoAcceptedThreads @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = PreferenceManager.getDefaultSharedPreferences(context)

    private val _addresses = MutableStateFlow(load())
    val addresses: StateFlow<Set<String>> = _addresses

    private fun load(): Set<String> = prefs.getStringSet(KEY, emptySet())?.toSet() ?: emptySet()

    @Synchronized
    fun add(address: Address) = update { it + key(address) }

    @Synchronized
    fun remove(address: Address) {
        if (key(address) in _addresses.value) update { it - key(address) }
    }

    fun contains(address: Address): Boolean = key(address) in _addresses.value

    private fun update(change: (Set<String>) -> Set<String>) {
        val next = change(_addresses.value)
        prefs.edit().putStringSet(KEY, next).apply()
        _addresses.value = next
    }

    companion object {
        private const val KEY = "grouplair.auto_accepted_unopened"
        fun key(address: Address): String = address.toString().lowercase()
    }
}
