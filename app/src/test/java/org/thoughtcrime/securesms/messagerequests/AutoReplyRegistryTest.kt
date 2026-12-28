package org.thoughtcrime.securesms.messagerequests

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoReplyRegistryTest {
    @Test fun registeredTimestampIsRecognised() {
        val r = AutoReplyRegistry()
        r.register(1_000L)
        assertTrue(r.isAutoReply(1_000L))
        assertFalse(r.isAutoReply(1_001L))
    }

    @Test fun keepsOnlyTheLatestEntries() {
        val r = AutoReplyRegistry(maxEntries = 3)
        (1L..5L).forEach(r::register)
        assertFalse(r.isAutoReply(1L))
        assertFalse(r.isAutoReply(2L))
        assertTrue(r.isAutoReply(5L))
    }
}
