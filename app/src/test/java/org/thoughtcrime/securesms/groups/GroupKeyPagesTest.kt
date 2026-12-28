package org.thoughtcrime.securesms.groups

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.session.libsession.snode.model.RetrieveMessageResponse

class GroupKeyPagesTest {
    private fun key(n: Int, size: Int = 10) = RetrieveMessageResponse.Message(hash = "h$n", dataB64 = "A".repeat(size))
    private val full = List(4) { key(it, GroupKeyPages.FULL_PAGE_BYTES / 4) }

    @Test fun oneAnswerIsEnoughForANormalGroup() = runTest {
        val first = listOf(key(1), key(2))
        assertEquals(first, GroupKeyPages.rest(first) { error("not asked again") })
        assertEquals(0, GroupKeyPages.rest(emptyList()) { error("not asked again") }.size)
    }

    @Test fun aBigGroupIsReadToTheEndInOrder() = runTest {
        val asked = mutableListOf<String>()
        val second = List(4) { key(10 + it, GroupKeyPages.FULL_PAGE_BYTES / 4) }
        val all = GroupKeyPages.rest(full) { last -> asked += last; if (last == "h3") second else listOf(key(99)) }
        assertEquals(listOf("h3", "h13"), asked)
        assertEquals("the newest key, the one for a new member, comes last", "h99", all.last().hash)
        assertEquals(9, all.size)
    }

    @Test fun neverAsksForEver() = runTest {
        var asked = 0
        GroupKeyPages.rest(full) { asked++; full }
        assertEquals(39, asked)
    }
}
