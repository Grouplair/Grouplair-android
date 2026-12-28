package org.thoughtcrime.securesms.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.thoughtcrime.securesms.accounts.AccountSlots
import org.thoughtcrime.securesms.accounts.AccountSwitcher
import java.io.File

class StoredMediaFileTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun media(dir: File, name: String, text: String): File =
        File(dir, "app_parts").apply { mkdirs() }.let { File(it, name) }.apply { writeText(text) }

    @Test fun `media of both accounts is found after every switch`() {
        val main = tmp.root
        val slot = AccountSlots.slotDir(main, "s1")
        val a = media(main, "part1.mms", "account A").path
        val b = media(slot, "part2.mms", "account B").path

        AccountSwitcher(main).switchTo("s1")
        assertEquals("account B", StoredMediaFile.resolve(File(main, "app_parts"), b).readText())
        assertEquals("account A", StoredMediaFile.resolve(File(slot, "app_parts"), a).readText())

        AccountSwitcher(main).switchTo("s1")
        assertEquals("account A", StoredMediaFile.resolve(File(main, "app_parts"), a).readText())
        assertEquals("account B", StoredMediaFile.resolve(File(slot, "app_parts"), b).readText())
    }

    @Test fun `a file outside the media folder keeps its stored path`() {
        val other = tmp.newFile("elsewhere.mms")
        assertEquals(other, StoredMediaFile.resolve(File(tmp.root, "app_parts"), other.path))
    }

    @Test fun `never points at another account when the file is gone`() {
        val main = File(tmp.root, "app_parts")
        val gone = File(AccountSlots.slotDir(tmp.root, "s1"), "app_parts/part3.mms").path
        assertTrue(!StoredMediaFile.resolve(main, gone).exists())
    }
}
