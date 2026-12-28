package org.thoughtcrime.securesms.grouplair

import org.session.libsession.utilities.truncateIdForDisplay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import network.loki.messenger.libsession_util.util.Contact
import org.session.libsession.utilities.recipients.RecipientData
import org.thoughtcrime.securesms.database.model.RecipientSettings

class ContactZeroTest {
    @Test fun nameIsShownAtOnceButNeverReplacesARealOne() {
        val new = ContactZeroActivity.withFallbackName(RecipientSettings())
        assertEquals("Zero", new.name)
        assertNull(new.profileUpdated) // so any profile that comes in wins
        assertEquals("Jay", ContactZeroActivity.withFallbackName(RecipientSettings(name = "Jay")).name)
    }

    @Test fun nameStaysWhenTheChatBecameAContactWithoutAName() {
        fun contact(name: String, nickname: String = "") = RecipientData.Contact(
            Contact(id = "05" + "a".repeat(64), name = name, nickname = nickname), proData = null)
        assertEquals("Zero", contact("").withFallbackName("Zero").displayName)
        assertEquals("Jay", contact("Jay").withFallbackName("Zero").displayName)
        assertEquals("Boss", contact("", nickname = "Boss").withFallbackName("Zero").displayName)
        assertEquals("", contact("").withFallbackName(null).displayName)
        // saved by versions up to 493 when the first message was sent
        assertEquals("Zero", contact(truncateIdForDisplay("05" + "a".repeat(64))).withFallbackName("Zero").displayName)
    }
}
