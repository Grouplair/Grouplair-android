package org.thoughtcrime.securesms.accounts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AccountDirectoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `lists main and existing slots in order`() {
        val data = tmp.newFolder("data")
        AccountMeta.write(File(data, "files"), AccountMeta(accountId = "05aa", name = "Main"))
        AccountMeta.write(File(data, "accounts/s3/files"), AccountMeta(accountId = "05cc", name = "Three", unread = 2))
        AccountMeta.write(File(data, "accounts/s1/files"), AccountMeta(accountId = "05bb", name = "One"))

        val list = AccountDirectory(data).list()

        assertEquals(listOf("main", "s1", "s3"), list.map { it.slot })
        assertTrue(list[0].active)
        assertFalse(list[1].active)
        assertEquals("Three", list[2].meta?.name)
        assertEquals(2, list[2].meta?.unread)
        assertEquals("s2", AccountDirectory(data).freeSlot())
    }

    @Test
    fun `empty slot reads as not set up`() {
        val data = tmp.newFolder("data")
        File(data, "accounts/s1").mkdirs()
        val slot = AccountDirectory(data).list().single { it.slot == "s1" }
        assertFalse(slot.isSetUp)
        assertNull(slot.avatar)
    }

    @Test
    fun `corrupt json reads as not set up without throwing`() {
        val data = tmp.newFolder("data")
        File(data, "accounts/s2/files").mkdirs()
        File(data, "accounts/s2/files/${AccountMeta.FILE}").writeText("{not json")
        assertFalse(AccountDirectory(data).list().single { it.slot == "s2" }.isSetUp)
    }

    @Test
    fun `findSlot finds account by id`() {
        val data = tmp.newFolder("data")
        AccountMeta.write(File(data, "files"), AccountMeta(accountId = "05aa"))
        AccountMeta.write(File(data, "accounts/s4/files"), AccountMeta(accountId = "05dd"))
        assertEquals("main", AccountDirectory(data).findSlot("05aa"))
        assertEquals("s4", AccountDirectory(data).findSlot("05dd"))
        assertNull(AccountDirectory(data).findSlot("05ee"))
    }
}
