package org.thoughtcrime.securesms.grouplair.bot

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import javax.inject.Inject

/** One group in the Moderation bot screens. Shows a change at once and takes it back when the bot did not save it. */
@HiltViewModel
class BotAdminViewModel @Inject constructor(private val client: BotAdminClient, saved: SavedStateHandle) : ViewModel() {
    enum class Load { LOADING, READY, OFFLINE, NO_ACCESS }

    /** Something to tell once. */
    enum class Notice { OFFLINE, SAVED_BY_OTHER, FAILED, DENIED, NOT_ADMIN, TOO_LONG, POSTED, BUSY, NO_RULES, PROTECTED, DONE }

    data class UiState(
        val load: Load = Load.LOADING,
        val group: BotGroup = BotGroup(),
        val inbox: List<BotInboxItem>? = null,
        val saving: Boolean = false,
        val busyItem: Long? = null,
        val notice: Notice? = null,
        /** Latest answers of the lists: members, bans, schedules, log, history, stats. */
        val data: Map<String, JsonObject> = emptyMap(),
    )

    private val groupId: String = saved.get<String>(EXTRA_GROUP).orEmpty()
    private val asAccount: Boolean = saved.get<Boolean>(EXTRA_ACCOUNT) ?: false
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state
    private val writing = Mutex()     // one change at a time: each needs the version the previous one returned

    init { reload() }

    fun reload() { viewModelScope.launch { load() } }
    fun noticeShown() = _state.update { it.copy(notice = null) }

    private suspend fun load() {
        val r = read("group")
        _state.update {
            when (r.status) {
                BotStatus.OK -> it.copy(load = Load.READY, group = parse(r))
                "unknown_group", "bad_signature" -> it.copy(load = Load.NO_ACCESS)
                else -> if (it.load == Load.READY) it.copy(notice = Notice.OFFLINE) else it.copy(load = Load.OFFLINE)
            }
        }
    }

    private fun parse(o: JsonObject) = BotGroup.parse(o).copy(hidesIds = client.hidesIds(groupId))

    /** Reading twice does no harm: after a lost answer we simply ask again. */
    private suspend fun read(op: String, params: Map<String, JsonElement> = emptyMap()): JsonObject {
        val r = send(op, params)
        return if (r.status == BotStatus.REPLAY) send(op, params) else r
    }

    private suspend fun send(op: String, params: Map<String, JsonElement> = emptyMap()) = client.call(op, groupId, params, asAccount)

    /** Gets one or more lists for the screen that is open. */
    fun fetch(vararg ops: String) {
        viewModelScope.launch { ops.forEach { op -> fetchNow(op) } }
    }

    private suspend fun fetchNow(op: String) {
        val r = read(op)
        _state.update { if (r.status == BotStatus.OK) it.copy(data = it.data + (op to r)) else it.copy(notice = notice(r.status)) }
    }

    fun moreLog() {
        viewModelScope.launch {
            val have = _state.value.data["log"] ?: return@launch
            val last = (have.list("log").lastOrNull() as? JsonObject)?.long("id") ?: return@launch
            val r = read("log", mapOf("before" to JsonPrimitive(last)))
            if (r.status == BotStatus.OK) _state.update { it.copy(data = it.data + ("log" to JsonObject(r + ("log" to JsonArray(have.list("log") + r.list("log")))))) }
        }
    }

    /** Does something once and then reads [reload] again, so the screen shows what really happened. */
    fun perform(op: String, params: Map<String, JsonElement>, vararg reload: String) {
        viewModelScope.launch {
            writing.withLock {
                _state.update { it.copy(saving = true) }
                val r = send(op, params)
                val done = r.status == BotStatus.DONE || r.status == BotStatus.REPLAY
                _state.update { it.copy(group = if (done) it.group.saved(r) else it.group, saving = false, notice = if (done) Notice.DONE else notice(r.status)) }
                if (done) reload.forEach { fetchNow(it) }
            }
        }
    }

    fun memberAction(id: String, action: String, minutes: Int? = null) = perform("member.action", buildMap {
        put("action", JsonPrimitive(action)); put("target", JsonPrimitive(id)); minutes?.let { put("minutes", JsonPrimitive(it)) }
    }, *(if (action == "ban") arrayOf("members", "bans") else arrayOf("members")))

    /** Gives someone these rights, or takes all rights away when [perms] is empty. */
    fun setModerator(id: String, name: String, perms: List<String>) {
        val others = _state.value.group.moderators.filter { it.id != id }
        change("moderators", JsonArray((if (perms.isEmpty()) others else others + BotModerator(id, name, perms)).map { it.toJson() }))
    }

    fun applyTemplate(template: BotTemplate) {
        viewModelScope.launch {
            var changes = template.changes
            // A word filter without words does nothing: start with the bot's own list
            if (changes["wordFilter.enabled"] != null && _state.value.group.words("wordFilter.words").isEmpty()) {
                val w = read("words")
                if (w.status == BotStatus.OK) changes = changes + ("wordFilter.words" to JsonArray(w.list("words")))
            }
            change(changes)
        }
    }

    /** Takes over the settings of another group, except its people and whether the bot is on. */
    fun copyFrom(row: BotGroupRow) {
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            val r = client.call("group", row.id, asAccount = row.asAccount)
            _state.update { it.copy(saving = false, notice = if (r.status == BotStatus.OK) it.notice else notice(r.status)) }
            if (r.status == BotStatus.OK) change(BotSetup.copyable(BotGroup.parse(r), _state.value.group))
        }
    }

    fun change(path: String, value: JsonElement) = change(mapOf(path to value))

    fun change(changes: Map<String, JsonElement>) {
        viewModelScope.launch {
            writing.withLock {
                val before = _state.value.group
                _state.update { it.copy(group = before.with(changes), saving = true) }
                val result = save(before, changes)
                _state.update { it.copy(group = result.first, saving = false, notice = result.second ?: it.notice) }
                // No answer can also mean: saved, but we didn't hear it. Look as soon as we can.
                if (result.second == Notice.OFFLINE) read("group").let { r -> if (r.status == BotStatus.OK) _state.update { it.copy(group = parse(r)) } }
            }
        }
    }

    private suspend fun save(before: BotGroup, changes: Map<String, JsonElement>): Pair<BotGroup, Notice?> {
        var base = before
        repeat(3) {
            val r = send("settings.patch", mapOf("rev" to JsonPrimitive(base.rev), "changes" to JsonObject(changes)))
            when (r.status) {
                BotStatus.DONE -> return base.saved(r) to null
                BotStatus.CHANGED -> {
                    val now = base.saved(r)
                    // Someone else changed this very setting: show theirs. Another setting: ours can still be saved.
                    if (changes.keys.any { now[it] != before[it] }) return now to Notice.SAVED_BY_OTHER
                    base = now
                }
                BotStatus.REPLAY -> {
                    // The answer got lost, the change may have been saved: look instead of guessing
                    val g = read("group")
                    if (g.status != BotStatus.OK) return before to Notice.OFFLINE
                    base = parse(g)
                    if (changes.all { (k, v) -> base[k] == v }) return base to null
                }
                else -> return base to notice(r.status)
            }
        }
        return base to Notice.FAILED
    }

    private fun notice(status: String): Notice = when (status) {
        BotStatus.OFFLINE, "unavailable" -> Notice.OFFLINE
        "denied", "unknown_group" -> Notice.DENIED
        "not_admin" -> Notice.NOT_ADMIN
        "too_long" -> Notice.TOO_LONG
        "ratelimited" -> Notice.BUSY
        "no_rules" -> Notice.NO_RULES
        "protected" -> Notice.PROTECTED
        else -> Notice.FAILED
    }

    /** mute_group, unmute_group, sleep or wake. */
    fun groupAction(action: String) {
        viewModelScope.launch {
            writing.withLock {
                _state.update { it.copy(saving = true) }
                val r = send("group.action", mapOf("action" to JsonPrimitive(action)))
                val ok = r.status == BotStatus.DONE
                _state.update {
                    val g = if (!ok) it.group else when (action) {
                        "mute_group" -> it.group.copy(muted = true)
                        "unmute_group" -> it.group.copy(muted = false)
                        "sleep" -> it.group.copy(sleeping = true)
                        else -> it.group.copy(sleeping = false)
                    }
                    it.copy(group = g, saving = false, notice = if (ok || r.status == BotStatus.REPLAY) it.notice else notice(r.status))
                }
                if (r.status == BotStatus.REPLAY) load()
            }
        }
    }

    fun postRules() {
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            val r = send("post", mapOf("rules" to JsonPrimitive(true)))
            val done = r.status == BotStatus.DONE || r.status == BotStatus.REPLAY
            _state.update { it.copy(saving = false, notice = if (done) Notice.POSTED else notice(r.status)) }
        }
    }

    fun loadInbox() {
        viewModelScope.launch {
            val r = read("inbox")
            _state.update {
                if (r.status == BotStatus.OK) BotInboxItem.parseAll(r).let { items -> it.copy(inbox = items, group = it.group.copy(open = items.size)) }
                else it.copy(notice = notice(r.status))
            }
        }
    }

    fun inboxAction(item: BotInboxItem, action: String) {
        if (_state.value.busyItem != null) return
        _state.update { it.copy(busyItem = item.id) }
        viewModelScope.launch {
            val r = send("inbox.action", mapOf("item" to JsonPrimitive(item.id), "action" to JsonPrimitive(action)))
            // not_found: another admin was first
            val gone = r.status in setOf(BotStatus.DONE, BotStatus.REPLAY, "not_found")
            _state.update {
                val left = if (gone) it.inbox?.filterNot { i -> i.id == item.id } else it.inbox
                it.copy(busyItem = null, inbox = left, group = if (gone) it.group.copy(open = left?.size ?: 0) else it.group, notice = if (gone) it.notice else notice(r.status))
            }
        }
    }

    companion object {
        const val EXTRA_GROUP = "group"
        const val EXTRA_ACCOUNT = "asAccount"
    }
}
