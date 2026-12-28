package org.thoughtcrime.securesms.grouplair

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import network.loki.messenger.libsession_util.MutableContacts
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.session.libsession.utilities.Address
import org.session.libsession.utilities.recipients.Recipient
import org.session.libsession.utilities.upsertContact
import org.session.libsignal.utilities.AccountId
import org.thoughtcrime.securesms.util.SessionMetaProtocol

/** Private chats with group identities: never in the Contacts config, no typing indicators. */
class GroupDmThreadTest {
    private val g = AccountId("03" + "01".repeat(32))
    private val peer = "05" + "a1".repeat(32)
    private val friend = "05" + "a2".repeat(32)
    private var stored: String? = null
    private val dms = GroupDms(load = { stored }, save = { stored = it }).also { it.add(peer, g); GroupDms.current = it }

    @After fun tearDown() { GroupDms.current = null }

    @Test fun peerIsRecognisedStatically() {
        assertTrue(GroupDms.isPeer(Address.fromSerialized(peer)))
        assertFalse(GroupDms.isPeer(Address.fromSerialized(friend)))
    }

    @Test fun upsertContactNeverWritesAGroupDmPeer() {
        val contacts = mockk<MutableContacts>(relaxed = true)
        contacts.upsertContact(Address.fromSerialized(peer) as Address.Standard) { approved = true }
        verify(exactly = 0) { contacts.set(any()) }
        contacts.upsertContact(Address.fromSerialized(friend) as Address.Standard) { approved = true }
        verify(exactly = 1) { contacts.set(any()) }
    }

    @Test fun noTypingIndicatorToAGroupDmPeer() {
        fun recipient(hex: String) = mockk<Recipient> {
            every { address } returns Address.fromSerialized(hex)
            every { isGroupOrCommunityRecipient } returns false
            every { approved } returns true
            every { blocked } returns false
        }
        assertFalse(SessionMetaProtocol.shouldSendTypingIndicator(recipient(peer)))
        assertTrue(SessionMetaProtocol.shouldSendTypingIndicator(recipient(friend)))
    }
}
