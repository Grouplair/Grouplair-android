package org.thoughtcrime.securesms.grouplair

import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dagger.hilt.android.AndroidEntryPoint
import network.loki.messenger.R
import org.thoughtcrime.securesms.FullComposeScreenLockActivity
import org.thoughtcrime.securesms.preferences.compose.BasePreferenceScreens
import org.thoughtcrime.securesms.ui.components.AccentFillButton
import org.thoughtcrime.securesms.ui.components.SessionOutlinedTextField
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType

/** Grouplair: join a Session group by typing its grouplair code (links from the site open [JoinGroupActivity]). */
@AndroidEntryPoint
class JoinByCodeActivity : FullComposeScreenLockActivity() {
    private val viewModel: JoinByCodeViewModel by viewModels()

    @Composable
    override fun ComposeContent() {
        val state by viewModel.state.collectAsState()
        BasePreferenceScreens(onBack = this::finish, title = stringResource(R.string.sucsession_join_code_title)) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(LocalDimensions.current.spacing),
                    verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.smallSpacing)
                ) {
                    Text(
                        stringResource(R.string.sucsession_join_code_desc),
                        style = LocalType.current.base,
                        color = LocalColors.current.textSecondary
                    )
                    SessionOutlinedTextField(
                        text = state.input,
                        onChange = viewModel::onInput,
                        placeholder = stringResource(R.string.sucsession_join_code_hint),
                        singleLine = true,
                        enabled = !state.busy && !state.done,
                        onContinue = viewModel::join,
                        modifier = Modifier.fillMaxWidth()
                    )
                    SessionOutlinedTextField(
                        text = state.selfName,
                        onChange = viewModel::onSelfName,
                        placeholder = stringResource(R.string.grouplair_self_name_hint),
                        singleLine = true,
                        enabled = !state.busy && !state.done,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        stringResource(R.string.grouplair_join_name_desc),
                        style = LocalType.current.small,
                        color = LocalColors.current.textSecondary
                    )
                    // Shown before joining: whether a group is protected is only known after asking the bot
                    Text(
                        stringResource(R.string.grouplair_join_id_notice),
                        style = LocalType.current.small,
                        color = LocalColors.current.textSecondary
                    )
                    if (state.busy) {
                        CircularProgressIndicator(color = LocalColors.current.accent)
                    }
                    if (state.hasResult) {
                        val res = JoinResultText.messageFor(state.resultStatus)
                        Text(
                            if (state.resultStatus == "ratelimited" && state.retryAfter > 0) JoinResultText.cooldown(this@JoinByCodeActivity, state.retryAfter)
                            else if (JoinResultText.takesName(state.resultStatus)) stringResource(res, state.groupName)
                            else stringResource(res),
                            style = LocalType.current.large,
                            color = if (state.done) LocalColors.current.text else LocalColors.current.danger
                        )
                    }
                    if (state.done) {
                        AccentFillButton(
                            text = stringResource(R.string.sucsession_join_done),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = this@JoinByCodeActivity::finish
                        )
                    } else {
                        AccentFillButton(
                            text = stringResource(R.string.sucsession_join_button),
                            modifier = Modifier.fillMaxWidth(),
                            enabled = state.code != null && !state.busy,
                            onClick = viewModel::join
                        )
                    }
                }
            }
        }
    }
}
