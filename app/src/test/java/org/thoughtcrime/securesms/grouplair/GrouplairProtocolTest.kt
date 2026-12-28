package org.thoughtcrime.securesms.grouplair

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GrouplairProtocolTest {
    @Test fun joinRequestHasMarkerAndJson() {
        val text = GrouplairProtocol.joinRequest("a1b2c3d4e5f60718", "ABCDEFGH")
        assertTrue(text.startsWith(GrouplairProtocol.MARKER))
        val obj = Json.parseToJsonElement(text.removePrefix(GrouplairProtocol.MARKER)).jsonObject
        assertEquals("a1b2c3d4e5f60718", obj["id"]!!.jsonPrimitive.content)
        assertEquals("join", obj["op"]!!.jsonPrimitive.content)
        assertEquals("ABCDEFGH", obj["code"]!!.jsonPrimitive.content)
    }

    @Test fun parseReplyReadsFields() {
        val r = GrouplairProtocol.parseReply(GrouplairProtocol.MARKER + """{"id":"x1","ok":true,"status":"invited","name":"Cats"}""")
        assertEquals(GrouplairProtocol.Reply("x1", true, "invited", "Cats"), r)
    }

    @Test fun parseReplyIgnoresNonMachine() = assertNull(GrouplairProtocol.parseReply("hello"))

    @Test fun parseReplyIgnoresBrokenJson() = assertNull(GrouplairProtocol.parseReply(GrouplairProtocol.MARKER + "{"))

    @Test fun isMachine() {
        assertTrue(GrouplairProtocol.isMachine(GrouplairProtocol.MARKER + "{}"))
        assertFalse(GrouplairProtocol.isMachine("hi"))
        assertFalse(GrouplairProtocol.isMachine(null))
    }

    @Test fun normalizeCode() {
        assertEquals("ABCDEFGH", GrouplairProtocol.normalizeCode("abcd-efgh"))
        assertEquals("ABCDEFGH", GrouplairProtocol.normalizeCode(" ab cd ef gh "))
        assertNull(GrouplairProtocol.normalizeCode("ABC0EFGH"))
        assertNull(GrouplairProtocol.normalizeCode("ABCDEFG"))
    }
}

class GrouplairModProtocolTest {
    private val group = "03" + "ab".repeat(32)
    private val target = "05" + "cd".repeat(32)

    private fun body(text: String) =
        kotlinx.serialization.json.Json.parseToJsonElement(text.removePrefix(GrouplairProtocol.MARKER)).jsonObject

    @Test fun capabilitiesRequest() {
        val o = body(GrouplairProtocol.capabilitiesRequest("i1", group))
        assertEquals("capabilities", o["op"]!!.jsonPrimitive.content)
        assertEquals(group, o["group"]!!.jsonPrimitive.content)
    }

    @Test fun modRequestCarriesOnlyGivenFields() {
        val o = body(GrouplairProtocol.modRequest("i2", group, "timeout", target = target, minutes = 120))
        assertEquals("mod", o["op"]!!.jsonPrimitive.content)
        assertEquals("timeout", o["action"]!!.jsonPrimitive.content)
        assertEquals(target, o["target"]!!.jsonPrimitive.content)
        assertEquals("120", o["minutes"]!!.jsonPrimitive.content)
        assertNull(o["hash"])
    }

    @Test fun parsesCapabilitiesReply() {
        val r = GrouplairProtocol.parseReply(GrouplairProtocol.MARKER +
            """{"id":"i1","ok":true,"status":"ok","botAdmin":true,"actions":["delete","warn","ban"]}""")!!
        assertEquals(listOf("delete", "warn", "ban"), r.actions)
        assertEquals(true, r.botAdmin)
    }

    @Test fun parsesErrorDetail() {
        val r = GrouplairProtocol.parseReply(GrouplairProtocol.MARKER + """{"id":"e","ok":false,"status":"error","detail":"swarm timeout"}""")!!
        assertEquals("swarm timeout", r.detail)
        assertEquals(emptyList<String>(), r.actions)
    }
}

class GrouplairPublishProtocolTest {
    @Test fun publishRequest() {
        val o = kotlinx.serialization.json.Json.parseToJsonElement(
            GrouplairProtocol.publishRequest("p1", "03" + "ab".repeat(32), "Cats", "About cats.", nsfw = true, captcha = "tok123")
                .removePrefix(GrouplairProtocol.MARKER)).jsonObject
        assertEquals("publish", o["op"]!!.jsonPrimitive.content)
        assertEquals("Cats", o["name"]!!.jsonPrimitive.content)
        assertEquals("true", o["nsfw"]!!.jsonPrimitive.content)
        assertEquals("tok123", o["captcha"]!!.jsonPrimitive.content)
    }

    @Test fun reportRequest() {
        val o = kotlinx.serialization.json.Json.parseToJsonElement(
            GrouplairProtocol.reportRequest("r1", listingId = 77, reason = "scam", details = "asks for money")
                .removePrefix(GrouplairProtocol.MARKER)).jsonObject
        assertEquals("report", o["op"]!!.jsonPrimitive.content)
        assertEquals("77", o["listing"]!!.jsonPrimitive.content)
        assertEquals("scam", o["reason"]!!.jsonPrimitive.content)
        assertEquals("asks for money", o["details"]!!.jsonPrimitive.content)
    }

    @Test fun reportReasonsMatchTheSite() {
        assertEquals(listOf("dead_link", "scam", "inappropriate", "underage", "spam", "other"), GrouplairProtocol.REPORT_REASONS)
    }

    @Test fun parsesPublishReply() {
        val r = GrouplairProtocol.parseReply(GrouplairProtocol.MARKER +
            """{"id":"p1","ok":true,"status":"published","name":"Cats","join_code":"ABCDEFGH","url":"https://grouplair.com/group/0123456789ab"}""")!!
        assertEquals("ABCDEFGH", r.joinCode)
        assertEquals("https://grouplair.com/group/0123456789ab", r.url)
    }

    @Test fun protectedRequestsAndReplyFields() {
        val proof = GroupIdentityProof(member = "05bb", memberEd = "ed", sig = "s1")
        assertEquals(GrouplairProtocol.MARKER + """{"id":"r1","op":"gregister","group":"03aa","member":"05bb","member_ed":"ed","sig":"s1"}""",
            GrouplairProtocol.gregisterRequest("r1", "03aa", proof))
        assertEquals(GrouplairProtocol.MARKER + """{"id":"j1","op":"gjoin","code":"ABCDEFGH","member":"05bb","member_ed":"ed","sig":"s1"}""",
            GrouplairProtocol.gjoinRequest("j1", "ABCDEFGH", proof))
        val r = GrouplairProtocol.parseReply(GrouplairProtocol.MARKER +
            """{"id":"j1","ok":true,"status":"ok","name":"Cats","group":"03aa","auth":"abcd"}""")!!
        assertEquals("03aa", r.group)
        assertEquals("abcd", r.auth)
        assertTrue(GrouplairProtocol.publishRequest("p", "03aa", "n", "d", false, "c", member = "05bb").contains("\"member\":\"05bb\""))
    }

    @Test fun oregisterRequestJson() {
        assertEquals(GrouplairProtocol.MARKER + """{"id":"r2","op":"oregister","group":"03aa"}""",
            GrouplairProtocol.oregisterRequest("r2", "03aa"))
    }
}
