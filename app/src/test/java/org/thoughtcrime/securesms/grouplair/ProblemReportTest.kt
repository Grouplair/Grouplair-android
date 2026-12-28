package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import java.util.zip.GZIPInputStream
import kotlin.random.Random

class ProblemReportTest {
    private val b64: (ByteArray) -> String = { Base64.getEncoder().encodeToString(it) }
    private fun unpack(s: String) = GZIPInputStream(Base64.getDecoder().decode(s).inputStream()).readBytes().decodeToString()

    @Test fun `ids, links and keys never leave the phone`() {
        val id = "05" + "ab".repeat(32)
        val key = b64(ByteArray(32) { 7 })
        assertEquals("poll <id> from <link> with <key> failed (408)",
            LogRedactor.redact("poll $id from https://file.example/f/1#k=2 with $key failed (408)"))
        assertFalse(id.uppercase() in LogRedactor.redact("x ${id.uppercase()}"))
        val trace = "at org.thoughtcrime.securesms.conversation.v2.ConversationActivityV2.onCreate(ConversationActivityV2.kt:512)"
        assertEquals(trace, LogRedactor.redact(trace))
    }

    @Test fun `a long log keeps its newest part`() {
        val text = (1..5_000).joinToString("\n") { "$it ${Random(it).nextLong()}" } + "\nLAST"
        val packed = LogRedactor.pack(text, max = 20_000, base64 = b64)
        assertTrue(packed.length <= 20_000)
        assertTrue(unpack(packed).endsWith("LAST"))
        assertEquals("short", unpack(LogRedactor.pack("short", base64 = b64)))
    }

    @Test fun `network question only when it helps`() {
        assertTrue(HomePrompts.askNetwork(chosen = false, groupsOn = true, metered = true, lowOnSpace = false))
        assertFalse(HomePrompts.askNetwork(chosen = true, groupsOn = true, metered = true, lowOnSpace = false))
        assertFalse(HomePrompts.askNetwork(chosen = false, groupsOn = true, metered = false, lowOnSpace = false))
        assertFalse(HomePrompts.askNetwork(chosen = false, groupsOn = false, metered = true, lowOnSpace = false))
        assertFalse(HomePrompts.askNetwork(chosen = false, groupsOn = true, metered = true, lowOnSpace = true))
    }

    @Test fun `bot chat shows once there are real messages`() {
        val bot = GrouplairProtocol.BOT_ID
        assertFalse(GrouplairProtocol.showsInList(bot, null))
        assertFalse(GrouplairProtocol.showsInList(bot, GrouplairProtocol.joinRequest("1", "ABCDEFGH")))
        assertTrue(GrouplairProtocol.showsInList(bot, "hello"))
        assertTrue(GrouplairProtocol.showsInList("05" + "1".repeat(64), null))
    }
}
