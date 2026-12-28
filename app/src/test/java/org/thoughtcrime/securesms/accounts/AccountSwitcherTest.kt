package org.thoughtcrime.securesms.accounts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AccountSwitcherTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun setUp(): File {
        val data = tmp.newFolder("data")
        File(data, "databases").mkdirs(); File(data, "databases/a.db").writeText("A")
        File(data, "shared_prefs").mkdirs(); File(data, "shared_prefs/p.xml").writeText("A")
        File(data, "files").mkdirs(); File(data, "files/f").writeText("A")
        File(data, "app_parts").mkdirs(); File(data, "app_parts/x").writeText("A")
        File(data, "code_cache").mkdirs(); File(data, "code_cache/c").writeText("C")
        File(data, "accounts/s2/databases").mkdirs(); File(data, "accounts/s2/databases/b.db").writeText("B")
        return data
    }

    private fun assertSwitched(data: File) {
        assertEquals("B", File(data, "databases/b.db").readText())
        assertFalse(File(data, "databases/a.db").exists())
        assertEquals("A", File(data, "accounts/s2/databases/a.db").readText())
        assertEquals("A", File(data, "accounts/s2/shared_prefs/p.xml").readText())
        assertEquals("A", File(data, "accounts/s2/files/f").readText())
        assertEquals("A", File(data, "accounts/s2/app_parts/x").readText())
        assertFalse(File(data, "app_parts").exists())
        assertEquals("C", File(data, "code_cache/c").readText())
        assertFalse(File(data, "accounts/.tmp").exists())
        assertFalse(AccountSwitcher(data).journalExists())
    }

    @Test
    fun `switch swaps folders`() {
        val data = setUp()
        AccountSwitcher(data).switchTo("s2")
        assertSwitched(data)
    }

    @Test
    fun `switching back restores the original layout`() {
        val data = setUp()
        AccountSwitcher(data).switchTo("s2")
        AccountSwitcher(data).switchTo("s2")
        assertEquals("A", File(data, "databases/a.db").readText())
        assertEquals("B", File(data, "accounts/s2/databases/b.db").readText())
    }

    @Test
    fun `recover after crash in every phase`() {
        for (phase in 1..3) {
            tmp.root.listFiles()?.forEach { it.deleteRecursively() }
            val data = setUp()
            val switcher = AccountSwitcher(data)
            // Run the switch up to and including [phase], but halfway through that phase's moves.
            switcher.switchTo("s2", crashAfterPhase = phase, crashHalfway = true)
            assertTrue("journal after phase $phase", switcher.journalExists())
            assertTrue(AccountSwitcher(data).recover())
            assertSwitched(data)
            assertFalse(AccountSwitcher(data).recover())
            assertSwitched(data)
        }
    }

    @Test
    fun `switch to missing slot throws and changes nothing`() {
        val data = setUp()
        try {
            AccountSwitcher(data).switchTo("s3")
            fail("expected exception")
        } catch (e: IllegalArgumentException) {
        }
        assertEquals("A", File(data, "databases/a.db").readText())
        assertFalse(AccountSwitcher(data).journalExists())
    }

    @Test
    fun `createEmptySlot picks first free and returns null when full`() {
        val data = setUp()
        val switcher = AccountSwitcher(data)
        assertEquals("s1", switcher.createEmptySlot())
        assertTrue(File(data, "accounts/s1").isDirectory)
        assertEquals("s3", switcher.createEmptySlot())
        assertEquals("s4", switcher.createEmptySlot())
        assertNull(switcher.createEmptySlot())
    }

    @Test
    fun `removeSlot refuses main and unknown names`() {
        val data = setUp()
        val switcher = AccountSwitcher(data)
        for (bad in listOf("main", "..", "s9", "", ".tmp")) {
            try {
                switcher.removeSlot(bad)
                fail("expected exception for '$bad'")
            } catch (e: IllegalArgumentException) {
            }
        }
        assertTrue(File(data, "databases/a.db").exists())
        switcher.removeSlot("s2")
        assertFalse(File(data, "accounts/s2").exists())
    }
}

class AccountSwitcherLockTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `lock is held until released and goes stale`() {
        val switcher = AccountSwitcher(tmp.newFolder("data"))
        assertFalse(switcher.isLocked())
        switcher.acquireLock()
        assertTrue(switcher.isLocked())
        assertFalse(switcher.isLocked(now = System.currentTimeMillis() + AccountSwitcher.LOCK_STALE_MS + 1000))
        switcher.releaseLock()
        assertFalse(switcher.isLocked())
    }

    @Test
    fun `startup waits for the lock`() {
        val data = tmp.newFolder("data2")
        val switcher = AccountSwitcher(data)
        switcher.acquireLock()
        val start = System.currentTimeMillis()
        Thread { Thread.sleep(200); switcher.releaseLock() }.start()
        assertFalse(AccountStartup.awaitSwitch(data, timeoutMs = 3000))
        assertTrue(System.currentTimeMillis() - start >= 200)
    }
}
