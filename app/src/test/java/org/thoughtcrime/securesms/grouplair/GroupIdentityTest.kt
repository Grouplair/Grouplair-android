package org.thoughtcrime.securesms.grouplair

import network.loki.messenger.libsession_util.util.Bytes
import network.loki.messenger.libsession_util.util.KeyPair
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.session.libsignal.utilities.AccountId
import java.security.MessageDigest

class GroupIdentityTest {
    // Stand-ins for the libsession natives (not loadable in JVM tests); the real primitives are checked end-to-end.
    private val calls = mutableListOf<Pair<ByteArray, ByteArray>>()
    private val deriver = GroupIdentityDeriver(
        hash32 = { msg, key -> calls += msg to key; MessageDigest.getInstance("SHA-256").digest(key + msg) },
        edFromSeed = { seed -> KeyPair(Bytes(seed.reversedArray()), Bytes(seed + seed)) },
        x25519FromEd = { pub -> pub.map { (it.toInt() xor 0x55).toByte() }.toByteArray() },
        sign = { msg, sk -> signed += msg; sk.copyOfRange(0, 4) },
    )
    private val signed = mutableListOf<ByteArray>()
    private val accountA = ByteArray(32) { 1 } + ByteArray(32) { 9 }
    private val accountB = ByteArray(32) { 2 } + ByteArray(32) { 9 }
    private val group1 = AccountId("03" + "02".repeat(32))
    private val group2 = AccountId("03" + "04".repeat(32))

    @Test fun usesDomainPlusGroupIdAsMessageAndAccountSeedAsKey() {
        deriver.derive(accountA, group1)
        val (msg, key) = calls.single()
        assertArrayEquals("grouplair-gid-v1".toByteArray() + byteArrayOf(3) + ByteArray(32) { 2 }, msg)
        assertArrayEquals(ByteArray(32) { 1 }, key)
    }

    @Test fun deterministicAndDifferentPerGroupAndAccount() {
        val a1 = deriver.accountId(deriver.derive(accountA, group1))
        assertEquals(a1, deriver.accountId(deriver.derive(accountA, group1)))
        assertNotEquals(a1, deriver.accountId(deriver.derive(accountA, group2)))
        assertNotEquals(a1, deriver.accountId(deriver.derive(accountB, group1)))
        assertTrue(a1.hexString.startsWith("05"))
        assertEquals(66, a1.hexString.length)
    }

    @Test fun protectedFlagSurvivesANewInstance() {
        val store = mutableSetOf<String>()
        val groups = GrouplairProtectedGroups(load = { store.toSet() }, save = { store.clear(); store.addAll(it) })
        assertFalse(groups.isProtected(group1))
        groups.add(group1)
        val afterRestart = GrouplairProtectedGroups(load = { store.toSet() }, save = { store.clear(); store.addAll(it) })
        assertTrue(afterRestart.isProtected(group1))
        assertFalse(afterRestart.isProtected(group2))
    }

    @Test fun proofSignsDomainGroupMemberAndRealId() {
        val real = "05" + "c3".repeat(32)
        val p = deriver.proof(accountA, group1, real)
        val member = deriver.accountId(deriver.derive(accountA, group1)).hexString
        assertArrayEquals(("grouplair-member-v1" + group1.hexString + member + real).toByteArray(), signed.single())
        assertEquals(member, p.member)
        assertEquals(64, p.memberEd.length)
    }

    @Test fun vaultUsesVaultDomainAndAccountSeed() {
        deriver.vault(accountA)
        val (msg, key) = calls.single()
        assertArrayEquals("grouplair-vault-v1".toByteArray(), msg)
        assertArrayEquals(ByteArray(32) { 1 }, key)
    }

    @Test fun vaultIsDeterministicAndDiffersFromGroupIdentities() {
        val v = deriver.accountId(deriver.vault(accountA))
        assertEquals(v, deriver.accountId(deriver.vault(accountA)))
        assertNotEquals(v, deriver.accountId(deriver.vault(accountB)))
        assertNotEquals(v, deriver.accountId(deriver.derive(accountA, group1)))
    }
}
