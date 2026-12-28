package org.thoughtcrime.securesms.grouplair

import network.loki.messenger.libsession_util.util.Bytes
import network.loki.messenger.libsession_util.util.KeyPair
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.session.libsession.messaging.messages.Destination
import org.session.libsignal.utilities.AccountId

/** Which identity, key and profile a send uses (the native encoding itself is checked end-to-end). */
class SendIdentityTest {
    private val me = "05" + "aa".repeat(32)
    private val accountSecret = ByteArray(64) { 7 }
    private val protectedGroup = AccountId("03" + "01".repeat(32))
    private val classicGroup = AccountId("03" + "02".repeat(32))
    private val peer = "05" + "b1".repeat(32)
    private val stranger = "05" + "b2".repeat(32)
    private var stored: String? = null
    private val dms = GroupDms(load = { stored }, save = { stored = it }).apply { add(peer, protectedGroup) }

    private fun derivedKp(g: AccountId) = KeyPair(Bytes(ByteArray(32) { g.hexString[3].code.toByte() }), Bytes(ByteArray(64) { 3 }))
    private fun derivedId(g: AccountId) = "05" + g.hexString.substring(2, 4).repeat(32).replace("01", "d1")

    private val ids = SendIdentity(
        accountId = { me },
        accountSecret = { accountSecret },
        derive = { _, g -> derivedKp(g) },
        idOf = { kp -> AccountId(if (kp.pubKey.data[0] == '1'.code.toByte()) derivedId(protectedGroup) else me) },
        isProtected = { it == protectedGroup },
        groupDms = dms,
    )

    @Test fun normalContactUsesTheAccount() {
        val id = ids.resolve(Destination.Contact(stranger), asGroup = null)
        assertNull(id.groupId)
        assertEquals(me, id.senderId)
        assertArrayEquals(accountSecret, id.edSecret)
        assertTrue(id.attachPro)
        assertTrue(id.syncToSelf)
    }

    @Test fun groupDmPeerUsesTheGroupIdentity() {
        val id = ids.resolve(Destination.Contact(peer), asGroup = null)
        assertEquals(protectedGroup, id.groupId)
        assertEquals(derivedId(protectedGroup), id.senderId)
        assertArrayEquals(ByteArray(64) { 3 }, id.edSecret)
        assertFalse(id.attachPro)
        assertFalse(id.syncToSelf)
    }

    @Test fun protectedGroupMessageUsesTheGroupIdentityWithoutPro() {
        val id = ids.resolve(Destination.ClosedGroup(protectedGroup.hexString), asGroup = null)
        assertEquals(protectedGroup, id.groupId)
        assertArrayEquals(ByteArray(64) { 3 }, id.edSecret)
        assertFalse(id.attachPro)
    }

    @Test fun classicGroupUsesTheAccount() {
        val id = ids.resolve(Destination.ClosedGroup(classicGroup.hexString), asGroup = null)
        assertNull(id.groupId)
        assertArrayEquals(accountSecret, id.edSecret)
        assertTrue(id.attachPro)
    }

    @Test fun asGroupForcesTheGroupIdentityEvenToTheBot() {
        val id = ids.resolve(Destination.Contact(GrouplairProtocol.BOT_ID), asGroup = protectedGroup)
        assertEquals(protectedGroup, id.groupId)
        assertEquals(derivedId(protectedGroup), id.senderId)
        assertFalse(id.syncToSelf)
    }

    @Test(expected = SendIdentity.LeftGroup::class)
    fun sendingToAPeerOfALeftGroupIsRefused() {
        dms.removeGroup(protectedGroup)
        ids.resolve(Destination.Contact(peer), asGroup = null)
    }

    @Test fun groupControlMessagesOfAProtectedGroupGoAsItsIdentity() {
        assertEquals(protectedGroup, ids.forGroupControl(protectedGroup))
        assertNull(ids.forGroupControl(classicGroup))
    }
}
