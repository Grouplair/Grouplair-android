package org.thoughtcrime.securesms.grouplair

import network.loki.messenger.libsession_util.util.GroupInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GrouplairUserGroupsTest {
    private val prot = "03" + "01".repeat(32)
    private val normal = "03" + "02".repeat(32)
    private val main = FakeUserGroupsConfig("main")
    private val vault = FakeUserGroupsConfig("vault")
    private val pending = mutableSetOf(prot)
    private val groups = GrouplairUserGroups(main, vault) { it in pending }

    private fun info(id: String) = GroupInfo.ClosedGroupInfo(id, null, null, 0, false, "n", false, false, 0)

    @Test fun protectedGroupIsStoredInVaultOnly() {
        groups.set(groups.getOrConstructClosedGroup(prot))
        assertNotNull(vault.getClosedGroup(prot))
        assertNull(main.getClosedGroup(prot))
        assertNotNull(groups.getClosedGroup(prot))
    }

    @Test fun normalGroupIsStoredInMain() {
        groups.set(info(normal))
        assertNotNull(main.getClosedGroup(normal))
        assertNull(vault.getClosedGroup(normal))
    }

    @Test fun allListsEachGroupOnceAndHidesStaleMainCopies() {
        main.set(info(prot)) // left over from part 1
        main.set(info(normal))
        vault.set(info(prot))
        assertEquals(listOf(normal, prot), groups.allClosedGroupInfo().map { it.groupAccountId })
        assertEquals(2L, groups.sizeClosedGroup())
        assertEquals(2, groups.all().size)
    }

    @Test fun vaultEntryMakesAGroupProtectedWithoutPendingFlag() {
        pending.clear()
        vault.set(info(prot))
        assertTrue(groups.isProtected(prot))
        assertFalse(groups.isProtected(normal))
    }

    @Test fun eraseOfProtectedGroupRemovesItFromVault() {
        vault.set(info(prot))
        assertTrue(groups.eraseClosedGroup(prot))
        assertNull(vault.getClosedGroup(prot))
        groups.set(info(prot)); groups.erase(info(prot))
        assertNull(vault.getClosedGroup(prot))
    }

    @Test fun pushAndHashesComeFromMainOnly() {
        groups.set(info(prot))
        assertFalse(groups.needsPush())
        groups.push()
        assertEquals(1, main.pushes)
        assertEquals(0, vault.pushes)
        assertEquals(listOf("main"), groups.activeHashes())
    }
}
