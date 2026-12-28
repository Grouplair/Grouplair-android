package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GrouplairProtocolPart3Test {
    private val g = "03" + "01".repeat(32)
    private val m = "05" + "a1".repeat(32)
    private val r = "05" + "b1".repeat(32)

    @Test fun requests() {
        assertEquals(GrouplairProtocol.MARKER + """{"id":"i","op":"ginfo","group":"$g"}""", GrouplairProtocol.ginfoRequest("i", g))
        assertEquals(GrouplairProtocol.MARKER + """{"id":"i","op":"gsettings","group":"$g","dm_policy":"members"}""",
            GrouplairProtocol.gsettingsRequest("i", g, "members"))
        assertEquals(GrouplairProtocol.MARKER + """{"id":"i","op":"viplookup","group":"$g"}""", GrouplairProtocol.viplookupRequest("i", g))
    }

    @Test fun parsesPolicyVipsAndMembers() {
        val reply = GrouplairProtocol.parseReply(GrouplairProtocol.MARKER +
            """{"id":"i","ok":true,"status":"ok","name":"","dm_policy":"vips","vips":["$m"],"you_vip":true,"members":[{"member":"$m","real":"$r"}]}""")!!
        assertEquals("vips", reply.dmPolicy)
        assertEquals(listOf(m), reply.vips)
        assertTrue(reply.youVip)
        assertEquals(emptyMap<String, VipLook>(), reply.looks)
        val look = GrouplairProtocol.parseReply(GrouplairProtocol.MARKER +
            """{"id":"i","ok":true,"status":"ok","looks":{"$m":[7,255,8]},"exp":1800000000,"sig":"ab"}""")!!
        assertEquals(mapOf(m to VipLook(7, 255, 8)), look.looks)
        assertEquals(1_800_000_000L, look.exp)
        assertEquals("ab", look.sig)
        assertEquals(mapOf(m to r), reply.members)
    }

    @Test fun missingFieldsDefault() {
        val reply = GrouplairProtocol.parseReply(GrouplairProtocol.MARKER + """{"id":"i","ok":true,"status":"ok"}""")!!
        assertEquals("", reply.dmPolicy)
        assertEquals(emptyList<String>(), reply.vips)
        assertEquals(emptyMap<String, String>(), reply.members)
    }

    @Test fun groupRequestsGoAsTheGroupIdentityLookupFromTheAccount() = runTest {
        val sent = mutableListOf<Pair<String, String?>>()
        val ch = GrouplairBotChannel(send = { t, asGroup -> sent += t to asGroup }, newId = { "id0000000000000a" }, timeoutMs = 1000,
            isProtected = { it == g })
        val a = async { ch.ginfo(g) }; runCurrent()
        val b = async { ch.capabilities(g) }; runCurrent()
        val c = async { ch.viplookup(g) }; runCurrent()
        val d = async { ch.capabilities("03" + "02".repeat(32)) }; runCurrent()
        assertEquals(listOf(g, g, null, null), sent.map { it.second })
        listOf(a, b, c, d).forEach { it.cancel() }
    }

    @Test fun replyArrivingViaAGroupIdentityPollStillCompletes() = runTest {
        val ch = GrouplairBotChannel(send = { _, _ -> }, newId = { "id0000000000000a" }, timeoutMs = 1000, isProtected = { true })
        val a = async { ch.ginfo(g) }; runCurrent()
        assertTrue(ch.onIncoming(GrouplairProtocol.BOT_ID, isSenderSelf = false,
            text = GrouplairProtocol.MARKER + """{"id":"id0000000000000a","ok":true,"status":"ok","dm_policy":"off"}"""))
        assertEquals("off", a.await()!!.dmPolicy)
    }
}
