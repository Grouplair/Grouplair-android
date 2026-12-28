package org.thoughtcrime.securesms.media.storage

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.work.WorkInfo
import androidx.work.WorkManager
import org.session.libsession.database.StorageProtocol
import org.session.libsession.utilities.recipients.displayName
import javax.inject.Inject

@HiltViewModel
class StorageViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: MediaStorageRepository,
    private val storage: StorageProtocol,
) : ViewModel() {

    data class Row(val threadId: Long, val name: String, val bytes: Long, val count: Int)

    data class UiState(
        val loading: Boolean = true,
        val totalBytes: Long = 0,
        val rows: List<Row> = emptyList(),
        val keepMedia: KeepMediaPeriod = KeepMediaPeriod.DEFAULT,
        val busy: Boolean = false,
        val lastFreedBytes: Long? = null,
    )

    private val _state = MutableStateFlow(UiState(keepMedia = MediaCleanupWorker.keepMediaPeriod(context)))
    val state: StateFlow<UiState> = _state

    init {
        refresh()
        // Follow background clears: show "busy" while running, refresh + report when done.
        viewModelScope.launch {
            WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(MediaClearWorker.WORK_NAME).collect { infos ->
                val running = infos.any { !it.state.isFinished }
                val freed = infos.filter { it.state == WorkInfo.State.SUCCEEDED }
                    .sumOf { it.outputData.getLong(MediaClearWorker.KEY_FREED_BYTES, 0) }
                val wasBusy = _state.value.busy
                _state.value = _state.value.copy(
                    busy = running,
                    lastFreedBytes = if (!running && infos.isNotEmpty()) freed else _state.value.lastFreedBytes
                )
                if (wasBusy && !running) refresh()
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val usage = repository.usage()
            val rows = withContext(Dispatchers.IO) {
                usage.map { u ->
                    val name = storage.getRecipientForThread(u.threadId)?.displayName() ?: "#${u.threadId}"
                    Row(u.threadId, name, u.bytes, u.count)
                }
            }
            _state.value = _state.value.copy(loading = false, rows = rows, totalBytes = rows.sumOf { it.bytes })
        }
    }

    fun setKeepMedia(period: KeepMediaPeriod) {
        MediaCleanupWorker.setKeepMediaPeriod(context, period)
        _state.value = _state.value.copy(keepMedia = period)
    }

    fun clearAll() = MediaClearWorker.enqueue(context, threadId = null)

    fun clearThread(threadId: Long) = MediaClearWorker.enqueue(context, threadId)
}
