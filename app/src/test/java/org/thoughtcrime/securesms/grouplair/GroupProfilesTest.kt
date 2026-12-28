package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.session.libsignal.utilities.AccountId

class GroupProfilesTest {
    private var stored: String? = null
    private fun profiles() = GroupProfiles(load = { stored }, save = { stored = it }, accountName = { "Alice" })
    private val g1 = AccountId("03" + "01".repeat(32))
    private val g2 = AccountId("03" + "02".repeat(32))

    @Test fun defaultIsTheAccountNameWithoutPicture() {
        val p = profiles().get(g1)
        assertEquals("Alice", p.name)
        assertNull(p.picUrl)
        assertNull(p.picKey)
    }

    @Test fun setIsPerGroupAndSurvivesAReload() {
        profiles().set(g1, GroupProfile("Spike G", "http://f/1", byteArrayOf(1, 2, 3), 99))
        val again = profiles()
        val p = again.get(g1)
        assertEquals("Spike G", p.name)
        assertEquals("http://f/1", p.picUrl)
        assertArrayEquals(byteArrayOf(1, 2, 3), p.picKey)
        assertEquals(99L, p.updatedSeconds)
        assertEquals("Alice", again.get(g2).name)
    }

    private var account = "Alice"
    private fun renaming() = GroupProfiles({ stored }, { stored = it }, { account }, { 500 })

    @Test fun followsTheAccountNameUntilAnotherNameIsPicked() {
        renaming().set(g1, GroupProfile("Alice", "http://f/1", byteArrayOf(1), 99)) // as at group creation
        renaming().set(g2, GroupProfile("Spike", null, null, 99))
        account = "Zero"
        val p = renaming().get(g1)
        assertEquals("Zero", p.name)
        assertEquals("http://f/1", p.picUrl)
        assertEquals(500L, p.updatedSeconds)
        assertEquals("Spike", renaming().get(g2).name)
        assertEquals(99L, renaming().get(g2).updatedSeconds)
    }

    @Test fun defaultNameGetsATimeOnceItChanges() {
        assertEquals(0L, renaming().get(g1).updatedSeconds)
        account = "Zero"
        assertEquals("Zero", renaming().get(g1).name)
        assertEquals(500L, renaming().get(g1).updatedSeconds)
    }

    @Test fun entriesOfOlderVersionsFollowToo() {
        stored = """{"${g1.hexString}":{"name":"Alice","at":99},"${g2.hexString}":{"name":"Spike","at":99}}"""
        renaming().beforeAccountRename()
        account = "Zero"
        assertEquals("Zero", renaming().get(g1).name)
        assertEquals("Spike", renaming().get(g2).name)
    }
}
