package org.thoughtcrime.securesms.grouplair.bot

import androidx.lifecycle.SavedStateHandle
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.thoughtcrime.securesms.MainCoroutineRule
import org.thoughtcrime.securesms.grouplair.bot.BotAdminViewModel.Load
import org.thoughtcrime.securesms.grouplair.bot.BotAdminViewModel.Notice

class BotAdminViewModelTest {
    @get:Rule val main = MainCoroutineRule()

    /** Plays the server; [next] answers come first, then the normal behaviour. */
    private class FakeServer : BotAdminClient {
        var group = BotGroup.parse(serverGroup())
        val calls = mutableListOf<Pair<String, Map<String, JsonElement>>>()
        val next = ArrayDeque<(FakeServer, Map<String, JsonElement>) -> JsonObject>()
        fun answer(status: String, vararg more: Pair<String, JsonElement>) = JsonObject(mapOf<String, JsonElement>("status" to JsonPrimitive(status)) + more)
        fun set(changes: Map<String, JsonElement>) { group = group.with(changes).copy(rev = group.rev + "+") }
        fun state(status: String) = answer(status, "rev" to JsonPrimitive(group.rev), "settings" to group.settings)
        var hidden = false
        val accounts = mutableListOf<Boolean>()
        override fun hidesIds(groupId: String) = hidden
        override suspend fun call(op: String, groupId: String?, params: Map<String, JsonElement>, asAccount: Boolean): JsonObject {
            accounts += asAccount
            assertEquals("03aa", groupId)
            calls += op to params
            next.removeFirstOrNull()?.let { return it(this, params) }
            return when (op) {
                "group" -> JsonObject(serverGroup() + ("rev" to JsonPrimitive(group.rev)) + ("settings" to group.settings))
                "settings.patch" -> if ((params["rev"] as JsonPrimitive).content != group.rev) state("changed") else { set(params["changes"] as JsonObject); state("done") }
                "inbox" -> answer("ok", "items" to JsonArray(listOf(7, 8).map { JsonObject(mapOf("id" to JsonPrimitive(it), "kind" to JsonPrimitive("join_request"))) }))
                "members", "bans" -> answer("ok")
                else -> answer("done")
            }
        }
    }

    private val server = FakeServer()
    private fun model() = BotAdminViewModel(server, SavedStateHandle(mapOf("group" to "03aa")))
    private val on = JsonPrimitive(true)

    @Test fun `loads the group, says when it can't`() {
        assertEquals("Alpha", model().state.value.group.name)
        server.next += { s, _ -> s.answer("offline") }
        assertEquals(Load.OFFLINE, model().state.value.load)
        server.next += { s, _ -> s.answer("unknown_group") }
        assertEquals(Load.NO_ACCESS, model().state.value.load)
        server.next += { s, _ -> s.answer("replay") }
        assertEquals(Load.READY, model().state.value.load)
    }

    @Test fun `a saved change stays and the next one uses the new version`() {
        val m = model()
        m.change("antiLink.enabled", on); m.change("welcome.enabled", on)
        assertTrue(server.group.isOn("antiLink.enabled") && server.group.isOn("welcome.enabled"))
        assertNull(m.state.value.notice); assertFalse(m.state.value.saving)
        assertEquals(3, server.calls.size)
    }

    @Test fun `without a connection the switch goes back`() {
        val m = model()
        server.next += { s, _ -> s.answer("offline") }
        m.change("antiLink.enabled", on)
        assertFalse(m.state.value.group.isOn("antiLink.enabled"))
        assertEquals(Notice.OFFLINE, m.state.value.notice)
    }

    @Test fun `another admin changed something else - both are kept`() {
        val m = model()
        server.set(mapOf("welcome.enabled" to on))
        m.change("antiLink.enabled", on)
        assertTrue(server.group.isOn("antiLink.enabled") && server.group.isOn("welcome.enabled"))
        assertTrue(m.state.value.group.isOn("welcome.enabled")); assertNull(m.state.value.notice)
    }

    @Test fun `another admin changed the same setting - theirs is shown`() {
        val m = model()
        server.set(mapOf("rules" to JsonPrimitive("Theirs")))
        m.change("rules", JsonPrimitive("Mine"))
        assertEquals("Theirs", server.group.string("rules")); assertEquals("Theirs", m.state.value.group.string("rules"))
        assertEquals(Notice.SAVED_BY_OTHER, m.state.value.notice)
    }

    @Test fun `answer lost but saved - no error and not saved twice`() {
        val m = model()
        server.next += { s, p -> s.set(p["changes"] as JsonObject); s.answer("replay") }
        m.change("antiLink.enabled", on)
        assertTrue(m.state.value.group.isOn("antiLink.enabled")); assertNull(m.state.value.notice)
        assertEquals(1, server.calls.count { it.first == "settings.patch" })
    }

    @Test fun `no answer but saved after all - shown when we can look`() {
        val m = model()
        server.next += { s, p -> s.set(p["changes"] as JsonObject); s.answer("offline") }
        m.change("antiLink.enabled", on)
        assertTrue(m.state.value.group.isOn("antiLink.enabled"))
    }

    @Test fun `hidden ID groups don't offer approval before joining`() {
        fun offered(m: BotAdminViewModel) = BotPage.NEW_MEMBERS.visible(m.state.value.group).flatMap { it.rows }.any { it.path == "newMembers.joinApproval" }
        assertTrue(offered(model()))
        server.hidden = true
        assertFalse(offered(model()))
    }

    @Test fun `owner - always asks as the account itself`() {
        BotAdminViewModel(server, SavedStateHandle(mapOf("group" to "03aa", "asAccount" to true))).fetch("members")
        model()
        assertEquals(listOf(true, true, false), server.accounts)
    }

    @Test fun `moderators - add, change and take away, others stay`() {
        val m = model()
        m.setModerator("05a", "Ann", listOf("warn")); m.setModerator("05b", "Bob", listOf("kick")); m.setModerator("05a", "Ann", listOf("warn", "ban"))
        assertEquals(mapOf("05b" to listOf("kick"), "05a" to listOf("warn", "ban")), server.group.moderators.associate { it.id to it.perms })
        m.setModerator("05b", "Bob", emptyList())
        assertEquals(listOf("05a"), m.state.value.group.moderators.map { it.id })
    }

    @Test fun `template - fills an empty word list, keeps your own words`() {
        val m = model()
        server.next += { s, _ -> s.answer("ok", "words" to JsonArray(listOf(JsonPrimitive("bad*")))) }
        m.applyTemplate(BotTemplate.PUBLIC)
        assertEquals(listOf("bad*"), server.group.words("wordFilter.words")); assertTrue(server.group.isOn("newMembers.captcha.enabled"))
        server.set(mapOf("wordFilter.words" to JsonArray(listOf(JsonPrimitive("mine")))))
        model().applyTemplate(BotTemplate.FRIENDS)
        assertEquals(listOf("mine"), server.group.words("wordFilter.words"))
    }

    @Test fun `after an action the list is read again`() {
        val m = model()
        m.memberAction("05a", "ban")
        assertEquals(listOf("group", "member.action", "members", "bans"), server.calls.map { it.first }); assertEquals(Notice.DONE, m.state.value.notice)
    }

    @Test fun `quick actions show what the server did`() {
        val m = model()
        m.groupAction("sleep"); assertTrue(m.state.value.group.sleeping)
        server.next += { s, _ -> s.answer("not_admin") }
        m.groupAction("mute_group"); assertFalse(m.state.value.group.muted); assertEquals(Notice.NOT_ADMIN, m.state.value.notice)
    }

    @Test fun `inbox - handled items go away, also when another admin was first`() {
        val m = model()
        m.loadInbox(); val (a, b) = m.state.value.inbox!!
        assertEquals(2, m.state.value.group.open)
        m.inboxAction(a, "approve"); assertEquals(listOf(b), m.state.value.inbox); assertEquals(1, m.state.value.group.open)
        server.next += { s, _ -> s.answer("offline") }
        m.inboxAction(b, "approve"); assertEquals(listOf(b), m.state.value.inbox); assertEquals(Notice.OFFLINE, m.state.value.notice)
        server.next += { s, _ -> s.answer("not_found") }
        m.inboxAction(b, "approve"); assertTrue(m.state.value.inbox!!.isEmpty())
    }
}
