package org.thoughtcrime.securesms.grouplair

import network.loki.messenger.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class JoinResultTextTest {
    @Test fun invitedText() = assertEquals(R.string.sucsession_join_invited, JoinResultText.messageFor("invited"))

    @Test fun timeoutHasItsOwnText() = assertEquals(R.string.sucsession_join_timeout, JoinResultText.messageFor(null))

    @Test fun everyStatusHasAText() {
        val statuses = listOf("invited", "pending", "already", "full", "unknown", "not_admin", "busy", "ratelimited", "error", "bad_request")
        statuses.forEach { assertNotEquals(0, JoinResultText.messageFor(it)) }
        assertEquals(R.string.sucsession_join_try_later, JoinResultText.messageFor("busy"))
        assertEquals(R.string.sucsession_join_try_later, JoinResultText.messageFor("ratelimited"))
        assertEquals(R.string.sucsession_join_error, JoinResultText.messageFor("something-new"))
    }

    @Test fun successStatuses() {
        assertEquals(true, JoinResultText.isDone("invited"))
        assertEquals(true, JoinResultText.isDone("already"))
        assertEquals(true, JoinResultText.isDone("pending"))
        assertEquals(false, JoinResultText.isDone("unknown"))
    }

    @Test fun retryOnlyWhenItCanHelp() {
        listOf(null, "busy", "error", "something-new").forEach { assertEquals("$it", true, JoinResultText.canRetry(it)) }
        listOf("invited", "already", "pending", "full", "unknown", "not_admin", "ratelimited").forEach {
            assertEquals(it, false, JoinResultText.canRetry(it))
        }
    }
}
