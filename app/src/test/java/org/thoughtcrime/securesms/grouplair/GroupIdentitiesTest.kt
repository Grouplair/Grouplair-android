package org.thoughtcrime.securesms.grouplair

import network.loki.messenger.libsession_util.util.Bytes
import network.loki.messenger.libsession_util.util.KeyPair
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.session.libsignal.utilities.AccountId

class GroupIdentitiesTest {
    private val g1 = AccountId("03" + "01".repeat(32))
    private val g2 = AccountId("03" + "02".repeat(32))
    private var active = setOf(g1, g2)
    private fun idFor(g: AccountId) = AccountId("05" + g.hexString.substring(2, 4).repeat(32).replace("0", "d"))

    private val identities = GroupIdentities(
        accountSecret = { ByteArray(64) { 1 } },
        groupsToPoll = { active },
        derive = { _, g -> KeyPair(Bytes(ByteArray(32) { g.hexString[3].code.toByte() }), Bytes(ByteArray(64) { g.hexString[3].code.toByte() })) },
        idOf = { kp -> idFor(if (kp.pubKey.data[0] == '1'.code.toByte()) g1 else g2) },
    )

    @Test fun oneIdentityPerActiveProtectedGroup() {
        assertEquals(mapOf(idFor(g1) to g1, idFor(g2) to g2), identities.active())
    }

    @Test fun leftGroupsDropOut() {
        active = setOf(g1)
        assertEquals(setOf(idFor(g1)), identities.active().keys)
        assertNull(identities.authFor(idFor(g2)))
    }

    @Test fun authSignsWithTheDerivedKey() {
        val auth = identities.authFor(idFor(g2))!!
        assertEquals(idFor(g2), auth.accountId)
        assertArrayEquals(ByteArray(64) { '2'.code.toByte() }, auth.ed25519PrivateKey)
    }

    @Test fun noAccountNoIdentities() {
        val none = GroupIdentities(accountSecret = { null }, groupsToPoll = { active }, derive = { _, _ -> error("x") }, idOf = { error("x") })
        assertEquals(emptyMap<AccountId, AccountId>(), none.active())
    }
}
