package org.thoughtcrime.securesms.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class ChangedThreadsTest {
    private data class Row(val address: String, val id: Long, val version: Int)
    private val ids = mutableMapOf("ann" to 1L, "bob" to 2L, "group" to 3L)
    private val versions = HashMap<String, Int>()
    private val loads = mutableListOf<Set<String>>()
    private val list = ChangedThreads<String, Row>({ it.address }, { it.id }, { it.startsWith("group") }) { wanted ->
        loads += wanted.toSet()
        wanted.mapNotNull { a -> ids[a]?.let { Row(a, it, versions.merge(a, 1, Int::plus)!!) } }
    }
    private val all = setOf("ann", "bob", "group")
    private fun lastLoad() = loads.last()

    @Test fun onlyTheChatWithANewMessageIsReloaded() {
        assertEquals(listOf("ann", "bob", "group"), list.rows(all).map { it.address })
        list.thread(2)
        assertEquals(listOf(1, 2, 1), list.rows(all).map { it.version })
        assertEquals(setOf("bob"), lastLoad())
    }

    @Test fun nothingChangedCostsNothing() {
        list.rows(all); list.rows(all)
        assertEquals(1, loads.size)
    }

    @Test fun aNewNameAlsoRefreshesGroups() {
        list.rows(all); list.person("ann"); list.rows(all)
        assertEquals(setOf("ann", "group"), lastLoad())
    }

    @Test fun messageInAnUnknownChatReloadsEverything() {
        list.rows(all); list.thread(99); list.rows(all)
        assertEquals(all, lastLoad())
    }

    @Test fun newAndRemovedChats() {
        list.rows(all)
        ids["cas"] = 4
        assertEquals(listOf("bob", "cas"), list.rows(setOf("bob", "cas")).map { it.address })
        assertEquals(setOf("cas"), lastLoad())
        ids.remove("bob"); list.address("bob")
        assertEquals("deleted chat disappears", listOf("cas"), list.rows(setOf("bob", "cas")).map { it.address })
    }

    @Test fun aFailedLoadIsDoneAgainInFull() {
        var fail = true
        val l = ChangedThreads<String, Row>({ it.address }, { it.id }, { false }) { w -> if (fail) error("db"); w.map { Row(it, 1, 1) } }
        runCatching { l.rows(all) }
        fail = false
        assertEquals(3, l.rows(all).size)
    }
}
