package org.thoughtcrime.securesms.preferences.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import network.loki.messenger.R
import org.thoughtcrime.securesms.ui.CategoryCell
import org.thoughtcrime.securesms.ui.Divider
import org.thoughtcrime.securesms.ui.SwitchActionRowItem
import org.thoughtcrime.securesms.ui.components.annotatedStringResource
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType

/** Settings > Chats */
@Composable
fun ChatsPreferenceScreen(
    viewModel: ChatsPreferenceViewModel,
    onBackPressed: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val sendCommand = viewModel::onCommand

    BasePreferenceScreens(onBack = onBackPressed, title = stringResource(R.string.grouplair_settings_chats)) {
        item {
            CategoryCell {
                Column {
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
                Divider()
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
                Divider()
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
            }

            Spacer(modifier = Modifier.height(LocalDimensions.current.smallSpacing))
        }
    }
}
