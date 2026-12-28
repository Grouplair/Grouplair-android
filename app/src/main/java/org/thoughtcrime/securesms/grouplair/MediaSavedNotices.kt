package org.thoughtcrime.securesms.grouplair

import org.session.libsession.messaging.messages.control.DataExtractionNotification
import org.session.libsession.messaging.sending_receiving.MessageSender
import org.session.libsession.network.SnodeClock
import org.session.libsession.utilities.Address
import org.session.libsession.utilities.isGroupOrCommunity
import org.thoughtcrime.securesms.preferences.PreferenceKey
import org.thoughtcrime.securesms.preferences.PreferenceStorage
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * "Media saved" notices in 1:1 chats, two-way like read receipts: on = we send them and show received ones,
 * off (default) = neither.
 */
@Singleton
class MediaSavedNotices @Inject constructor(
    private val prefs: PreferenceStorage,
    private val sender: Provider<MessageSender>,
    private val clock: SnodeClock,
) {
    val enabled: Boolean get() = prefs[ENABLED]

    /** Call after saving media; [incoming] = at least one saved item came from the other person. */
    fun onSaved(address: Address?, incoming: Boolean) {
        if (!enabled || !incoming || address == null || address.isGroupOrCommunity) return
        val kind = DataExtractionNotification.Kind.MediaSaved(clock.currentTimeMillis())
        sender.get().send(DataExtractionNotification(kind), address)
    }

    companion object {
        val ENABLED = PreferenceKey.boolean("grouplair.media_saved_notices", false)
    }
}
