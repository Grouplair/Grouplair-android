package org.thoughtcrime.securesms.grouplair

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.session.libsession.utilities.ConfigFactoryProtocol
import org.session.libsession.utilities.withUserConfigs
import org.session.libsignal.utilities.AccountId
import org.session.libsignal.utilities.Log
import javax.inject.Inject

/** Join sheet for grouplair://join/<CODE>: shows which group it is, joins after one tap, then opens the chat. */
@HiltViewModel
class JoinGroupViewModel(
    private val find: suspend (code: String) -> GrouplairGroup,
    private val joinByCode: suspend (code: String, selfName: String) -> GrouplairProtocol.Reply?,
    private val joinedGroups: () -> Flow<Map<String, AccountId>>,
    private val joinedNow: () -> Map<String, AccountId>,
    accountName: () -> String,
    private val io: CoroutineDispatcher,
) : ViewModel() {
    @Inject constructor(repository: GrouplairSearchRepository, join: ProtectedJoin, joined: JoinedGroups, configs: ConfigFactoryProtocol) : this(
        find = repository::group,
        joinByCode = { code, name -> join.join(code, selfName = name) },
        joinedGroups = joined::changes,
        joinedNow = joined::now,
        accountName = { configs.withUserConfigs { it.userProfile.getName().orEmpty() } },
        io = Dispatchers.Default,
    )

    data class UiState(
        val code: String? = null,
        val loading: Boolean = true,
        /** null = not in the public list, or it could not be looked up; joining still works. */
        val group: GrouplairGroup? = null,
        val busy: Boolean = false,
        val answered: Boolean = false,
        val status: String? = null,
        val retryAfter: Long = 0,
        val replyName: String = "",
        val joined: Map<String, AccountId> = emptyMap(),
        val accountName: String = "",
        val selfName: String = "",
    ) {
        val name: String get() = group?.name ?: replyName
        /** The chat, once this phone has it. */
        val chat: AccountId? get() = group?.gid?.takeIf { it.isNotEmpty() }?.let(joined::get)
        val finished: Boolean get() = chat != null || answered && JoinResultText.isDone(status)
        /** Only groups that hide IDs use a separate name; for an unknown group we can't tell. */
        val canPickName: Boolean get() = group == null || group.hidesIds
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    init {
        viewModelScope.launch(io) {
            val name = runCatching(accountName).getOrDefault("")
            _state.update { it.copy(accountName = name) }
        }
        viewModelScope.launch { joinedGroups().flowOn(io).collect { g -> _state.update { it.copy(joined = g) } } }
    }

    fun open(code: String?) {
        if (_state.value.code == code && code != null) return
        _state.update { UiState(code = code, loading = code != null, joined = it.joined, accountName = it.accountName) }
        if (code == null) return
        viewModelScope.launch {
            val group = try {
                find(code)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w("JoinGroup", "group not found: ${e.javaClass.simpleName}")
                null
            }
            _state.update { if (it.code == code) it.copy(loading = false, group = group) else it }
        }
    }

    fun onSelfName(text: String) = _state.update { it.copy(selfName = text.take(CreateGroupForm.MAX_NAME)) }

    /** The change signal doesn't always come (seen 2026-12-28), so look for the chat ourselves for a while. */
    private suspend fun watchForChat(code: String) {
        repeat(WATCH_SECONDS) {
            val s = _state.value
            if (s.code != code || s.chat != null || s.group == null) return
            val now = withContext(io) { runCatching(joinedNow).getOrNull() }
            if (now != null) _state.update { it.copy(joined = now) }
            delay(1_000)
        }
    }

    fun join() {
        val s = _state.value
        val code = s.code ?: return
        if (s.busy || s.finished) return
        _state.update { it.copy(busy = true, answered = false) }
        viewModelScope.launch {
            // Alongside: the chat is often here well before the bot's last answer has been handled
            val watch = launch { watchForChat(code) }
            val reply = joinByCode(code, s.selfName)
            _state.update {
                if (it.code != code) it
                else it.copy(busy = false, answered = true, status = reply?.status, replyName = reply?.name.orEmpty(), retryAfter = reply?.retryAfter ?: 0)
            }
            watch.cancel()
            if (reply != null && JoinResultText.isDone(reply.status)) watchForChat(code)
        }
    }

    private companion object { const val WATCH_SECONDS = 120 }
}
