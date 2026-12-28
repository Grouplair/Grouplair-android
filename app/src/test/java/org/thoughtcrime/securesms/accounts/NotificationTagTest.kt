package org.thoughtcrime.securesms.accounts

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationTagTest {
    @Test
    fun `thread tags differ per account`() {
        assertNotEquals(AccountNotifications.threadTag(5, "aaaa1111"), AccountNotifications.threadTag(5, "bbbb2222"))
        assertNotEquals(AccountNotifications.messageTag("5-true", "aaaa1111"), AccountNotifications.messageTag("5-true", "bbbb2222"))
    }

    @Test
    fun `isOurs only matches own account`() {
        assertTrue(AccountNotifications.isOurs(AccountNotifications.threadTag(5, "aaaa1111"), "aaaa1111"))
        assertTrue(AccountNotifications.isOurs(AccountNotifications.messageTag("7-false", "aaaa1111"), "aaaa1111"))
        assertFalse(AccountNotifications.isOurs(AccountNotifications.threadTag(5, "bbbb2222"), "aaaa1111"))
        assertFalse(AccountNotifications.isOurs(null, "aaaa1111"))
    }

    @Test
    fun `key is 8 hex chars after the 05 prefix`() {
        assertTrue(AccountMetaWriter.keyOf("05" + "ab".repeat(32)) == "abababab")
    }
}
