package org.thoughtcrime.securesms.preferences.compose

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import org.session.libsession.utilities.Phrase
import network.loki.messenger.BuildConfig
import network.loki.messenger.R
import org.session.libsession.utilities.NonTranslatableStringConstants.SESSION_FOUNDATION
import org.session.libsession.network.model.PathStatus
import org.thoughtcrime.securesms.home.PathActivity
import org.thoughtcrime.securesms.permissions.Permissions
import org.thoughtcrime.securesms.preferences.BlockedContactsActivity
import org.thoughtcrime.securesms.preferences.NotificationSettingsActivity
import org.thoughtcrime.securesms.preferences.compose.PrivacySettingsPreferenceViewModel.Commands.*
import org.thoughtcrime.securesms.preferences.compose.PrivacySettingsPreferenceViewModel.PrivacySettingsPreferenceEvent.*
import org.thoughtcrime.securesms.service.KeyCachingService
import org.thoughtcrime.securesms.ui.dialog.AlertDialog
import org.thoughtcrime.securesms.preferences.appearance.AppDisguiseSettingsActivity
import org.thoughtcrime.securesms.ui.ActionRowItem
import org.thoughtcrime.securesms.ui.CategoryCell
import org.thoughtcrime.securesms.ui.Divider
import org.thoughtcrime.securesms.ui.IconActionRowItem
import org.thoughtcrime.securesms.ui.PathDot
import org.thoughtcrime.securesms.ui.dialog.DialogButtonData
import org.thoughtcrime.securesms.ui.GetString
import org.thoughtcrime.securesms.ui.SwitchActionRowItem
import org.thoughtcrime.securesms.ui.components.TypingIndicator
import org.thoughtcrime.securesms.ui.components.annotatedStringResource
import org.thoughtcrime.securesms.ui.findActivity
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType
import org.thoughtcrime.securesms.ui.theme.primaryGreen
import org.thoughtcrime.securesms.util.IntentUtils

@Composable
fun PrivacySettingsPreferenceScreen(
    viewModel: PrivacySettingsPreferenceViewModel,
    onBackPressed: () -> Unit
) {

    val context = LocalContext.current
    val listState = rememberLazyListState()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshKeyguardSecure()
        viewModel.checkScrollActions()
    }

    LaunchedEffect(Unit) {
        viewModel.uiEvents.collect { event ->
            when (event) {
                is OpenSystemNotificationSettings -> {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, BuildConfig.APPLICATION_ID)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .takeIf { IntentUtils.isResolvable(context, it) }
                        ?.let { context.startActivity(it, null) }
                }

                is OpenNotificationsSettings -> {
                    context.startActivity(Intent(context, NotificationSettingsActivity::class.java))
                }

                AskMicrophonePermission -> {
                    // Ask for permissions here
                    Permissions.with(context.findActivity())
                        .request(Manifest.permission.RECORD_AUDIO)
                        .onAllGranted {
                            viewModel.onCommand(ToggleCallsNotification(true))
                        }
                        .withPermanentDenialDialog(
                            context.getString(R.string.permissionsMicrophoneAccessRequired)
                        )
                        .onAnyDenied {
                            viewModel.onCommand(ToggleCallsNotification(false))
                        }
                        .execute()
                }

                StartLockToggledService -> {
                    val intent = Intent(context, KeyCachingService::class.java)
                    intent.action = KeyCachingService.LOCK_TOGGLED_EVENT
                    context.startService(intent)
                }

                is ScrollToIndex -> {
                    listState.animateScrollToItem(event.index)
                }
            }
        }
    }

    val uiState = viewModel.uiState.collectAsState().value

    PrivacySettingsPreference(
        uiState = uiState,
        sendCommand = viewModel::onCommand,
        onBackPressed = onBackPressed,
        listState = listState
    )
}

@Composable
fun PrivacySettingsPreference(
    uiState: PrivacySettingsPreferenceViewModel.UIState,
    listState: LazyListState,
    sendCommand: (command: PrivacySettingsPreferenceViewModel.Commands) -> Unit,
    onBackPressed: () -> Unit
) {

    val context = LocalContext.current

    BasePreferenceScreens(
        onBack = { onBackPressed() },
        title = stringResource(R.string.grouplair_settings_privacy),
        listState = listState
    ) {
        // The order of these blocks is also in PrivacyOrder (links that scroll to one setting)
        item {
            CategoryCell(title = stringResource(R.string.grouplair_privacy_security)) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SwitchActionRowItem(
                        title = annotatedStringResource(R.string.lockApp),
                        subtitle = annotatedStringResource(
                            Phrase.from(context, R.string.lockAppDescription)
                                .format()
                        ),
                        subtitleStyle = LocalType.current.large,
                        enabled = uiState.screenLockEnabled,
                        checked = uiState.screenLockChecked,
                        qaTag = R.string.qa_preferences_lock_app,
                        switchQaTag = R.string.qa_preferences_lock_app_toggle,
                        onCheckedChange = { isEnabled -> sendCommand(ToggleLockApp(isEnabled)) }
                    )
                    Divider()
                    IconActionRowItem(
                        title = annotatedStringResource(R.string.appIconAndNameChange),
                        icon = R.drawable.ic_chevron_right,
                        iconSize = LocalDimensions.current.iconSmall,
                        qaTag = R.string.qa_sucsession_generic,
                        onClick = { context.startActivity(Intent(context, AppDisguiseSettingsActivity::class.java)) }
                    )
                    Divider()
                    SwitchActionRowItem(
                        title = annotatedStringResource(R.string.incognitoKeyboard),
                        subtitle = annotatedStringResource(R.string.incognitoKeyboardDescription),
                        subtitleStyle = LocalType.current.large,
                        checked = uiState.incognitoKeyboardEnabled,
                        qaTag = R.string.qa_preferences_incognito_keyboard,
                        switchQaTag = R.string.qa_preferences_incognito_keyboard_toggle,
                        onCheckedChange = { isEnabled ->
                            sendCommand(
                                ToggleIncognitoKeyboard(
                                    isEnabled
                                )
                            )
                        }
                    )
                    Divider()
                    ActionRowItem(
                        title = annotatedStringResource(R.string.onionRoutingPath),
                        subtitle = annotatedStringResource(R.string.grouplair_path_desc),
                        subtitleStyle = LocalType.current.large,
                        qaTag = R.string.qa_settings_item_path,
                        onClick = { context.startActivity(Intent(context, PathActivity::class.java)) },
                        endContent = {
                            PathDot(
                                dotSize = LocalDimensions.current.iconSmall,
                                color = when (uiState.pathStatus) {
                                    PathStatus.BUILDING -> LocalColors.current.warning
                                    PathStatus.ERROR -> LocalColors.current.danger
                                    else -> primaryGreen
                                }
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(LocalDimensions.current.smallSpacing))
        }

        item {
            CategoryCell(title = stringResource(R.string.grouplair_privacy_others)) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SwitchActionRowItem(
                        title = annotatedStringResource(R.string.readReceipts),
                        subtitle = annotatedStringResource(R.string.readReceiptsDescription),
                        subtitleStyle = LocalType.current.large,
                        checked = uiState.readReceiptsEnabled,
                        qaTag = R.string.qa_preferences_read_receipt,
                        switchQaTag = R.string.qa_preferences_read_receipt_toggle,
                        onCheckedChange = { isEnabled -> sendCommand(ToggleReadReceipts(isEnabled)) }
                    )
                    Divider()
                    SwitchActionRowItem(
                        title = annotatedStringResource(R.string.typingIndicators),
                        subtitle = annotatedStringResource(R.string.typingIndicatorsDescription),
                        subtitleStyle = LocalType.current.large,
                        checked = uiState.typingIndicators,
                        qaTag = R.string.qa_preferences_typing_indicator,
                        switchQaTag = R.string.qa_preferences_typing_indicator_toggle,
                        switchLeadingContent = {
                            TypingIndicator(isTyping = true)
                        },
                        onCheckedChange = { isEnabled ->
                            sendCommand(
                                ToggleTypingIndicators(
                                    isEnabled
                                )
                            )
                        }
                    )
                    Divider()
                    SwitchActionRowItem(
                        title = annotatedStringResource(R.string.grouplair_media_saved_notices),
                        subtitle = annotatedStringResource(R.string.grouplair_media_saved_notices_desc),
                        subtitleStyle = LocalType.current.large,
                        checked = uiState.mediaSavedNotices,
                        qaTag = R.string.qa_sucsession_generic,
                        switchQaTag = R.string.qa_sucsession_generic_toggle,
                        onCheckedChange = { isEnabled ->
                            sendCommand(PrivacySettingsPreferenceViewModel.Commands.ToggleMediaSavedNotices(isEnabled))
                        }
                    )
                    Divider()
                    SwitchActionRowItem(
                        title = annotatedStringResource(R.string.linkPreviewsSend),
                        subtitle = annotatedStringResource(R.string.linkPreviewsDescription),
                        subtitleStyle = LocalType.current.large,
                        checked = uiState.linkPreviewEnabled,
                        qaTag = R.string.qa_preferences_link_previews,
                        switchQaTag = R.string.qa_preferences_link_previews_toggle,
                        onCheckedChange = { isEnabled -> sendCommand(ToggleLinkPreviews(isEnabled)) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(LocalDimensions.current.smallSpacing))
        }

        item {
            CategoryCell(title = stringResource(R.string.grouplair_privacy_contact)) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SwitchActionRowItem(
                        title = annotatedStringResource(R.string.callsVoiceAndVideo),
                        subtitle = annotatedStringResource(R.string.callsVoiceAndVideoToggleDescription),
                        subtitleStyle = LocalType.current.large,
                        checked = uiState.callNotificationsEnabled,
                        qaTag = R.string.qa_preferences_voice_calls,
                        switchQaTag = R.string.qa_preferences_voice_calls_toggle,
                        onCheckedChange = { isChecked ->
                            if (isChecked) {
                                sendCommand(ShowCallsWarningDialog)
                            } else {
                                sendCommand(ToggleCallsNotification(false))
                            }
                        }
                    )
                    Divider()
                    IconActionRowItem(
                        title = annotatedStringResource(R.string.conversationsBlockedContacts),
                        subtitle = annotatedStringResource(R.string.blockedContactsManageDescription),
                        subtitleStyle = LocalType.current.large,
                        icon = R.drawable.ic_chevron_right,
                        iconSize = LocalDimensions.current.iconSmall,
                        qaTag = R.string.qa_preferences_option_blocked_contacts,
                        onClick = { context.startActivity(Intent(context, BlockedContactsActivity::class.java)) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(LocalDimensions.current.smallSpacing))
        }
    }

    if(uiState.showSlowModeCallsWarningDialog){
        AlertDialog(
            onDismissRequest = {
                // hide dialog
                sendCommand(HideSlowModeCallsWarningDialog)
            },
            title = stringResource(R.string.notificationWarning),
            text = Phrase.from(context, R.string.notificationWarningDescription)
                .format().toString(),
            buttons = listOf(
                DialogButtonData(
                    text = GetString(stringResource(R.string.change)),
                    qaTag = stringResource(R.string.qa_preferences_dialog_enable),
                    onClick = {
                        sendCommand(NavigateToNotificationsSettings)
                    }
                ),
                DialogButtonData(
                    text = GetString(stringResource(R.string.skip)),
                    qaTag = stringResource(R.string.qa_preferences_dialog_enable),
                    onClick = {
                        sendCommand(ShowCallsWarningDialog)
                    }
                ),
            )
        )
    } else if (uiState.showCallsWarningDialog) {
        AlertDialog(
            onDismissRequest = {
                // hide dialog
                sendCommand(HideCallsWarningDialog)
            },
            title = stringResource(R.string.callsVoiceAndVideoBeta),
            text = Phrase.from(context, R.string.callsVoiceAndVideoModalDescription)
                .format().toString(),
            buttons = listOf(
                DialogButtonData(
                    text = GetString(stringResource(R.string.enable)),
                    qaTag = stringResource(R.string.qa_preferences_dialog_enable),
                    onClick = {
                        sendCommand(AskMicPermission)
                    }
                ),
                DialogButtonData(
                    text = GetString(stringResource(R.string.cancel)),
                    qaTag = stringResource(R.string.qa_preferences_dialog_cancel),
                    onClick = {
                        sendCommand(HideCallsWarningDialog)
                        sendCommand(ToggleCallsNotification(false))
                    }
                ),
            )
        )
    }

    if (uiState.showCallsNotificationDialog) {
        AlertDialog(
            onDismissRequest = {
                // hide dialog
                sendCommand(HideCallsNotificationDialog)
            },
            title = stringResource(R.string.sessionNotifications),
            text = stringResource(R.string.callsNotificationsRequired),
            buttons = listOf(
                DialogButtonData(
                    text = GetString(stringResource(R.string.enable)),
                    qaTag = stringResource(R.string.qa_preferences_dialog_enable),
                    onClick = {
                        sendCommand(NavigateToSystemNotificationsSettings)
                    }
                ),
                DialogButtonData(
                    text = GetString(stringResource(R.string.cancel)),
                    qaTag = stringResource(R.string.qa_preferences_dialog_cancel),
                    onClick = {
                        sendCommand(HideCallsNotificationDialog)
                    }
                ),
            )
        )
    }
}

@Preview
@Composable
fun PreviewPrivacySettingsPreference() {
    PrivacySettingsPreference(
        uiState = PrivacySettingsPreferenceViewModel.UIState(
            showSlowModeCallsWarningDialog = true
        ),
        sendCommand = {},
        onBackPressed = {},
        listState = LazyListState()
    )
}
