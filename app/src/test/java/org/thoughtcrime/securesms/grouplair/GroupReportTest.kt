package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Safety (2026-11-30): members report a message or the whole protected group, sent as their group identity. */
class GroupReportTest {
    private val g = "03" + "01".repeat(32)
    private val author = "05" + "a1".repeat(32)

    @Test fun reasonsMatchTheBot() {
        assertEquals(listOf("illegal", "underage", "scam", "spam", "harassment", "other"), GroupReport.REASONS.map { it.key })
    }

    @Test fun messageReportRequest() {
        assertEquals(GrouplairProtocol.MARKER +
            """{"id":"i","op":"greport","group":"$g","reason":"illegal","details":"","hash":"h1","author":"$author","text":"bad"}""",
            GrouplairProtocol.greportRequest("i", g, "illegal", "", hash = "h1", author = author, text = "bad"))
    }

    @Test fun groupReportRequestHasNoMessageFields() {
        assertEquals(GrouplairProtocol.MARKER + """{"id":"i","op":"greport","group":"$g","reason":"spam","details":"x"}""",
            GrouplairProtocol.greportRequest("i", g, "spam", "x"))
    }

    @Test fun longTextIsClippedBeforeSending() {
        val req = GrouplairProtocol.greportRequest("i", g, "spam", "", hash = "h", author = author, text = "y".repeat(5000))
        assertEquals(true, req.contains("\"text\":\"" + "y".repeat(2000) + "\""))
        assertEquals(false, req.contains("y".repeat(2001)))
    }

    @Test fun sentAsTheGroupIdentity() = runTest {
        val sent = mutableListOf<String?>()
        val ch = GrouplairBotChannel(send = { _, asGroup -> sent += asGroup }, newId = { "id0000000000000a" }, timeoutMs = 1000,
            isProtected = { it == g })
        val a = async { ch.greport(g, "spam", "") }; runCurrent()
        assertEquals(listOf<String?>(g), sent)
        a.cancel()
    }
}
