package org.thoughtcrime.securesms.grouplair

import network.loki.messenger.libsession_util.util.GroupInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultMigrationTest {
    private val prot = "03" + "01".repeat(32)
    private val normal = "03" + "02".repeat(32)
    private val main = FakeUserGroupsConfig("main")
    private val vault = FakeUserGroupsConfig("vault")
    private val groups = GrouplairUserGroups(main, vault) { it == prot }

    private fun info(id: String, name: String = "n") = GroupInfo.ClosedGroupInfo(id, null, null, 0, false, name, false, false, 0)

    @Test fun movesProtectedGroupFromMainToVault() {
        main.set(info(prot, "GL e2e")); main.set(info(normal))
        main.confirmPushed(1, emptyArray())

        assertTrue(groups.migrateFromMain())

        assertNull(main.getClosedGroup(prot))
        assertEquals("GL e2e", vault.getClosedGroup(prot)?.name)
        assertNotNull(main.getClosedGroup(normal))
        assertTrue(main.needsPush()) // the erase reaches the swarm, so the official app drops it
        assertEquals(listOf(normal, prot), groups.allClosedGroupInfo().map { it.groupAccountId })
    }

    @Test fun keepsTheVaultCopyWhenBothExist() {
        main.set(info(prot, "old")); vault.set(info(prot, "new"))
        groups.migrateFromMain()
        assertEquals("new", vault.getClosedGroup(prot)?.name)
        assertNull(main.getClosedGroup(prot))
    }

    @Test fun nothingToMigrateChangesNothing() {
        main.set(info(normal)); main.confirmPushed(1, emptyArray())
        assertFalse(groups.migrateFromMain())
        assertFalse(main.needsPush())
        assertFalse(vault.needsPush())
    }
}
