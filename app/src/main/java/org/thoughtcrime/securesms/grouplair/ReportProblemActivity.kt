package org.thoughtcrime.securesms.grouplair

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import network.loki.messenger.R
import org.thoughtcrime.securesms.FullComposeScreenLockActivity
import org.thoughtcrime.securesms.preferences.compose.BasePreferenceScreens
import org.thoughtcrime.securesms.ui.SwitchActionRowItem
import org.thoughtcrime.securesms.ui.components.FillButton
import org.thoughtcrime.securesms.ui.components.SessionOutlinedTextField
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType
import javax.inject.Inject

/** "Report a problem": the user's text and, unless switched off, the recent log. Nothing is sent before they tap Send. */
@AndroidEntryPoint
class ReportProblemActivity : FullComposeScreenLockActivity() {
    @Inject lateinit var reporter: ProblemReporter

    private enum class Step { EDIT, SENDING, FAILED, SENT }

    @Composable
    override fun ComposeContent() {
        val crash = remember { intent.getBooleanExtra(EXTRA_CRASH, false) }
        val scope = rememberCoroutineScope()
        var text by rememberSaveable { mutableStateOf("") }
        var includeLog by rememberSaveable { mutableStateOf(true) }
        var addId by rememberSaveable { mutableStateOf(false) }
        var step by remember { mutableStateOf(Step.EDIT) }

        BasePreferenceScreens(onBack = this::finish, title = stringResource(R.string.grouplair_report_problem)) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(LocalDimensions.current.spacing).imePadding(),
                    verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.spacing),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (step == Step.SENT) {
                        Text(stringResource(R.string.grouplair_report_problem_sent), style = LocalType.current.base, color = LocalColors.current.text)
                        if (addId) Text(stringResource(R.string.grouplair_report_sent_vip), style = LocalType.current.base, color = LocalColors.current.textSecondary)
                        FillButton(stringResource(R.string.close), Modifier.fillMaxWidth()) { finish() }
                        return@Column
                    }
                    val editable = step != Step.SENDING
                    SessionOutlinedTextField(
                        text = text,
                        modifier = Modifier.fillMaxWidth(),
                        onChange = { text = it.take(MAX_TEXT) },
                        placeholder = stringResource(if (crash) R.string.grouplair_report_problem_hint_crash else R.string.grouplair_report_problem_hint),
                        minLines = 5,
                        enabled = editable,
                    )
                    SwitchActionRowItem(
                        modifier = Modifier.fillMaxWidth(),
                        title = AnnotatedString(stringResource(R.string.grouplair_report_problem_log)),
                        subtitle = AnnotatedString(stringResource(R.string.grouplair_report_problem_log_desc)),
                        subtitleStyle = LocalType.current.large,
                        checked = includeLog,
                        enabled = editable,
                        qaTag = R.string.qa_sucsession_generic,
                        switchQaTag = R.string.qa_sucsession_generic_toggle,
                        onCheckedChange = { includeLog = it },
                    )
                    SwitchActionRowItem(
                        modifier = Modifier.fillMaxWidth(),
                        title = AnnotatedString(stringResource(R.string.grouplair_report_add_id)),
                        subtitle = AnnotatedString(stringResource(R.string.grouplair_report_add_id_desc)),
                        subtitleStyle = LocalType.current.large,
                        checked = addId,
                        enabled = editable,
                        qaTag = R.string.qa_sucsession_generic,
                        switchQaTag = R.string.qa_sucsession_generic_toggle,
                        onCheckedChange = { addId = it },
                    )
                    if (step == Step.FAILED) {
                        Text(stringResource(R.string.grouplair_report_problem_failed), style = LocalType.current.base, color = LocalColors.current.danger)
                    }
                    if (step == Step.SENDING) CircularProgressIndicator(color = LocalColors.current.accent)
                    else FillButton(stringResource(R.string.send), Modifier.fillMaxWidth(), enabled = crash || text.isNotBlank()) {
                        step = Step.SENDING
                        scope.launch { step = if (reporter.send(text, includeLog, crash, addId)) Step.SENT else Step.FAILED }
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_CRASH = "crash"
        private const val MAX_TEXT = 3_000

        fun intent(context: Context, crash: Boolean = false): Intent =
            Intent(context, ReportProblemActivity::class.java).putExtra(EXTRA_CRASH, crash)
    }
}
