package org.thoughtcrime.securesms.home

import android.content.Context
import androidx.preference.PreferenceManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.session.libsession.utilities.Address
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Grouplair: chats marked as favourite. Local to this device and account (default shared
 * prefs are per account); not synced, Session configs have no field for it.
 */
@Singleton
class FavouriteChats @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = PreferenceManager.getDefaultSharedPreferences(context)

    private val _keys = MutableStateFlow(prefs.getStringSet(PREF_KEY, emptySet())?.toSet() ?: emptySet())
    val keys: StateFlow<Set<String>> = _keys

    fun isFavourite(address: Address): Boolean = key(address) in _keys.value

    @Synchronized
    fun setFavourite(address: Address, on: Boolean) {
        val next = if (on) _keys.value + key(address) else _keys.value - key(address)
        if (next == _keys.value) return
        prefs.edit().putStringSet(PREF_KEY, next).apply()
        _keys.value = next
    }

    companion object {
        private const val PREF_KEY = "grouplair.favourite_chats"
        fun key(address: Address): String = address.toString().lowercase()
    }
}
