package org.thoughtcrime.securesms.preferences.compose

import org.session.libsession.utilities.TextSecurePreferences
import org.thoughtcrime.securesms.grouplair.MediaSavedNotices
import org.thoughtcrime.securesms.preferences.CommunicationPreferences

/** The blocks of the Privacy screen in list order, so a link to one setting scrolls to the right block. */
object PrivacyOrder {
    const val SECURITY = 0
    const val OTHERS = 1
    const val CONTACT = 2

    fun indexOf(key: String): Int = when (key) {
        TextSecurePreferences.SCREEN_LOCK, TextSecurePreferences.INCOGNITO_KEYBOARD_PREF -> SECURITY
        CommunicationPreferences.READ_RECEIPT_ENABLED.name, MediaSavedNotices.ENABLED.name,
        TextSecurePreferences.TYPING_INDICATORS, TextSecurePreferences.LINK_PREVIEWS -> OTHERS
        TextSecurePreferences.CALL_NOTIFICATIONS_ENABLED -> CONTACT
        else -> -1
    }
}
