package org.thoughtcrime.securesms.messagerequests

import android.content.Context
import androidx.preference.PreferenceManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Sucsession: choices around message requests (auto-accept, auto-reply, media before acceptance). */
@Singleton
class RequestSettings @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = PreferenceManager.getDefaultSharedPreferences(context)

    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes

    private fun bool(key: String, default: Boolean) = prefs.getBoolean(key, default)
    private fun put(key: String, value: Boolean) { prefs.edit().putBoolean(key, value).apply(); _changes.value++ }

    var autoAcceptContacts: Boolean
        get() = bool(KEY_ACCEPT_CONTACTS, false)
        set(v) = put(KEY_ACCEPT_CONTACTS, v)

    var autoAcceptGroups: Boolean
        get() = bool(KEY_ACCEPT_GROUPS, false)
        set(v) = put(KEY_ACCEPT_GROUPS, v)

    /** Sent once after a contact request was auto-accepted; empty = off. */
    var autoReplyText: String
        get() = prefs.getString(KEY_AUTO_REPLY, "") ?: ""
        set(v) { prefs.edit().putString(KEY_AUTO_REPLY, v).apply(); _changes.value++ }

    /** Allow sending media in a 1-on-1 chat before the other person accepted (Session blocks this). */
    var sendMediaBeforeAccepted: Boolean
        get() = bool(KEY_SEND_MEDIA_EARLY, true)
        set(v) = put(KEY_SEND_MEDIA_EARLY, v)

    companion object {
        private const val KEY_ACCEPT_CONTACTS = "sucsession.auto_accept_contacts"
        private const val KEY_ACCEPT_GROUPS = "sucsession.auto_accept_groups"
        private const val KEY_AUTO_REPLY = "sucsession.auto_reply_text"
        private const val KEY_SEND_MEDIA_EARLY = "sucsession.send_media_before_accepted"
    }
}
