package org.thoughtcrime.securesms.grouplair

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.session.libsignal.utilities.Log
import javax.inject.Inject

@HiltViewModel
class FindGroupsViewModel @Inject constructor(
    private val repository: GrouplairSearchRepository,
    private val channel: GrouplairBotChannel,
    private val protectedJoin: ProtectedJoin,
    private val prefs: org.thoughtcrime.securesms.preferences.PreferenceStorage,
    private val joinedGroups: JoinedGroups,
) : ViewModel() {

    /** Join state of one listing: null = not tried, "" = busy, else the bot status ("timeout" when no answer). */
    data class UiState(
        val query: String = "",
        val categories: List<GrouplairCategory> = emptyList(),
        val categoryId: Int? = null,
        val items: List<GrouplairGroup> = emptyList(),
        val page: Int = 0,
        val more: Boolean = false,
        val loading: Boolean = false,
        val failed: Boolean = false,
        val joins: Map<Int, String> = emptyMap(),
        /** Listing hash -> group, for the groups we are in. */
        val joined: Map<String, org.session.libsignal.utilities.AccountId> = emptyMap(),
        /** Seconds to wait before the next join, from the last answer. */
        val retryAfter: Long = 0,
        val showAdult: Boolean = false,
        /** Report state per listing: "" = sending, else the bot status ("timeout" when no answer). */
        val reports: Map<Int, String> = emptyMap(),
    ) {
        val visibleItems: List<GrouplairGroup> get() = AdultFilter.groups(items, showAdult)
        val visibleCategories: List<GrouplairCategory> get() = AdultFilter.categories(categories, showAdult)
    }

    private val _state = MutableStateFlow(UiState(showAdult = prefs[AdultFilter.SHOW_ADULT]))
    val state: StateFlow<UiState> = _state
    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            runCatching { repository.categories() }
                .onSuccess { cats -> _state.update { it.copy(categories = cats) } }
                .onFailure { Log.w(TAG, "categories failed", it) }
        }
        search(debounce = false)
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            joinedGroups.changes().collect { g -> _state.update { it.copy(joined = g) } }
        }
    }

    /** Back on this screen: groups may have been joined or left elsewhere. */
    fun refreshJoined() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) { val g = joinedGroups.now(); _state.update { it.copy(joined = g) } }
    }

    fun onQuery(text: String) {
        _state.update { it.copy(query = text.take(64)) }
        search(debounce = true)
    }

    fun onCategory(id: Int?) {
        _state.update { it.copy(categoryId = if (it.categoryId == id) null else id) }
        search(debounce = false)
    }

    fun retry() = search(debounce = false)

    fun onShowAdult(show: Boolean) {
        prefs[AdultFilter.SHOW_ADULT] = show
        _state.update {
            it.copy(showAdult = show,
                categoryId = it.categoryId.takeIf { id -> show || it.categories.none { c -> c.id == id && c.nsfw != 0 } })
        }
        search(debounce = false)
    }

    fun loadMore() {
        val s = _state.value
        if (s.loading || !s.more) return
        searchJob = viewModelScope.launch { load(page = s.page + 1, append = true) }
    }

    private fun search(debounce: Boolean) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (debounce) delay(400)
            load(page = 0, append = false)
        }
    }

    /** Runs inside [searchJob], so a newer search cancels it: an old, slow answer can't replace the new results. */
    private suspend fun load(page: Int, append: Boolean) {
        val s = _state.value
        _state.update { it.copy(loading = true, failed = false) }
        val r = try {
            repository.search(s.query.trim(), s.categoryId, page)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "search failed", e)
            _state.update { it.copy(loading = false, failed = true) }
            return
        }
        _state.update { it.copy(loading = false, page = r.page, more = r.more, items = if (append) it.items + r.items else r.items) }
        // A page with only hidden 18+ groups looks empty: get the next one (a few at most)
        if (r.more && AdultFilter.groups(r.items, _state.value.showAdult).isEmpty() && page < MAX_AUTO_PAGES) load(page + 1, append = true)
    }

    fun join(group: GrouplairGroup) {
        if (_state.value.joins[group.id] == "") return
        _state.update { it.copy(joins = it.joins + (group.id to "")) }
        viewModelScope.launch {
            val reply = protectedJoin.join(group.joinCode)
            _state.update { it.copy(joins = it.joins + (group.id to (reply?.status ?: "timeout")), retryAfter = reply?.retryAfter ?: 0) }
            refreshJoined()
        }
    }

    fun report(group: GrouplairGroup, reason: String, details: String) {
        if (_state.value.reports[group.id] == "") return
        _state.update { it.copy(reports = it.reports + (group.id to "")) }
        viewModelScope.launch {
            val status = channel.report(group.id, reason, details.trim().take(1000))?.status ?: "timeout"
            _state.update { it.copy(reports = it.reports + (group.id to status)) }
        }
    }

    companion object {
        private const val TAG = "FindGroups"
        private const val MAX_AUTO_PAGES = 4
    }
}
