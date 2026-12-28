package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.session.libsignal.utilities.AccountId

class GroupDmPolicyTest {
    private val g = AccountId("03" + "01".repeat(32))
    private val member = "05" + "a1".repeat(32)
    private val vip = "05" + "a2".repeat(32)
    private val outsider = "05" + "a3".repeat(32)
    private var now = 1_000_000L
    private var reply: GrouplairProtocol.Reply? = null
    private val settings = mutableListOf<String>()

    private fun ok(policy: String, vips: List<String> = listOf(vip), youVip: Boolean = false) =
        GrouplairProtocol.Reply(id = "i", ok = true, status = "ok", name = "", dmPolicy = policy, vips = vips, youVip = youVip)

    private val policy = GroupDmPolicy(
        ginfo = { reply },
        gsettings = { _, p -> settings += p; GrouplairProtocol.Reply(id = "i", ok = true, status = "ok", name = "") },
        isMember = { _, peer -> peer == member || peer == vip },
        clock = { now },
    )

    @Test fun unknownUntilFetched() {
        assertNull(policy.accept(g, member))
        assertFalse(policy.isFresh(g))
        assertEquals("off", policy.policy(g))
    }

    @Test fun offNeverAccepts() = runTest {
        reply = ok("off"); policy.refresh(g)
        assertEquals(false, policy.accept(g, member))
        assertEquals(false, policy.accept(g, vip))
    }

    @Test fun vipsOnlyAcceptsVipPeersOrEveryoneWhenWeAreVip() = runTest {
        reply = ok("vips"); policy.refresh(g)
        assertEquals(true, policy.accept(g, vip))
        assertEquals(false, policy.accept(g, member))
        reply = ok("vips", youVip = true); policy.refresh(g)
        assertEquals(true, policy.accept(g, member))
    }

    @Test fun membersAcceptsCurrentMembersOnly() = runTest {
        reply = ok("members"); policy.refresh(g)
        assertEquals(true, policy.accept(g, member))
        assertEquals(false, policy.accept(g, outsider))
        assertTrue(policy.canMessage(g, member))
        assertFalse(policy.canMessage(g, outsider))
    }

    @Test fun staleAfterTenMinutes() = runTest {
        reply = ok("members"); policy.refresh(g)
        now += 10 * 60_000L + 1
        assertFalse(policy.isFresh(g))
        assertNull(policy.accept(g, member))
    }

    @Test fun noAnswerKeepsItUnknown() = runTest {
        reply = null
        assertFalse(policy.refresh(g))
        assertNull(policy.accept(g, member))
    }

    @Test fun adminSetSendsSettingsThenRefreshes() = runTest {
        reply = ok("members")
        assertTrue(policy.set(g, "members"))
        assertEquals(listOf("members"), settings)
        assertEquals("members", policy.policy(g))
    }

    @Test fun refusalReasonExplainsWhyNot() = runTest {
        assertEquals(GroupDmPolicy.Refusal.UNKNOWN, policy.refusal(g, member))
        reply = ok("off"); policy.refresh(g)
        assertEquals(GroupDmPolicy.Refusal.OFF, policy.refusal(g, member))
        reply = ok("vips"); policy.refresh(g)
        assertEquals(GroupDmPolicy.Refusal.VIPS_ONLY, policy.refusal(g, member))
        assertNull(policy.refusal(g, vip))
        reply = ok("members"); policy.refresh(g)
        assertNull(policy.refusal(g, member))
        assertEquals(GroupDmPolicy.Refusal.NOT_MEMBER, policy.refusal(g, outsider))
    }

    // 2026-12-15: own ID groups (bot admin, real IDs). A classic group with the bot that isn't linked has no policy.
    @Test fun ownIdUnlinkedGroupHasNoPolicy() = runTest {
        reply = GrouplairProtocol.Reply(id = "i", ok = false, status = "bad_request", name = "")
        assertNull(policy.ownIdRefusal(g, member))
    }

    @Test fun ownIdLinkedGroupUsesThePolicy() = runTest {
        reply = ok("off")
        assertEquals(GroupDmPolicy.Refusal.OFF, policy.ownIdRefusal(g, member))
        reply = ok("members"); now += 11 * 60_000
        assertNull(policy.ownIdRefusal(g, member))
    }

    @Test fun ownIdNoAnswerIsUnknown() = runTest {
        reply = null
        assertEquals(GroupDmPolicy.Refusal.UNKNOWN, policy.ownIdRefusal(g, member))
    }
}
