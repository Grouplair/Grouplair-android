package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Test

class JoinedGroupsTest {
    /** Same value as in the search server's test. */
    @Test fun hashMatchesTheServer() =
        assertEquals("b156372c60fd58d7130111c4", JoinedGroups.hash("03" + "ab".repeat(32)))

    @Test fun cooldownComesWithTheReply() {
        val r = GrouplairProtocol.parseReply(GrouplairProtocol.MARKER + """{"id":"i","status":"ratelimited","retry_after":7200}""")!!
        assertEquals(7200L, r.retryAfter)
    }
}
