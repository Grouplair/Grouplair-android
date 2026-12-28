package org.thoughtcrime.securesms.preferences.compose

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import network.loki.messenger.R
import org.thoughtcrime.securesms.ui.CategoryCell
import org.thoughtcrime.securesms.ui.GetString
import org.thoughtcrime.securesms.ui.IconActionRowItem
import org.thoughtcrime.securesms.ui.SwitchActionRowItem
import org.thoughtcrime.securesms.ui.components.annotatedStringResource
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationsPreferenceScreen(
    viewModel: ChatsPreferenceViewModel,
    onBlockedContactsClicked: () -> Unit,
    onBackPressed: () -> Unit,
    onStorageClicked: () -> Unit = {},
) {

    val uiState = viewModel.uiState.collectAsState().value
    ConversationsPreference(
        uiState = uiState,
        sendCommand = viewModel::onCommand,
        onBlockedContactsClicked = onBlockedContactsClicked,
        onBackPressed = onBackPressed,
        onStorageClicked = onStorageClicked,
    )
}

@Composable
private fun ConversationsPreference(
    uiState: ChatsPreferenceViewModel.UIState,
    sendCommand: (commands: ChatsPreferenceViewModel.Commands) -> Unit,
    onBlockedContactsClicked: () -> Unit,
    onBackPressed: () -> Unit,
    onStorageClicked: () -> Unit = {},
) {

    BasePreferenceScreens(
        onBack = onBackPressed,
        title = GetString(R.string.sessionConversations).string()
    ) {
        item {
            CategoryCell(
                modifier = Modifier,
                title = GetString(R.string.conversationsMessageTrimming).string()
            ) {
                SwitchActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.conversationsMessageTrimmingTrimCommunities),
                    subtitle = annotatedStringResource(R.string.conversationsMessageTrimmingTrimCommunitiesDescription),
                    subtitleStyle = LocalType.current.large,
                    checked = uiState.trimThreads,
                    qaTag = R.string.qa_preferences_trim_threads,
                    switchQaTag = R.string.qa_preferences_trim_threads_toggle,
                    onCheckedChange = { isEnabled ->
                        sendCommand(
                            ChatsPreferenceViewModel.Commands.ToggleTrimThreads(
                                isEnabled
                            )
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.height(LocalDimensions.current.smallSpacing))
        }

        // Sucsession: automatic media download + storage
        item {
            CategoryCell(
                modifier = Modifier,
                title = GetString(R.string.sucsession_media_category).string()
            ) {
                androidx.compose.foundation.layout.Column {

                SwitchActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.sucsession_auto_download),
                    subtitle = annotatedStringResource(R.string.sucsession_auto_download_desc),
                    subtitleStyle = LocalType.current.large,
                    checked = uiState.autoDownload,
                    qaTag = R.string.qa_sucsession_auto_download,
                    switchQaTag = R.string.qa_sucsession_auto_download_toggle,
                    onCheckedChange = { sendCommand(ChatsPreferenceViewModel.Commands.ToggleAutoDownload(it)) }
                )
                SwitchActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.sucsession_auto_download_groups),
                    subtitle = annotatedStringResource(R.string.sucsession_auto_download_groups_desc),
                    subtitleStyle = LocalType.current.large,
                    checked = uiState.autoDownloadGroups,
                    enabled = uiState.autoDownload,
                    qaTag = R.string.qa_sucsession_auto_download_groups,
                    switchQaTag = R.string.qa_sucsession_auto_download_groups_toggle,
                    onCheckedChange = { sendCommand(ChatsPreferenceViewModel.Commands.ToggleAutoDownloadGroups(it)) }
                )
                SwitchActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.sucsession_auto_download_requests),
                    subtitle = annotatedStringResource(R.string.sucsession_auto_download_requests_desc),
                    subtitleStyle = LocalType.current.large,
                    checked = uiState.autoDownloadRequests,
                    enabled = uiState.autoDownload,
                    qaTag = R.string.qa_sucsession_generic,
                    switchQaTag = R.string.qa_sucsession_generic_toggle,
                    onCheckedChange = { sendCommand(ChatsPreferenceViewModel.Commands.ToggleAutoDownloadRequests(it)) }
                )
                var pickNetwork by remember { mutableStateOf(false) }
                IconActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.grouplair_download_network),
                    subtitle = annotatedStringResource(
                        if (uiState.lowOnSpace) R.string.grouplair_download_low_space else uiState.networkMode.label
                    ),
                    subtitleStyle = LocalType.current.large,
                    icon = R.drawable.ic_chevron_right,
                    iconSize = LocalDimensions.current.iconSmall,
                    qaTag = R.string.qa_sucsession_generic,
                    onClick = { pickNetwork = true }
                )
                if (pickNetwork) {
                    org.thoughtcrime.securesms.ui.dialog.AlertDialog(
                        onDismissRequest = { pickNetwork = false },
                        title = androidx.compose.ui.res.stringResource(R.string.grouplair_download_network),
                        text = androidx.compose.ui.res.stringResource(R.string.grouplair_download_network_desc),
                        content = {
                            org.thoughtcrime.securesms.media.download.NetworkMode.entries.forEach { mode ->
                                org.thoughtcrime.securesms.ui.components.DialogTitledRadioButton(
                                    option = org.thoughtcrime.securesms.ui.RadioOption(
                                        value = mode,
                                        title = org.thoughtcrime.securesms.ui.GetString(mode.label),
                                        selected = mode == uiState.networkMode,
                                    )
                                ) {
                                    sendCommand(ChatsPreferenceViewModel.Commands.SetNetworkMode(mode))
                                    pickNetwork = false
                                }
                            }
                        },
                    )
                }
                IconActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.sucsession_storage_usage),
                    subtitle = annotatedStringResource(R.string.sucsession_storage_usage_desc),
                    subtitleStyle = LocalType.current.large,
                    icon = R.drawable.ic_chevron_right,
                    iconSize = LocalDimensions.current.iconSmall,
                    qaTag = R.string.qa_sucsession_storage,
                    onClick = onStorageClicked
                )
                }
            }

            Spacer(modifier = Modifier.height(LocalDimensions.current.smallSpacing))
        }

        // Sucsession: message request options
        item {
            var editReply by remember { mutableStateOf(false) }
            CategoryCell(
                modifier = Modifier,
                title = GetString(R.string.sucsession_requests_category).string()
            ) {
                androidx.compose.foundation.layout.Column {

                SwitchActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.sucsession_auto_accept),
                    subtitle = annotatedStringResource(R.string.sucsession_auto_accept_desc),
                    subtitleStyle = LocalType.current.large,
                    checked = uiState.autoAccept,
                    qaTag = R.string.qa_sucsession_generic,
                    switchQaTag = R.string.qa_sucsession_generic_toggle,
                    onCheckedChange = { sendCommand(ChatsPreferenceViewModel.Commands.ToggleAutoAccept(it)) }
                )
                SwitchActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.sucsession_auto_accept_groups),
                    subtitle = annotatedStringResource(R.string.sucsession_auto_accept_groups_desc),
                    subtitleStyle = LocalType.current.large,
                    checked = uiState.autoAcceptGroups,
                    qaTag = R.string.qa_sucsession_generic,
                    switchQaTag = R.string.qa_sucsession_generic_toggle,
                    onCheckedChange = { sendCommand(ChatsPreferenceViewModel.Commands.ToggleAutoAcceptGroups(it)) }
                )
                IconActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.sucsession_auto_reply),
                    subtitle = if (uiState.autoReplyText.isBlank())
                        annotatedStringResource(R.string.sucsession_auto_reply_desc_off)
                    else androidx.compose.ui.text.AnnotatedString("\u201C" + uiState.autoReplyText + "\u201D"),
                    subtitleStyle = LocalType.current.large,
                    icon = R.drawable.ic_chevron_right,
                    iconSize = LocalDimensions.current.iconSmall,
                    qaTag = R.string.qa_sucsession_generic,
                    onClick = { editReply = true }
                )
                SwitchActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.sucsession_send_media_early),
                    subtitle = annotatedStringResource(R.string.sucsession_send_media_early_desc),
                    subtitleStyle = LocalType.current.large,
                    checked = uiState.sendMediaEarly,
                    qaTag = R.string.qa_sucsession_generic,
                    switchQaTag = R.string.qa_sucsession_generic_toggle,
                    onCheckedChange = { sendCommand(ChatsPreferenceViewModel.Commands.ToggleSendMediaEarly(it)) }
                )
                }
            }
            if (editReply) {
                var text by remember { mutableStateOf(uiState.autoReplyText) }
                org.thoughtcrime.securesms.ui.dialog.AlertDialog(
                    onDismissRequest = { editReply = false },
                    title = GetString(R.string.sucsession_auto_reply).string(),
                    buttons = listOf(
                        org.thoughtcrime.securesms.ui.dialog.DialogButtonData(
                            text = GetString(R.string.sucsession_save),
                            onClick = { sendCommand(ChatsPreferenceViewModel.Commands.SetAutoReply(text)) }
                        ),
                        org.thoughtcrime.securesms.ui.dialog.DialogButtonData(GetString(R.string.sucsession_cancel))
                    )
                ) {
                    org.thoughtcrime.securesms.ui.components.SessionOutlinedTextField(
                        text = text,
                        onChange = { text = it.take(500) },
                        placeholder = GetString(R.string.sucsession_auto_reply_hint).string(),
                        minLines = 2,
                        showClear = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(LocalDimensions.current.smallSpacing))
        }

        item {
            CategoryCell(
                modifier = Modifier,
                title = GetString(R.string.conversationsSendWithEnterKey).string()
            ) {
                SwitchActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.conversationsSendWithEnterKey),
                    subtitle = annotatedStringResource(R.string.conversationsSendWithEnterKeyDescription),
                    subtitleStyle = LocalType.current.large,
                    checked = uiState.sendWithEnter,
                    qaTag = R.string.qa_preferences_send_with_enter,
                    switchQaTag = R.string.qa_preferences_send_with_enter_toggle,
                    onCheckedChange = { isEnabled ->
                        sendCommand(
                            ChatsPreferenceViewModel.Commands.ToggleSendWithEnter(
                                isEnabled
                            )
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.height(LocalDimensions.current.smallSpacing))
        }

        item {
            CategoryCell(
                modifier = Modifier,
                title = GetString(R.string.conversationsAudioMessages).string()
            ) {
                SwitchActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.conversationsAutoplayAudioMessage),
                    subtitle = annotatedStringResource(R.string.conversationsAutoplayAudioMessageDescription),
                    subtitleStyle = LocalType.current.large,
                    checked = uiState.autoplayAudioMessage,
                    qaTag = R.string.qa_preferences_autoplay_audio,
                    switchQaTag = R.string.qa_preferences_autoplay_audio_toggle,
                    onCheckedChange = { isEnabled ->
                        sendCommand(
                            ChatsPreferenceViewModel.Commands.ToggleAutoplayAudioMessages(
                                isEnabled
                            )
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.height(LocalDimensions.current.smallSpacing))
        }

        item {
            CategoryCell(
                modifier = Modifier,
                title = GetString(R.string.conversationsBlockedContacts).string()
            ) {
                IconActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.conversationsBlockedContacts),
                    subtitle = annotatedStringResource(R.string.blockedContactsManageDescription),
                    subtitleStyle = LocalType.current.large,
                    icon = R.drawable.ic_chevron_right,
                    iconSize = LocalDimensions.current.iconSmall,
                    qaTag = R.string.qa_preferences_option_blocked_contacts,
                    onClick = onBlockedContactsClicked
                )
            }
        }
    }
}


@Preview
@Composable
private fun PreviewChatPreferenceScreen() {
    ConversationsPreference(
        uiState = ChatsPreferenceViewModel.UIState(
            trimThreads = false,
            sendWithEnter = true,
            autoplayAudioMessage = true
        ),
        sendCommand = {},
        onBlockedContactsClicked = {},
        onBackPressed = {}
    )
}
