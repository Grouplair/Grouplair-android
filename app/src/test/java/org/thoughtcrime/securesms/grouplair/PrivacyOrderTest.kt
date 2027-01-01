package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Test
import org.session.libsession.utilities.TextSecurePreferences
import org.thoughtcrime.securesms.preferences.compose.PrivacyOrder

class PrivacyOrderTest {
    @Test fun missedCallLinkGoesToTheContactBlock() =
        assertEquals(PrivacyOrder.CONTACT, PrivacyOrder.indexOf(TextSecurePreferences.CALL_NOTIFICATIONS_ENABLED))

    @Test fun everyKeyPointsAtItsBlock() {
        assertEquals(PrivacyOrder.SECURITY, PrivacyOrder.indexOf(TextSecurePreferences.SCREEN_LOCK))
        assertEquals(PrivacyOrder.OTHERS, PrivacyOrder.indexOf(TextSecurePreferences.TYPING_INDICATORS))
        assertEquals(-1, PrivacyOrder.indexOf("unknown"))
    }
}
