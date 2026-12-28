package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.session.libsignal.utilities.AccountId

class GroupIdentityInboxTest {
    private val g1 = AccountId("03" + "01".repeat(32))
    private val g2 = AccountId("03" + "02".repeat(32))
    private val peer = "05" + "a1".repeat(32)
    private val stranger = "05" + "a2".repeat(32)
    private var stored: String? = null
    private val dms = GroupDms(load = { stored }, save = { stored = it })
    private val accepted = mutableListOf<Pair<AccountId, String>>()
    private var acceptAll: Boolean? = false
    private var active = setOf(g1, g2)
    private val refreshed = mutableListOf<AccountId>()
    private val inbox = GroupIdentityInbox(
        groupDms = dms,
        accept = { g, p -> accepted += g to p; acceptAll },
        refreshLater = { refreshed += it },
        activeProtectedGroups = { active },
    )

    @Test fun knownPeerOfThisGroupIsAdmittedWithoutAskingThePolicy() {
        dms.add(peer, g1)
        assertEquals(GroupIdentityInbox.Decision.ACCEPT, inbox.admit(g1, peer, text = "hi"))
        assertTrue(accepted.isEmpty())
    }

    @Test fun peerKnownFromAnotherGroupIsRefused() {
        dms.add(peer, g2)
        assertEquals(GroupIdentityInbox.Decision.REJECT, inbox.admit(g1, peer, text = "hi"))
    }

    @Test fun newPeerAllowedByThePolicyIsRemembered() {
        acceptAll = true
        assertEquals(GroupIdentityInbox.Decision.ACCEPT, inbox.admit(g1, peer, text = "hi"))
        assertEquals(g1, dms.groupFor(peer))
    }

    @Test fun newPeerRefusedByThePolicyLeavesNoTrace() {
        assertEquals(GroupIdentityInbox.Decision.REJECT, inbox.admit(g1, stranger, text = "hi"))
        assertNull(dms.groupFor(stranger))
    }

    @Test fun unknownPolicyMeansLaterAndAsksForARefresh() {
        acceptAll = null
        assertEquals(GroupIdentityInbox.Decision.LATER, inbox.admit(g1, stranger, text = "hi"))
        assertEquals(listOf(g1), refreshed)
        assertNull(dms.groupFor(stranger))
    }

    @Test fun botOnlyGetsThroughWithMachineReplies() {
        assertEquals(GroupIdentityInbox.Decision.ACCEPT, inbox.admit(g1, GrouplairProtocol.BOT_ID, text = GrouplairProtocol.MARKER + "{}"))
        assertEquals(GroupIdentityInbox.Decision.REJECT, inbox.admit(g1, GrouplairProtocol.BOT_ID, text = "This group only accepts members who join via the app"))
        assertNull(dms.groupFor(GrouplairProtocol.BOT_ID))
    }

    @Test fun groupsWeLeftAreNotPolledAndTheirChatsAreMarkedLeft() {
        dms.add(peer, g2)
        active = setOf(g1)
        assertEquals(setOf(g1), inbox.groupsToPoll())
        assertTrue(dms.isLeft(g2))
        assertFalse(dms.isLeft(g1))
    }
}
