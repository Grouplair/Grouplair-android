package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IdentityMailboxTest {
    private val box = IdentityMailbox<String> { it }
    private val seen = mutableListOf<List<String>>()
    private fun handle(node: String, vararg fresh: String, later: Set<String> = emptySet()) =
        box.handle("me", node, fresh.toList()) { all -> seen += all; all.filter { it in later } }

    @Test fun `goes on after the last message, per node and per identity`() {
        assertNull(box.lastHash("me", "n1"))
        handle("n1", "a", "b")
        handle("n1")
        assertEquals("b", box.lastHash("me", "n1"))
        assertNull(box.lastHash("me", "n2"))
        assertNull(box.lastHash("other", "n1"))
    }

    @Test fun `a message that has to wait comes back until it is handled, without holding up the rest`() {
        handle("n1", "a", "b", later = setOf("a"))
        assertEquals("b", box.lastHash("me", "n1"))
        handle("n2", "a", "b", "c", later = setOf("a"))
        handle("n1")
        handle("n1")
        assertEquals(listOf(listOf("a", "b"), listOf("a", "b", "c"), listOf("a"), emptyList()), seen)
    }

    @Test fun `nothing is skipped when processing fails`() {
        runCatching { box.handle("me", "n1", listOf("a")) { error("no") } }
        assertNull(box.lastHash("me", "n1"))
    }
}
