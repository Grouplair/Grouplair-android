package org.thoughtcrime.securesms.grouplair

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class JoinByCodeViewModel @Inject constructor(
    private val channel: ProtectedJoin,
) : ViewModel() {

    data class UiState(
        val input: String = "",
        val busy: Boolean = false,
        val resultStatus: String? = null,
        val hasResult: Boolean = false,
        val groupName: String = "",
        /** Seconds to wait before the next join. */
        val retryAfter: Long = 0,
        /** Our name inside a protected group; empty = the account name. */
        val selfName: String = "",
    ) {
        val code: String? get() = GrouplairProtocol.normalizeCode(input)
        val done: Boolean get() = hasResult && JoinResultText.isDone(resultStatus)
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun onInput(text: String) {
        _state.value = _state.value.copy(input = text.uppercase().take(9), hasResult = false)
    }

    fun onSelfName(text: String) {
        _state.value = _state.value.copy(selfName = text.take(CreateGroupForm.MAX_NAME))
    }

    fun join() {
        val code = _state.value.code ?: return
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true, hasResult = false)
        viewModelScope.launch {
            val reply = channel.join(code, selfName = _state.value.selfName)
            _state.value = _state.value.copy(
                busy = false, hasResult = true, resultStatus = reply?.status, groupName = reply?.name.orEmpty(),
                retryAfter = reply?.retryAfter ?: 0
            )
        }
    }
}
