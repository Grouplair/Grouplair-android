package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Test
import org.thoughtcrime.securesms.grouplair.LastAdmin.Outcome

class LastAdminTest {
    private val bot = GrouplairProtocol.BOT_ID

    @Test fun `the bot is no human admin`() =
        assertEquals(Outcome.LAST, LastAdmin.outcome("me", listOf("me", bot), emptyList()))

    @Test fun `another accepted admin keeps the group`() =
        assertEquals(Outcome.OTHERS_REMAIN, LastAdmin.outcome("me", listOf("me", "alice", bot), listOf("bob")))

    @Test fun `an invited admin gets time`() =
        assertEquals(Outcome.PENDING_ONLY, LastAdmin.outcome("me", listOf("me", bot), listOf("bob")))

    @Test fun `a pending bot does not count`() =
        assertEquals(Outcome.LAST, LastAdmin.outcome("me", listOf("me"), listOf(bot)))
}
