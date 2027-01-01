package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VipLooksTest {
    private val me = "05" + "c".repeat(64)
    private val alice = "05" + "a".repeat(64)
    private val bob = "05" + "b".repeat(64)
    private val group = "03" + "d".repeat(64)
    private val day = 86_400L
    private var now = 1_800_000_000L
    private val prefs = StatusEmojisTest.Prefs()
    private var reply: GrouplairProtocol.Reply? = null
    private var asked = 0
    private val sent = mutableListOf<Pair<VipLook, Boolean>>()

    /** Stand-in for Ed25519: the "signature" is a hash of the message, repeated to 64 bytes. */
    private fun sign(id: String, exp: Long, owner: Boolean = false): ByteArray {
        val h = java.security.MessageDigest.getInstance("SHA-256").digest(if (owner) VipLooks.ownerMessage(id, exp) else VipLooks.passMessage(id, exp))
        return h + h
    }

    private fun looks(scope: TestScope) = VipLooks(
        prefs, { me }, verify = { m, s -> java.security.MessageDigest.getInstance("SHA-256").digest(m).let { (it + it).contentEquals(s) } },
        fetchPass = { asked++; reply }, sendLook = { l, g -> sent += l to g; reply("ok") }, nowMs = { now * 1000 }, scope = scope)

    private fun reply(status: String, exp: Long = 0, sig: String = "") =
        GrouplairProtocol.Reply(id = "i", ok = status == "ok", status = status, name = "", exp = exp, sig = sig)

    private fun okPass(exp: Long = now + 7 * day) = reply("ok", exp, sign(me, exp).joinToString("") { "%02x".format(it) })

    private fun payload(id: String, exp: Long = now + 7 * day, style: Int = 1) = VipPayload(exp, sign(id, exp), style, 5)

    @Test fun `valid pass shows the look until it expires, without a new message`() = runTest {
        val v = looks(this)
        v.onVisibleMessage(alice, false, payload(alice), 1)
        assertEquals(VipLook(1, 5), v.lookOf(alice))
        now += 7 * day
        assertNull(v.lookOf(alice))
    }

    @Test fun `expired passes are not kept`() = runTest {
        val v = looks(this)
        v.onVisibleMessage(alice, false, payload(alice), 1)
        now += 8 * day
        v.onVisibleMessage(bob, false, payload(bob), 2)
        assertEquals(setOf(bob), looks(this).state.value.others.keys)
    }

    @Test fun `copied, expired, far-future and broken passes are refused`() = runTest {
        val v = looks(this)
        v.onVisibleMessage(bob, false, payload(alice), 1)
        v.onVisibleMessage(bob, false, payload(bob, exp = now), 2)
        v.onVisibleMessage(bob, false, payload(bob, exp = now + 30 * day), 3)
        v.onVisibleMessage(bob, false, VipPayload(now + day, ByteArray(3), 1, 0), 4)
        assertFalse(v.isVip(bob))
    }

    @Test fun `owner needs the owner signature over the own ID`() = runTest {
        val v = looks(this)
        val exp = now + 7 * day
        v.onVisibleMessage(alice, false, VipPayload(exp, sign(alice, exp), 1, 0, sign(alice, exp, owner = true)), 1)
        v.onVisibleMessage(bob, false, VipPayload(exp, sign(bob, exp), 1, 0, sign(alice, exp, owner = true)), 1)
        assertTrue(v.isOwner(alice))
        assertTrue(v.isVip(bob))
        assertFalse(v.isOwner(bob))
        now += 7 * day
        assertFalse(v.isOwner(alice))
    }

    @Test fun `only the owner can pick a label, others stay VIP`() = runTest {
        val v = looks(this)
        val exp = now + 7 * day
        v.onVisibleMessage(alice, false, VipPayload(exp, sign(alice, exp), 1, 0, sign(alice, exp, owner = true), 2), 1)
        v.onVisibleMessage(bob, false, VipPayload(exp, sign(bob, exp), 1, 0, null, 2), 1)
        assertEquals(ProfileLabel.OFFICIAL, v.labelOf(alice))
        assertEquals(ProfileLabel.VIP, v.labelOf(bob))
        assertEquals(ProfileLabel.OFFICIAL, v.labelOf(GrouplairProtocol.BOT_ID))
        assertNull(v.labelOf(me))
        reply = okPass().copy(ownerSig = sign(me, exp, owner = true).joinToString("") { "%02x".format(it) }); v.renew()
        assertEquals(ProfileLabel.CROWN, v.labelOf(me))
        v.setOwnLabel(ProfileLabel.OFFICIAL)
        assertEquals(ProfileLabel.OFFICIAL, looks(this).labelOf(me))
        assertEquals(2, v.ownPayload()!!.label)
    }

    @Test fun `a pass stored by an older version is replaced right away`() = runTest {
        val exp = now + 7 * day
        prefs[org.thoughtcrime.securesms.preferences.PreferenceKey.json<VipLooks.Pass>("grouplair.vip_pass")] =
            VipLooks.Pass(me, exp, "ab".repeat(64))
        reply = okPass().copy(ownerSig = sign(me, exp, owner = true).joinToString("") { "%02x".format(it) })
        val v = looks(this)
        assertFalse(v.isOwner(me))
        v.renewLater(); advanceUntilIdle()
        assertTrue(v.isOwner(me))
        assertNotNull(v.ownPayload()!!.ownerSig)
    }

    @Test fun `official account has its own look that nobody can copy`() = runTest {
        val v = looks(this)
        val bot = GrouplairProtocol.BOT_ID
        assertEquals(NameStyle.OFFICIAL.id, v.lookOf(bot)?.style)
        assertEquals(StatusEmoji.GROUPLAIR.id, v.groupEmoji(bot))
        assertTrue(v.isOwner(bot))
        v.onVisibleMessage(bot, false, null, 5) // its own messages carry no pass
        assertTrue(v.isVip(bot))
        v.onVisibleMessage(alice, false, payload(alice, style = NameStyle.OFFICIAL.id), 1)
        assertEquals(0, v.lookOf(alice)?.style)
        v.setGroupVips(group, setOf(bob), mapOf(bob to VipLook(NameStyle.OFFICIAL.id)))
        assertEquals(0, v.lookOf(bob)?.style)
    }

    @Test fun `newest message decides`() = runTest {
        val v = looks(this)
        v.onVisibleMessage(alice, false, payload(alice, style = 2), 200)
        v.onVisibleMessage(alice, false, payload(alice, style = 3), 100)
        assertEquals(2, v.lookOf(alice)?.style)
        v.onVisibleMessage(alice, false, null, 300)
        assertNull(v.lookOf(alice))
        assertNull(looks(this).lookOf(alice))
    }

    @Test fun `only someone who asks or already has a pass contacts the bot`() = runTest {
        val v = looks(this)
        v.renewLater(); advanceUntilIdle()
        assertEquals(0, asked)
        reply = okPass()
        v.renewLater(ask = true); advanceUntilIdle()
        assertEquals(1, asked)
        assertTrue(v.isOwnVip())
        assertNotNull(v.ownPayload())
        now += 3600
        v.renewLater(ask = true); advanceUntilIdle()
        assertEquals("fresh pass is not renewed", 1, asked)
        now += 2 * day
        reply = okPass()
        v.renewLater(); v.renewLater(); advanceUntilIdle()
        assertEquals(2, asked)
        assertEquals(now + 7 * day, v.ownPayload()!!.exp)
    }

    @Test fun `no answer keeps the pass, not_vip removes it`() = runTest {
        val v = looks(this)
        reply = okPass(); v.renew()
        reply = null; v.renew()
        reply = reply("error"); v.renew()
        assertTrue(v.isOwnVip())
        assertTrue("survives restart", looks(this).isOwnVip())
        reply = reply("not_vip"); v.renew()
        assertFalse(v.isOwnVip())
        assertNull(v.ownPayload())
        assertFalse(looks(this).isOwnVip())
    }

    @Test fun `protected group VIPs come from the bot`() = runTest {
        val v = looks(this)
        v.setGroupVips(group, setOf(alice, bob), mapOf(alice to VipLook(2, 0, 9)))
        assertEquals(2, v.lookOf(alice)?.style)
        assertEquals(9, v.groupEmoji(alice))
        assertEquals("label without a look", 0, v.lookOf(bob)?.style)
        v.setGroupVips(group, emptySet(), emptyMap())
        assertFalse(v.isVip(alice))
    }

    @Test fun `group look goes to the bot only when switched on or off`() = runTest {
        val v = looks(this)
        reply = okPass(); v.renew()
        v.setOwn(VipLook(3))
        v.syncGroupLook(8); advanceUntilIdle()
        assertEquals(0, sent.size)
        v.setInGroups(true)
        v.syncGroupLook(8); advanceUntilIdle(); v.syncGroupLook(8); advanceUntilIdle()
        assertEquals(listOf(VipLook(3, emoji = 8) to true), sent)
        v.setInGroups(false)
        v.syncGroupLook(8); advanceUntilIdle()
        assertEquals(VipLook() to false, sent.last())
    }
}
