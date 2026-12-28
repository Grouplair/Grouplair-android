package org.thoughtcrime.securesms.accounts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** "Add account" then back: return to the account we came from, never touch a set-up account. */
class CancelAddAccountTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun data(): File = tmp.newFolder("data")

    @Test fun returnsToTheAccountWeCameFrom() {
        val d = data()
        File(d, "files").mkdirs() // empty new account in main
        AccountMeta.write(File(d, "accounts/s1/files"), AccountMeta(accountId = "05aa", name = "One"))
        AccountMeta.write(File(d, "accounts/s2/files"), AccountMeta(accountId = "05bb", name = "Two"))
        assertEquals("s2", AccountDirectory(d).returnSlotForCancelledAdd(returnTo = "05bb"))
    }

    @Test fun withoutAKnownOriginTheFirstSetUpAccount() {
        val d = data()
        File(d, "accounts/s1").mkdirs() // empty leftover slot
        AccountMeta.write(File(d, "accounts/s2/files"), AccountMeta(accountId = "05bb", name = "Two"))
        assertEquals("s2", AccountDirectory(d).returnSlotForCancelledAdd(returnTo = "05zz"))
    }

    @Test fun refusesWhenTheActiveAccountIsSetUp() {
        val d = data()
        AccountMeta.write(File(d, "files"), AccountMeta(accountId = "05aa", name = "Main"))
        AccountMeta.write(File(d, "accounts/s1/files"), AccountMeta(accountId = "05bb", name = "One"))
        assertNull(AccountDirectory(d).returnSlotForCancelledAdd(returnTo = "05bb"))
    }

    @Test fun nothingToReturnTo() {
        val d = data()
        assertNull(AccountDirectory(d).returnSlotForCancelledAdd(returnTo = null))
    }
}
