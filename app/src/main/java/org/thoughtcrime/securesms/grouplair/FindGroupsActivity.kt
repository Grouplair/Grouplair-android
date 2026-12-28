package org.thoughtcrime.securesms.grouplair

import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import dagger.hilt.android.AndroidEntryPoint
import network.loki.messenger.R
import org.thoughtcrime.securesms.FullComposeScreenLockActivity
import org.thoughtcrime.securesms.preferences.compose.BasePreferenceScreens
import org.thoughtcrime.securesms.ui.Cell
import org.thoughtcrime.securesms.ui.components.AccentFillButton
import org.thoughtcrime.securesms.ui.components.SessionOutlinedTextField
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType

/** Grouplair: search Session groups listed on grouplair.com (via the Session network) and join with one tap. */
@AndroidEntryPoint
class FindGroupsActivity : FullComposeScreenLockActivity() {
    private val viewModel: FindGroupsViewModel by viewModels()

    override fun onResume() {
        super.onResume()
        viewModel.refreshJoined()
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    override fun ComposeContent() {
        val state by viewModel.state.collectAsState()
        val pad = LocalDimensions.current.smallSpacing
        var confirmAdult by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
        var reportFor by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<GrouplairGroup?>(null) }
        reportFor?.let { g -> ReportDialog(g, onDismiss = { reportFor = null }) { reason, details -> viewModel.report(g, reason, details) } }
        if (confirmAdult) {
            org.thoughtcrime.securesms.ui.dialog.AlertDialog(
                onDismissRequest = { confirmAdult = false },
                title = stringResource(R.string.sucsession_adult_confirm_title),
                text = stringResource(R.string.sucsession_adult_confirm_text),
                buttons = listOf(
                    org.thoughtcrime.securesms.ui.dialog.DialogButtonData(
                        org.thoughtcrime.securesms.ui.GetString(stringResource(R.string.sucsession_adult_confirm_yes)),
                        color = LocalColors.current.danger,
                        onClick = { viewModel.onShowAdult(true) }),
                    org.thoughtcrime.securesms.ui.dialog.DialogButtonData(
                        org.thoughtcrime.securesms.ui.GetString(stringResource(R.string.cancel))),
                )
            )
        }
        BasePreferenceScreens(onBack = this::finish, title = stringResource(R.string.sucsession_find_groups)) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = pad), verticalArrangement = Arrangement.spacedBy(pad)) {
                    SessionOutlinedTextField(
                        text = state.query,
                        onChange = viewModel::onQuery,
                        placeholder = stringResource(R.string.sucsession_find_groups_hint),
                        singleLine = true,
                        showClear = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    org.thoughtcrime.securesms.ui.SwitchActionRowItem(
                        title = androidx.compose.ui.text.AnnotatedString(stringResource(R.string.sucsession_show_adult)),
                        checked = state.showAdult,
                        onCheckedChange = { on -> if (on) confirmAdult = true else viewModel.onShowAdult(false) },
                        qaTag = R.string.qa_sucsession_generic, switchQaTag = R.string.qa_sucsession_generic_toggle,
                    )
                    if (state.visibleCategories.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(LocalDimensions.current.xxsSpacing)) {
                            state.visibleCategories.forEach { c ->
                                FilterChip(
                                    selected = state.categoryId == c.id,
                                    onClick = { viewModel.onCategory(c.id) },
                                    label = { Text(c.name) }
                                )
                            }
                        }
                    }
                }
            }
            items(state.visibleItems.size) { i ->
                val g = state.visibleItems[i]
                Cell(modifier = Modifier.padding(horizontal = pad, vertical = LocalDimensions.current.xxsSpacing)) {
                    Column(Modifier.fillMaxWidth().padding(pad), verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.xxsSpacing)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(g.name, style = LocalType.current.h8, color = LocalColors.current.text,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (g.isAdult) Text(" 18+", style = LocalType.current.small, color = LocalColors.current.danger)
                        }
                        Text(
                            listOf(g.category, androidx.compose.ui.res.pluralStringResource(R.plurals.grouplair_members, g.members, g.members)).filter { it.isNotBlank() }.joinToString(" · "),
                            style = LocalType.current.small, color = LocalColors.current.textSecondary
                        )
                        if (g.description.isNotBlank()) {
                            Text(g.description, style = LocalType.current.base, color = LocalColors.current.text,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        when (state.reports[g.id]) {
                            null -> Unit   // the Report link sits next to Join, below
                            "" -> Text(stringResource(R.string.sucsession_report_sending), style = LocalType.current.small, color = LocalColors.current.textSecondary)
                            "reported", "already" -> Text(stringResource(R.string.sucsession_report_done), style = LocalType.current.small, color = LocalColors.current.accentText)
                            "ratelimited" -> Text(stringResource(R.string.sucsession_join_try_later), style = LocalType.current.small, color = LocalColors.current.danger)
                            else -> Text(stringResource(R.string.sucsession_join_error), style = LocalType.current.small, color = LocalColors.current.danger)
                        }
                        val join = state.joins[g.id]
                        val joined = state.joined[g.gid]
                        when {
                            joined != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.grouplair_joined), style = LocalType.current.base,
                                    color = LocalColors.current.accentText, modifier = Modifier.weight(1f))
                                org.thoughtcrime.securesms.ui.components.AccentOutlineButton(stringResource(R.string.grouplair_open_group)) {
                                    startActivity(org.thoughtcrime.securesms.conversation.v2.ConversationActivityV2.createIntent(
                                        this@FindGroupsActivity, org.session.libsession.utilities.Address.Group(joined)))
                                }
                            }
                            join == "ratelimited" && state.retryAfter > 0 -> Text(JoinResultText.cooldown(this@FindGroupsActivity, state.retryAfter),
                                style = LocalType.current.base, color = LocalColors.current.danger)
                            join == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                                ReportLink(shown = g.id !in state.reports, modifier = Modifier.weight(1f)) { reportFor = g }
                                AccentFillButton(stringResource(R.string.sucsession_join_button), Modifier.weight(1f)) { viewModel.join(g) }
                            }
                            join == "" -> CircularProgressIndicator(color = LocalColors.current.accent)
                            else -> {
                                val status = join.takeIf { it != "timeout" }
                                val res = JoinResultText.messageFor(status)
                                Text(
                                    if (JoinResultText.takesName(status)) stringResource(res, g.name) else stringResource(res),
                                    style = LocalType.current.base,
                                    color = if (JoinResultText.isDone(status)) LocalColors.current.accentText else LocalColors.current.danger
                                )
                                // No answer or a hiccup: the text says "try again", so there is a button for it (2026-12-25)
                                if (JoinResultText.canRetry(status)) {
                                    AccentFillButton(stringResource(R.string.sucsession_retry), Modifier.fillMaxWidth()) { viewModel.join(g) }
                                }
                            }
                        }
                        if (join != null || joined != null) ReportLink(shown = g.id !in state.reports) { reportFor = g }
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(pad), horizontalAlignment = Alignment.CenterHorizontally) {
                    when {
                        state.loading -> CircularProgressIndicator(color = LocalColors.current.accent)
                        state.failed -> {
                            Text(stringResource(R.string.sucsession_find_groups_failed), color = LocalColors.current.danger, style = LocalType.current.base)
                            AccentFillButton(stringResource(R.string.sucsession_retry), Modifier.padding(top = pad)) { viewModel.retry() }
                        }
                        state.visibleItems.isEmpty() && !state.more -> Text(stringResource(R.string.sucsession_find_groups_empty), color = LocalColors.current.textSecondary, style = LocalType.current.base)
                        state.more -> AccentFillButton(stringResource(R.string.sucsession_load_more), Modifier.fillMaxWidth()) { viewModel.loadMore() }
                    }
                }
            }
        }
    }

    @Composable
    private fun ReportLink(shown: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
        androidx.compose.foundation.layout.Box(modifier) {
            if (shown) Text(stringResource(R.string.sucsession_report), style = LocalType.current.small, color = LocalColors.current.textSecondary,
                modifier = Modifier.clickable(onClick = onClick).padding(vertical = LocalDimensions.current.xsSpacing))
        }
    }

    @Composable
    private fun ReportDialog(group: GrouplairGroup, onDismiss: () -> Unit, onSend: (String, String) -> Unit) {
        var reason by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
        var details by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
        val labels = mapOf(
            "dead_link" to R.string.sucsession_report_dead_link,
            "scam" to R.string.sucsession_report_scam,
            "inappropriate" to R.string.sucsession_report_inappropriate,
            "underage" to R.string.sucsession_report_underage,
            "spam" to R.string.sucsession_report_spam,
            "other" to R.string.sucsession_report_other,
        )
        org.thoughtcrime.securesms.ui.dialog.AlertDialog(
            onDismissRequest = onDismiss,
            title = stringResource(R.string.sucsession_report_title, group.name),
            buttons = listOf(
                org.thoughtcrime.securesms.ui.dialog.DialogButtonData(
                    org.thoughtcrime.securesms.ui.GetString(stringResource(R.string.sucsession_report_send)),
                    color = LocalColors.current.danger,
                    enabled = reason != null,
                    onClick = { reason?.let { onSend(it, details) } }),
                org.thoughtcrime.securesms.ui.dialog.DialogButtonData(
                    org.thoughtcrime.securesms.ui.GetString(stringResource(R.string.cancel))),
            )
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.xxsSpacing)) {
                GrouplairProtocol.REPORT_REASONS.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { reason = r }) {
                        androidx.compose.material3.RadioButton(selected = reason == r, onClick = { reason = r })
                        Text(stringResource(labels.getValue(r)), style = LocalType.current.base, color = LocalColors.current.text)
                    }
                }
                SessionOutlinedTextField(text = details, onChange = { details = it.take(1000) }, minLines = 2,
                    placeholder = stringResource(R.string.sucsession_report_details_hint), modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
