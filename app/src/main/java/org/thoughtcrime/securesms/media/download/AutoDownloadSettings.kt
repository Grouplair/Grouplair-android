package org.thoughtcrime.securesms.media.download

import android.content.Context
import androidx.preference.PreferenceManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.session.libsession.utilities.Address
import org.session.libsession.utilities.recipients.Recipient
import javax.inject.Inject
import javax.inject.Singleton

/** Sucsession: user choices for automatic (background) media download. */
@Singleton
class AutoDownloadSettings @Inject constructor(@ApplicationContext context: Context) {

    private val prefs = PreferenceManager.getDefaultSharedPreferences(context)

    private val _changes = MutableStateFlow(0)
    /** Bumps on every change, so screens can recompute. */
    val changes: StateFlow<Int> = _changes

    var globalEnabled: Boolean
        get() = prefs.getBoolean(KEY_GLOBAL, true)
        set(value) { prefs.edit().putBoolean(KEY_GLOBAL, value).apply(); _changes.value++ }

    var groupsEnabled: Boolean
        get() = prefs.getBoolean(KEY_GROUPS, true)
        set(value) { prefs.edit().putBoolean(KEY_GROUPS, value).apply(); _changes.value++ }

    /** On which networks automatic downloads run; by default groups wait for Wi-Fi. */
    var networkMode: NetworkMode
        get() = prefs.getString(KEY_NETWORK, null)?.let { name -> NetworkMode.entries.firstOrNull { it.name == name } }
            ?: NetworkMode.GROUPS_ON_WIFI
        set(value) { prefs.edit().putString(KEY_NETWORK, value.name).apply(); _changes.value++ }

    /** Whether the user picked a network choice (or closed the question about it). */
    val networkChosen: Boolean get() = prefs.contains(KEY_NETWORK)

    /** Also download automatically from message requests (people you have not accepted). */
    var requestsEnabled: Boolean
        get() = prefs.getBoolean(KEY_REQUESTS, false)
        set(value) { prefs.edit().putBoolean(KEY_REQUESTS, value).apply(); _changes.value++ }

    fun chatOverride(address: Address): Boolean? {
        val key = address.toString()
        return when {
            key in prefs.getStringSet(KEY_CHAT_OFF, emptySet())!! -> false
            key in prefs.getStringSet(KEY_CHAT_ON, emptySet())!! -> true
            else -> null
        }
    }

    fun setChatOverride(address: Address, enabled: Boolean) {
        val key = address.toString()
        val on = prefs.getStringSet(KEY_CHAT_ON, emptySet())!!.toMutableSet()
        val off = prefs.getStringSet(KEY_CHAT_OFF, emptySet())!!.toMutableSet()
        if (enabled) { on += key; off -= key } else { off += key; on -= key }
        prefs.edit().putStringSet(KEY_CHAT_ON, on).putStringSet(KEY_CHAT_OFF, off).apply()
        _changes.value++
    }

    fun shouldAutoDownload(threadRecipient: Recipient): Boolean = AutoDownloadRules.shouldAutoDownload(
        chatOverride = chatOverride(threadRecipient.address),
        legacyOptIn = threadRecipient.autoDownloadAttachments == true,
        globalOn = globalEnabled,
        groupsOn = groupsEnabled,
        isGroupOrCommunity = threadRecipient.isGroupOrCommunityRecipient,
        approved = threadRecipient.approved,
        requestsOn = requestsEnabled,
    )

    companion object {
        private const val KEY_GLOBAL = "sucsession.auto_download"
        private const val KEY_NETWORK = "grouplair.auto_download_network"
        private const val KEY_GROUPS = "sucsession.auto_download_groups"
        private const val KEY_REQUESTS = "sucsession.auto_download_requests"
        private const val KEY_CHAT_ON = "sucsession.auto_download_chat_on"
        private const val KEY_CHAT_OFF = "sucsession.auto_download_chat_off"
    }
}
