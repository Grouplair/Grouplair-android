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
import org.thoughtcrime.securesms.ui.IconActionRowItem
import org.thoughtcrime.securesms.ui.SwitchActionRowItem
import org.thoughtcrime.securesms.ui.components.annotatedStringResource
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType

/** Settings > Media & storage: automatic downloads and storage usage */
@Composable
fun MediaStoragePreferenceScreen(
    viewModel: ChatsPreferenceViewModel,
    onStorageClicked: () -> Unit,
    onBackPressed: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val sendCommand = viewModel::onCommand

    BasePreferenceScreens(onBack = onBackPressed, title = stringResource(R.string.grouplair_settings_media)) {
        item {
            var pickNetwork by remember { mutableStateOf(false) }
            CategoryCell(title = stringResource(R.string.grouplair_media_downloads)) {
                Column {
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
                Divider()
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
                Divider()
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
                }
            }

            Spacer(modifier = Modifier.height(LocalDimensions.current.smallSpacing))
        }

        item {
            CategoryCell(title = stringResource(R.string.grouplair_media_storage)) {
                Column {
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
    }
}
