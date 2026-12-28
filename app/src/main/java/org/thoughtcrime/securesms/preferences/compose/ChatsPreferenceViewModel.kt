package org.thoughtcrime.securesms.preferences.compose

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.session.libsession.utilities.TextSecurePreferences
import org.session.libsession.utilities.observeBooleanKey
import org.thoughtcrime.securesms.media.download.AutoDownloadSettings
import javax.inject.Inject

@HiltViewModel
class ChatsPreferenceViewModel @Inject constructor(
    var prefs: TextSecurePreferences,
    private val autoDownloadSettings: AutoDownloadSettings,
    private val autoDownloadGate: org.thoughtcrime.securesms.media.download.AutoDownloadGate,
    private val requestSettings: org.thoughtcrime.securesms.messagerequests.RequestSettings,
) : ViewModel() {

    val uiState: StateFlow<UIState> =
        combine(
            prefs.observeBooleanKey(TextSecurePreferences.THREAD_TRIM_ENABLED, default = false),
            prefs.observeBooleanKey(TextSecurePreferences.SEND_WITH_ENTER, default = false),
            prefs.observeBooleanKey(TextSecurePreferences.AUTOPLAY_AUDIO_MESSAGES, default = false),
            combine(autoDownloadSettings.changes, requestSettings.changes) { a, b -> a + b },
        ) { trim, enter, autoplay, _ ->
            UIState(
                trimThreads = trim,
                sendWithEnter = enter,
                autoplayAudioMessage = autoplay,
                autoDownload = autoDownloadSettings.globalEnabled,
                autoDownloadGroups = autoDownloadSettings.groupsEnabled,
                autoDownloadRequests = autoDownloadSettings.requestsEnabled,
                networkMode = autoDownloadSettings.networkMode,
                lowOnSpace = autoDownloadGate.isLowOnSpace(),
                autoAccept = requestSettings.autoAcceptContacts,
                autoAcceptGroups = requestSettings.autoAcceptGroups,
                autoReplyText = requestSettings.autoReplyText,
                sendMediaEarly = requestSettings.sendMediaBeforeAccepted,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UIState(
                trimThreads = prefs.isThreadLengthTrimmingEnabled(),
                sendWithEnter = prefs.isSendWithEnterEnabled(),
                autoplayAudioMessage = prefs.isAutoplayAudioMessagesEnabled(),
                autoDownload = autoDownloadSettings.globalEnabled,
                autoDownloadGroups = autoDownloadSettings.groupsEnabled,
                autoDownloadRequests = autoDownloadSettings.requestsEnabled,
                networkMode = autoDownloadSettings.networkMode,
                lowOnSpace = autoDownloadGate.isLowOnSpace(),
                autoAccept = requestSettings.autoAcceptContacts,
                autoAcceptGroups = requestSettings.autoAcceptGroups,
                autoReplyText = requestSettings.autoReplyText,
                sendMediaEarly = requestSettings.sendMediaBeforeAccepted,
            )
        )

    fun onCommand(command: Commands) {
        when (command) {
            is Commands.ToggleTrimThreads -> prefs.setThreadLengthTrimmingEnabled(command.isEnabled)
            is Commands.ToggleSendWithEnter -> prefs.setSendWithEnterEnabled(command.isEnabled)
            is Commands.ToggleAutoplayAudioMessages -> prefs.setAutoplayAudioMessages(command.isEnabled)
            is Commands.ToggleAutoDownload -> autoDownloadSettings.globalEnabled = command.isEnabled
            is Commands.ToggleAutoDownloadGroups -> autoDownloadSettings.groupsEnabled = command.isEnabled
            is Commands.ToggleAutoDownloadRequests -> autoDownloadSettings.requestsEnabled = command.isEnabled
            is Commands.SetNetworkMode -> autoDownloadSettings.networkMode = command.mode
            is Commands.ToggleAutoAccept -> requestSettings.autoAcceptContacts = command.isEnabled
            is Commands.ToggleAutoAcceptGroups -> requestSettings.autoAcceptGroups = command.isEnabled
            is Commands.SetAutoReply -> requestSettings.autoReplyText = command.text.trim()
            is Commands.ToggleSendMediaEarly -> requestSettings.sendMediaBeforeAccepted = command.isEnabled
        }
    }

    sealed interface Commands {
        data class ToggleTrimThreads(val isEnabled: Boolean) : Commands
        data class ToggleSendWithEnter(val isEnabled: Boolean) : Commands
        data class ToggleAutoplayAudioMessages(val isEnabled: Boolean) : Commands
        data class ToggleAutoDownload(val isEnabled: Boolean) : Commands
        data class ToggleAutoDownloadGroups(val isEnabled: Boolean) : Commands
        data class ToggleAutoDownloadRequests(val isEnabled: Boolean) : Commands
        data class SetNetworkMode(val mode: org.thoughtcrime.securesms.media.download.NetworkMode) : Commands
        data class ToggleAutoAccept(val isEnabled: Boolean) : Commands
        data class ToggleAutoAcceptGroups(val isEnabled: Boolean) : Commands
        data class SetAutoReply(val text: String) : Commands
        data class ToggleSendMediaEarly(val isEnabled: Boolean) : Commands
    }

    data class UIState(
        val trimThreads: Boolean = false,
        val sendWithEnter: Boolean = false,
        val autoplayAudioMessage: Boolean = false,
        val autoDownload: Boolean = true,
        val autoDownloadGroups: Boolean = true,
        val autoDownloadRequests: Boolean = false,
        val networkMode: org.thoughtcrime.securesms.media.download.NetworkMode = org.thoughtcrime.securesms.media.download.NetworkMode.GROUPS_ON_WIFI,
        val lowOnSpace: Boolean = false,
        val autoAccept: Boolean = false,
        val autoAcceptGroups: Boolean = false,
        val autoReplyText: String = "",
        val sendMediaEarly: Boolean = true,
    )
}