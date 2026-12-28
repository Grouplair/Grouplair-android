package org.thoughtcrime.securesms.messagerequests

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.thoughtcrime.securesms.messagerequests.AutoAcceptRules.Kind

class AutoAcceptRulesTest {

    private fun decide(
        kind: Kind = Kind.CONTACT,
        approved: Boolean = false,
        blocked: Boolean = false,
        contactsOn: Boolean = true,
        groupsOn: Boolean = true,
    ) = AutoAcceptRules.shouldAccept(kind, approved, blocked, contactsOn, groupsOn)

    @Test fun contactRequestAcceptedWhenOn() = assertTrue(decide())
    @Test fun contactRequestKeptWhenOff() = assertFalse(decide(contactsOn = false))
    @Test fun groupInviteFollowsGroupSwitch() {
        assertTrue(decide(kind = Kind.GROUP, groupsOn = true))
        assertFalse(decide(kind = Kind.GROUP, groupsOn = false))
    }
    @Test fun contactSwitchDoesNotAcceptGroups() = assertFalse(decide(kind = Kind.GROUP, contactsOn = true, groupsOn = false))
    @Test fun blockedNeverAccepted() = assertFalse(decide(blocked = true))
    @Test fun alreadyApprovedIgnored() = assertFalse(decide(approved = true))
    @Test fun otherKindsNeverAccepted() = assertFalse(decide(kind = Kind.OTHER))

    @Test fun grouplairBotAlwaysAcceptedWithoutAutoReply() {
        assertTrue(decide(kind = Kind.BOT, contactsOn = false, groupsOn = false))
        assertFalse(decide(kind = Kind.BOT, blocked = true))
        assertNull(AutoAcceptRules.autoReplyText(Kind.BOT, "Hi!"))
    }

    @Test fun autoReplyOnlyForContacts() {
        assertEquals("Hi!", AutoAcceptRules.autoReplyText(Kind.CONTACT, "  Hi!  "))
        assertNull(AutoAcceptRules.autoReplyText(Kind.GROUP, "Hi!"))
    }
    @Test fun blankAutoReplyMeansOff() {
        assertNull(AutoAcceptRules.autoReplyText(Kind.CONTACT, "   "))
        assertNull(AutoAcceptRules.autoReplyText(Kind.CONTACT, null))
    }
}
