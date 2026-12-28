package org.thoughtcrime.securesms.accounts

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class SlotContextTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val base: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun `slot context maps every storage path into slot dir`() {
        val slotDir = tmp.newFolder("s1")
        val ctx = SlotContext(base, slotDir)

        assertEquals(File(slotDir, "databases/session.db"), ctx.getDatabasePath("session.db"))
        assertEquals(File(slotDir, "files"), ctx.filesDir)
        assertEquals(File(slotDir, "cache"), ctx.cacheDir)
        assertEquals(File(slotDir, "no_backup"), ctx.noBackupFilesDir)
        assertEquals(File(slotDir, "app_parts"), ctx.getDir("parts", Context.MODE_PRIVATE))
        assertTrue(ctx.filesDir.isDirectory)

        ctx.getSharedPreferences("x", 0).edit().putString("k", "v").commit()
        assertTrue(File(slotDir, "shared_prefs/x.xml").exists())
        assertFalse(base.getSharedPreferences("x", 0).contains("k"))

        ctx.openFileOutput("f.txt", Context.MODE_PRIVATE).use { it.write(1) }
        assertTrue(File(slotDir, "files/f.txt").exists())
        assertTrue("f.txt" in ctx.fileList())
        assertTrue(ctx.deleteFile("f.txt"))
    }

    @Test
    fun `main process is not wrapped`() {
        assertSame(base, SlotContext.wrap(base, slot = null))
        val wrapped = SlotContext.wrap(base, slot = "s2")
        assertTrue(wrapped is SlotContext)
        assertEquals(File(base.dataDir, "accounts/s2/files"), wrapped.filesDir)
    }

    @Test
    fun `startup waits for journal`() {
        val data = tmp.newFolder("data")
        val journal = File(data, "accounts/switch.journal")
        journal.parentFile!!.mkdirs()
        journal.writeText("s1\n1\n")
        val start = System.currentTimeMillis()
        Thread { Thread.sleep(200); journal.delete() }.start()

        val recovered = AccountStartup.awaitSwitch(data, timeoutMs = 3000)

        assertFalse(recovered)
        assertTrue(System.currentTimeMillis() - start >= 200)
    }

    @Test
    fun `startup recovers a stale journal after the timeout`() {
        val data = tmp.newFolder("data")
        File(data, "databases").mkdirs(); File(data, "databases/a.db").writeText("A")
        File(data, "accounts/s1/databases").mkdirs(); File(data, "accounts/s1/databases/b.db").writeText("B")
        File(data, "accounts/switch.journal").writeText("s1\n1\n")

        assertTrue(AccountStartup.awaitSwitch(data, timeoutMs = 100))
        assertEquals("B", File(data, "databases/b.db").readText())
        assertEquals("A", File(data, "accounts/s1/databases/a.db").readText())
    }
}
