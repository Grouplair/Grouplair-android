package org.thoughtcrime.securesms.grouplair.bot

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class BotListsTest {
    private val group = BotGroup.parse(serverGroup()).copy(actions = setOf("warn", "timeout", "untimeout", "mute_member", "unmute_member", "kick", "ban"))
    private val ann = BotMember("05a", "Ann", admin = false, bot = false, pending = false, warnings = 0, muted = false, mutedUntil = 0, lastAt = 0, messages30d = 0)

    @Test fun `templates and copying only use settings the server knows`() {
        BotTemplate.entries.forEach { t -> t.changes.keys.forEach { assertTrue("${t.name} $it", it in group.paths) } }
        BotTemplate.entries.forEach { t -> val g = group.with(t.changes); t.changes.forEach { (k, v) -> assertEquals(v, g[k]) } }
    }

    @Test fun `copying leaves people and the switch alone`() {
        val from = group.with(mapOf("active" to JsonPrimitive(true), "rules" to JsonPrimitive("Theirs"), "newMembers.joinApproval" to JsonPrimitive(true)))
        assertEquals(setOf("rules", "newMembers.joinApproval"), BotSetup.copyable(from, group).keys)
        assertEquals(setOf("rules"), BotSetup.copyable(from, group.copy(hidesIds = true)).keys)
    }

    @Test fun `what you can do with a member`() {
        assertTrue(MemberOption.of(group, ann.copy(admin = true)).isEmpty()); assertTrue(MemberOption.of(group, ann.copy(pending = true)).isEmpty())
        assertFalse(MemberOption.UNMUTE in MemberOption.of(group, ann)); assertFalse(MemberOption.CLEAR in MemberOption.of(group, ann))
        assertTrue(MemberOption.UNMUTE in MemberOption.of(group, ann.copy(muted = true)))
        val mod = group.copy(role = "moderator", actions = setOf("warn"))
        assertEquals(listOf(MemberOption.WARN), MemberOption.of(mod, ann))
        assertEquals(listOf(MemberOption.WARN), MemberOption.of(group.copy(botAdmin = false), ann))
    }

    @Test fun `my groups - own role wins from owner, waiting first`() {
        fun row(id: String, role: String, open: Int = 0) = BotGroupRow(id, id, 1, true, true, role, open)
        val m = BotGroupRow.merge(listOf(row("a", "owner"), row("a", "admin"), row("b", "owner", 2)))
        assertEquals(listOf("b" to true, "a" to false), m.map { it.id to it.asAccount })
    }

    @Test fun `notices from the bot`() {
        val g = "03" + "ab".repeat(32)
        assertEquals(BotEvent(g, "Alpha", 2, "join_request", false), BotEvent.parse("""⟦gl1⟧{"event":"inbox","group":"$g","name":"Alpha","open":2,"kind":"join_request"}"""))
        listOf("""{"event":"other","group":"$g","open":1}""", """{"event":"inbox","group":"x","open":1}""", """{"event":"inbox","group":"$g","open":0}""", "{", "[]").forEach { assertNull(it, BotEvent.parse("⟦gl1⟧$it")) }
    }

    @Test fun `schedules - there and back`() {
        val o = Json.parseToJsonElement("""{"id":3,"text":"Hi","kind":"weekly","time":"08:15","days":[1,0],"interval":null,"at":null,"enabled":true,"next":5}""").jsonObject
        val s = BotSchedule.parse(o)
        assertEquals(setOf(0, 1), s.days); assertEquals("08:15", s.time)
        val out = s.toJson()
        assertEquals(3, out.int("id")); assertNull(out["at"]); assertEquals(listOf("0", "1"), out.strings("days"))
    }

    @Test fun `date and time on this phone`() {
        val z = ZoneId.of("Europe/Amsterdam")
        val at = BotTime.moment(1_798_156_800_000, "00:30", z)          // 25 Dec 2026
        assertEquals("00:30", BotTime.timeOf(at, z)); assertEquals(1_798_156_800_000, BotTime.dayOf(at, z)); assertEquals(1_798_156_800_000 - 30 * 60_000, at)
    }

    @Test fun `every setting has a name in the list of changes`() = group.paths.forEach { assertNotNull(it, BotChanges.titleOf(it)) }
}
