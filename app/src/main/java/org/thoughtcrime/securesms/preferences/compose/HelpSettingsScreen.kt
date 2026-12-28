package org.thoughtcrime.securesms.preferences.compose

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.session.libsession.utilities.Phrase
import network.loki.messenger.R
import org.thoughtcrime.securesms.permissions.Permissions
import org.thoughtcrime.securesms.ui.ActionRowItem
import org.thoughtcrime.securesms.ui.CategoryCell
import org.thoughtcrime.securesms.ui.GetString
import org.thoughtcrime.securesms.ui.IconActionRowItem
import org.thoughtcrime.securesms.ui.components.ExportLogsDialog
import org.thoughtcrime.securesms.ui.components.LogExporter
import org.thoughtcrime.securesms.ui.components.SlimFillButtonRect
import org.thoughtcrime.securesms.ui.components.annotatedStringResource
import org.thoughtcrime.securesms.ui.findActivity
import org.thoughtcrime.securesms.ui.openUrl
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType

private const val CROWDIN_URL = "https://getsession.org/translate"
// Not the homepage: that has a donation link, which Google Play does not allow the app to lead to
private const val FAQ_URL = "https://grouplair.com/changelog"

@Composable
fun HelpSettingsScreen(
    viewModel: HelpSettingsViewModel,
    onBackPressed: () -> Unit
) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.uiEvents.collect { event ->
            when (event) {
                HelpSettingsViewModel.HelpSettingsEvent.HandleExportLogs -> {
                    // Ask for permissions first
                    Permissions.with(context.findActivity())
                        .request(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        .maxSdkVersion(Build.VERSION_CODES.P)
                        .withPermanentDenialDialog(
                            context.getString(R.string.permissionsStorageDeniedLegacy)
                        )
                        .onAnyDenied {
                            val txt = context.getString(R.string.permissionsStorageDeniedLegacy)
                            Toast.makeText(context, txt, Toast.LENGTH_LONG).show()
                        }
                        .onAllGranted {
                            // show dialog
                            viewModel.onCommand(HelpSettingsViewModel.Commands.ShowExportDialog)
                        }
                        .execute()
                }

                is HelpSettingsViewModel.HelpSettingsEvent.HandleUrl -> {
                    context.openUrl(event.urlString)
                }
            }
        }
    }

    val uiState = viewModel.uiState.collectAsState().value

    HelpSettings(
        uiState = uiState,
        sendCommand = viewModel::onCommand,
        exporter = viewModel.exporter,
        onBackPressed = onBackPressed
    )
}

@Composable
fun HelpSettings(
    uiState: HelpSettingsViewModel.UIState,
    sendCommand: (HelpSettingsViewModel.Commands) -> Unit,
    exporter: LogExporter,
    onBackPressed: () -> Unit
) {

    val context = LocalContext.current

    BasePreferenceScreens(
        onBack = onBackPressed,
        title = GetString(R.string.sessionHelp).string()
    ) {
        item {
            CategoryCell(
                modifier = Modifier,
            ) {
                IconActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.grouplair_report_problem),
                    icon = R.drawable.ic_chevron_right,
                    iconSize = LocalDimensions.current.iconSmall,
                    qaTag = R.string.qa_sucsession_generic,
                    onClick = { context.startActivity(org.thoughtcrime.securesms.grouplair.ReportProblemActivity.intent(context)) }
                )
            }

            Spacer(modifier = Modifier.height(LocalDimensions.current.smallSpacing))
        }

        item {
            CategoryCell(
                modifier = Modifier,
            ) {
                ActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.helpReportABugExportLogs),
                    subtitle = annotatedStringResource(
                        Phrase.from(context, R.string.helpReportABugExportLogsDescription)
                            .format()
                    ),
                    subtitleStyle = LocalType.current.large,
                    qaTag = R.string.qa_help_settings_export,
                    onClick = { sendCommand(HelpSettingsViewModel.Commands.ExportLogs) },
                    endContent = {
                        SlimFillButtonRect(
                            text = stringResource(R.string.helpReportABugExportLogs),
                            onClick = { sendCommand(HelpSettingsViewModel.Commands.ExportLogs) }
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.height(LocalDimensions.current.smallSpacing))
        }

        // Grouplair: no "help translate" row (that is Session's Crowdin project), and no Feedback and Support rows: both
        // only opened the bug form, which is already at the top (2026-12-28).

        item {
            CategoryCell(
                modifier = Modifier,
            ) {
                IconActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.helpFAQ),
                    icon = R.drawable.ic_square_arrow_up_right,
                    iconSize = LocalDimensions.current.iconSmall,
                    qaTag = R.string.qa_help_settings_faq,
                    onClick = { sendCommand(HelpSettingsViewModel.Commands.OpenUrl(FAQ_URL)) }
                )
            }

            Spacer(modifier = Modifier.height(LocalDimensions.current.smallSpacing))
        }


        // Grouplair: last on purpose, bugs and questions go to the site first
        item {
            CategoryCell(
                modifier = Modifier,
            ) {
                IconActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = annotatedStringResource(R.string.grouplair_contact_zero),
                    icon = R.drawable.ic_chevron_right,
                    iconSize = LocalDimensions.current.iconSmall,
                    qaTag = R.string.qa_sucsession_generic,
                    onClick = {
                        context.startActivity(android.content.Intent(context, org.thoughtcrime.securesms.grouplair.ContactZeroActivity::class.java))
                    }
                )
            }

            Spacer(modifier = Modifier.height(LocalDimensions.current.smallSpacing))
        }
    }

    if (uiState.showExportDialog) {
        ExportLogsDialog(
            logExporter = exporter,
            onDismissRequest = {
                sendCommand(HelpSettingsViewModel.Commands.HideExportDialog)
            }
        )
    }
}