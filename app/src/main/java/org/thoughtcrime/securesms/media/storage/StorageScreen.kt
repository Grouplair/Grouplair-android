package org.thoughtcrime.securesms.media.storage

import android.text.format.Formatter
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import network.loki.messenger.R
import org.thoughtcrime.securesms.preferences.compose.BasePreferenceScreens
import org.thoughtcrime.securesms.ui.ActionRowItem
import org.thoughtcrime.securesms.ui.CategoryCell
import org.thoughtcrime.securesms.ui.GetString
import org.thoughtcrime.securesms.ui.dialog.AlertDialog
import org.thoughtcrime.securesms.ui.dialog.DialogButtonData
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType

@Composable
fun StorageScreen(viewModel: StorageViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    var showKeepPicker by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }
    var confirmClearThread by remember { mutableStateOf<StorageViewModel.Row?>(null) }

    BasePreferenceScreens(onBack = onBack, title = stringResource(R.string.sucsession_storage_usage)) {
        item {
            CategoryCell(title = stringResource(R.string.sucsession_storage_total)) {
                androidx.compose.foundation.layout.Column {

                ActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = AnnotatedString(if (state.loading) "…" else size(state.totalBytes)),
                    subtitle = when {
                        state.busy -> AnnotatedString(stringResource(R.string.sucsession_clearing_background))
                        else -> state.lastFreedBytes?.let {
                            AnnotatedString(stringResource(R.string.sucsession_cleared, size(it)))
                        }
                    },
                    qaTag = R.string.qa_sucsession_storage_total,
                    enabled = false,
                    onClick = {}
                )
                ActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = AnnotatedString(stringResource(R.string.sucsession_clear_all)),
                    titleColor = LocalColors.current.danger,
                    qaTag = R.string.qa_sucsession_clear_all,
                    enabled = !state.busy && state.totalBytes > 0,
                    onClick = { confirmClearAll = true }
                )
                }
            }
            Spacer(Modifier.height(LocalDimensions.current.smallSpacing))
        }

        item {
            CategoryCell(title = stringResource(R.string.sucsession_keep_media)) {
                ActionRowItem(
                    modifier = Modifier.fillMaxWidth(),
                    title = AnnotatedString(stringResource(state.keepMedia.label())),
                    subtitle = AnnotatedString(stringResource(R.string.sucsession_keep_media_desc)),
                    subtitleStyle = LocalType.current.large,
                    qaTag = R.string.qa_sucsession_keep_media,
                    onClick = { showKeepPicker = true }
                )
            }
            Spacer(Modifier.height(LocalDimensions.current.smallSpacing))
        }

        item {
            CategoryCell(title = stringResource(R.string.sucsession_by_conversation)) {
                androidx.compose.foundation.layout.Column {

                if (!state.loading && state.rows.isEmpty()) {
                    Text(
                        stringResource(R.string.sucsession_no_media),
                        modifier = Modifier.padding(LocalDimensions.current.smallSpacing),
                        style = LocalType.current.large,
                        color = LocalColors.current.textSecondary
                    )
                }
                state.rows.forEach { row ->
                    ActionRowItem(
                        modifier = Modifier.fillMaxWidth(),
                        title = AnnotatedString(row.name),
                        subtitle = AnnotatedString(
                            size(row.bytes) + " · " + stringResource(R.string.sucsession_items, row.count)
                        ),
                        qaTag = R.string.qa_sucsession_thread_row,
                        onClick = { confirmClearThread = row },
                        endContent = {
                            Text(
                                stringResource(R.string.sucsession_clear),
                                style = LocalType.current.base,
                                color = LocalColors.current.danger
                            )
                        }
                    )
                }
                }
            }
        }
    }

    if (showKeepPicker) {
        AlertDialog(
            onDismissRequest = { showKeepPicker = false },
            title = stringResource(R.string.sucsession_keep_media),
            buttons = KeepMediaPeriod.entries.map { p ->
                DialogButtonData(
                    text = GetString(context.getString(p.label())),
                    color = if (p == state.keepMedia) LocalColors.current.accentText else androidx.compose.ui.graphics.Color.Unspecified,
                    onClick = { viewModel.setKeepMedia(p) }
                )
            } + DialogButtonData(GetString(context.getString(R.string.sucsession_cancel)))
        )
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = stringResource(R.string.sucsession_clear_all),
            text = stringResource(R.string.sucsession_clear_all_confirm),
            buttons = listOf(
                DialogButtonData(
                    text = GetString(context.getString(R.string.sucsession_clear)),
                    color = LocalColors.current.danger,
                    onClick = { viewModel.clearAll() }
                ),
                DialogButtonData(GetString(context.getString(R.string.sucsession_cancel)))
            )
        )
    }

    confirmClearThread?.let { row ->
        AlertDialog(
            onDismissRequest = { confirmClearThread = null },
            title = row.name,
            text = stringResource(R.string.sucsession_clear_chat_confirm),
            buttons = listOf(
                DialogButtonData(
                    text = GetString(context.getString(R.string.sucsession_clear)),
                    color = LocalColors.current.danger,
                    onClick = { viewModel.clearThread(row.threadId) }
                ),
                DialogButtonData(GetString(context.getString(R.string.sucsession_cancel)))
            )
        )
    }
}

private fun KeepMediaPeriod.label(): Int = when (this) {
    KeepMediaPeriod.DAYS_3 -> R.string.sucsession_keep_3_days
    KeepMediaPeriod.WEEK_1 -> R.string.sucsession_keep_1_week
    KeepMediaPeriod.MONTH_1 -> R.string.sucsession_keep_1_month
    KeepMediaPeriod.FOREVER -> R.string.sucsession_keep_forever
}
