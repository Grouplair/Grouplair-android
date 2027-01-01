package org.thoughtcrime.securesms.preferences.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import network.loki.messenger.R
import org.thoughtcrime.securesms.ui.CategoryCell
import org.thoughtcrime.securesms.ui.Divider
import org.thoughtcrime.securesms.ui.GetString
import org.thoughtcrime.securesms.ui.IconActionRowItem
import org.thoughtcrime.securesms.ui.ItemButton
import org.thoughtcrime.securesms.ui.SwitchActionRowItem
import org.thoughtcrime.securesms.ui.components.annotatedStringResource
import org.thoughtcrime.securesms.ui.qaTag
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType

/** Settings > Message requests: the list and everything about requests */
@Composable
fun RequestsPreferenceScreen(
    viewModel: ChatsPreferenceViewModel,
    privacyViewModel: PrivacySettingsPreferenceViewModel, // has the community requests setting
    onViewRequests: () -> Unit,
    onBackPressed: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val sendCommand = viewModel::onCommand
    val privacyState by privacyViewModel.uiState.collectAsState()

    BasePreferenceScreens(onBack = onBackPressed, title = stringResource(R.string.sessionMessageRequests)) {
        item {
            CategoryCell {
                Column {
                ItemButton(
                    text = annotatedStringResource(R.string.grouplair_requests_view),
                    iconRes = R.drawable.ic_message_square_warning,
                    modifier = Modifier.qaTag(R.string.AccessibilityId_sessionMessageRequests),
                    onClick = onViewRequests
                )
                }
            }

            Spacer(modifier = Modifier.height(LocalDimensions.current.smallSpacing))
        }

        item {
            var editReply by remember { mutableStateOf(false) }
            CategoryCell(title = stringResource(R.string.grouplair_requests_automatic)) {
                Column {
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
                Divider()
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
                Divider()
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
            CategoryCell(title = stringResource(R.string.grouplair_requests_allow)) {
                Column {
                SwitchActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.messageRequestsCommunities),
                    subtitle = annotatedStringResource(R.string.messageRequestsCommunitiesDescription),
                    subtitleStyle = LocalType.current.large,
                    checked = privacyState.allowCommunityMessageRequests,
                    qaTag = R.string.qa_preferences_message_requests,
                    switchQaTag = R.string.qa_preferences_message_requests_toggle,
                    onCheckedChange = { privacyViewModel.onCommand(PrivacySettingsPreferenceViewModel.Commands.ToggleCommunityRequests) }
                )
                Divider()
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
                Divider()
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

            Spacer(modifier = Modifier.height(LocalDimensions.current.smallSpacing))
        }
    }
}
