package org.thoughtcrime.securesms.grouplair

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import dagger.hilt.android.AndroidEntryPoint
import network.loki.messenger.R
import org.thoughtcrime.securesms.FullComposeScreenLockActivity
import org.thoughtcrime.securesms.conversation.v2.ConversationActivityV2
import org.thoughtcrime.securesms.preferences.compose.BasePreferenceScreens
import org.thoughtcrime.securesms.ui.GetString
import org.thoughtcrime.securesms.ui.RadioOption
import org.thoughtcrime.securesms.ui.SwitchActionRowItem
import org.thoughtcrime.securesms.ui.components.TitledRadioButton
import org.thoughtcrime.securesms.ui.components.AccentFillButton
import org.thoughtcrime.securesms.ui.components.FillButton
import org.thoughtcrime.securesms.ui.components.SessionOutlinedTextField
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType
import org.thoughtcrime.securesms.grouplair.CreateGrouplairGroupViewModel.Step

@AndroidEntryPoint
class CreateGrouplairGroupActivity : FullComposeScreenLockActivity() {
    private val viewModel: CreateGrouplairGroupViewModel by viewModels()

    // Publishing on grouplair.com needs a Cloudflare Turnstile token first (anti-spam, 2026-11-27).
    private val captchaLauncher = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { result ->
        val token = result.data?.getStringExtra(GrouplairCaptchaActivity.EXTRA_TOKEN)
        if (result.resultCode == android.app.Activity.RESULT_OK && token != null) viewModel.submit(token)
    }

    @Composable
    override fun ComposeContent() {
        val s by viewModel.state.collectAsState()
        // Once creating has started, going back must not lead to the steps before it (they would make a second group)
        if (s.step != Step.FORM) setResult(android.app.Activity.RESULT_OK)
        when (s.step) {
            Step.FORM -> BasePreferenceScreens(onBack = this::finish,
                title = if (s.existingGroup != null) stringResource(R.string.sucsession_publish_title) else s.name) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(LocalDimensions.current.spacing),
                        verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.smallSpacing)
                    ) { Form(s) }
                }
            }
            Step.CREATING, Step.ADDING_BOT, Step.PUBLISHING -> {
                androidx.activity.compose.BackHandler {} // leaving now would stop halfway: a group without its bot or code
                CreateProgress(s.name.trim(), s.step, createSteps(s.existingGroup != null, s.publish))
            }
            Step.DONE -> Done(s)
            Step.FAILED -> CreateFailed(s.name.trim(), this::finish)
        }
    }

    @Composable
    private fun Form(s: CreateGrouplairGroupViewModel.UiState) {
        if (s.existingGroup != null) PublishForm(s) else OptionsForm(s)
    }

    /** Existing group: name and description for the list. */
    @Composable
    private fun PublishForm(s: CreateGrouplairGroupViewModel.UiState) {
        Text(stringResource(R.string.sucsession_create_desc), style = LocalType.current.base, color = LocalColors.current.textSecondary)
        SessionOutlinedTextField(text = s.name, onChange = viewModel::onName, singleLine = true,
            placeholder = stringResource(R.string.sucsession_create_name_hint), modifier = Modifier.fillMaxWidth())
        if (NameFilter.blocked(s.name) != null) {
            Text(stringResource(R.string.grouplair_name_not_allowed), style = LocalType.current.small, color = LocalColors.current.danger)
        }
        Description(s)
        Adult(s)
        Text(stringResource(R.string.sucsession_create_admin_note), style = LocalType.current.small, color = LocalColors.current.textSecondary)
        AccentFillButton(stringResource(R.string.sucsession_publish_button), Modifier.fillMaxWidth(), enabled = s.canSubmit) { submit() }
    }

    /** New group with the bot, last step (2026-12-28): name and description were asked before, the bot was explained. */
    @Composable
    private fun OptionsForm(s: CreateGrouplairGroupViewModel.UiState) {
        Text(stringResource(R.string.grouplair_visibility_question), style = LocalType.current.base, color = LocalColors.current.textSecondary)
        TitledRadioButton(option = RadioOption(value = true, title = GetString(R.string.grouplair_visibility_public),
            subtitle = GetString(R.string.grouplair_visibility_public_desc), selected = s.publish)) { viewModel.onPublish(true) }
        TitledRadioButton(option = RadioOption(value = false, title = GetString(R.string.grouplair_visibility_private),
            subtitle = GetString(R.string.grouplair_visibility_private_desc), selected = !s.publish)) { viewModel.onPublish(false) }
        if (s.publish && s.askDescription) Description(s)
        SwitchActionRowItem(title = AnnotatedString(stringResource(R.string.grouplair_hide_ids)),
            subtitle = AnnotatedString(stringResource(R.string.grouplair_hide_ids_desc)),
            checked = s.hideIds, onCheckedChange = viewModel::onHideIds,
            qaTag = R.string.qa_sucsession_generic, switchQaTag = R.string.qa_sucsession_generic_toggle)
        if (s.hideIds) {
            SessionOutlinedTextField(text = s.selfName, onChange = viewModel::onSelfName, singleLine = true,
                placeholder = stringResource(R.string.grouplair_self_name_hint), modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.grouplair_self_name_desc), style = LocalType.current.small, color = LocalColors.current.textSecondary)
            Text(stringResource(R.string.grouplair_real_id_notice), style = LocalType.current.small, color = LocalColors.current.textSecondary)
        }
        if (s.publish) Adult(s)
        AccentFillButton(stringResource(R.string.sucsession_create_button), Modifier.fillMaxWidth(), enabled = s.canSubmit) { submit() }
    }

    @Composable
    private fun Description(s: CreateGrouplairGroupViewModel.UiState) {
        SessionOutlinedTextField(text = s.description, onChange = viewModel::onDescription, minLines = 3,
            placeholder = stringResource(R.string.sucsession_create_description_hint), modifier = Modifier.fillMaxWidth())
        val missing = CreateGroupForm.descriptionMissing(s.description, publish = true)
        if (missing > 0) {
            Text(pluralStringResource(R.plurals.grouplair_description_missing, missing,
                    CreateGroupForm.MIN_DESCRIPTION - missing, CreateGroupForm.MIN_DESCRIPTION, missing),
                style = LocalType.current.small, color = LocalColors.current.textSecondary)
        }
    }

    @Composable
    private fun Adult(s: CreateGrouplairGroupViewModel.UiState) =
        SwitchActionRowItem(title = AnnotatedString(stringResource(R.string.sucsession_create_nsfw)),
            checked = s.nsfw, onCheckedChange = viewModel::onNsfw,
            qaTag = R.string.qa_sucsession_generic, switchQaTag = R.string.qa_sucsession_generic_toggle)

    private fun submit() {
        if (viewModel.needsCaptcha) captchaLauncher.launch(Intent(this@CreateGrouplairGroupActivity, GrouplairCaptchaActivity::class.java))
        else viewModel.submit()
    }

    @Composable
    private fun Done(s: CreateGrouplairGroupViewModel.UiState) {
        val listed = s.publishStatus == "published" || s.publishStatus == "already_listed"
        val text = when (s.publishStatus) {
            null -> if (s.hideIds) R.string.grouplair_add_people_code_desc else R.string.grouplair_join_code_open_desc
            CreateGrouplairGroupViewModel.NO_CODE -> R.string.grouplair_create_no_code
            "published", "already_listed" -> R.string.grouplair_done_listed
            "denied" -> R.string.sucsession_mod_denied
            "captcha" -> R.string.sucsession_captcha_failed
            "ratelimited" -> R.string.sucsession_join_try_later
            "not_admin", "unknown_group", "timeout" -> R.string.sucsession_create_done_not_yet
            else -> R.string.sucsession_join_error
        }
        CreateDone(
            title = stringResource(when {
                s.existingGroup != null -> R.string.sucsession_publish_title
                s.publishStatus == CreateGrouplairGroupViewModel.NO_CODE -> R.string.grouplair_progress_created
                else -> R.string.grouplair_done_title
            }),
            name = s.name.trim(), text = stringResource(text), ok = s.publishStatus == null || listed, joinCode = s.joinCode,
            onShare = {
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, if (s.hideIds || s.existingGroup != null) getString(R.string.grouplair_share_code_text, s.joinCode)
                        else getString(R.string.grouplair_share_code_text_open, s.joinCode, GrouplairProtocol.BOT_ID)), null))
            },
            onView = if (s.url.isBlank()) null else ({ startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.url))) }),
            onOpen = s.groupAddress?.let { address ->
                {
                    startActivity(ConversationActivityV2.createIntent(this@CreateGrouplairGroupActivity, address))
                    finish()
                }
            },
        )
    }

    companion object {
        const val EXTRA_GROUP = "group"
        const val EXTRA_NAME = "name"
        const val EXTRA_DESCRIPTION = "description"
        fun createNew(context: Context, name: String, description: String) =
            Intent(context, CreateGrouplairGroupActivity::class.java).putExtra(EXTRA_NAME, name).putExtra(EXTRA_DESCRIPTION, description)
        fun publishExisting(context: Context, groupId: String, name: String) =
            Intent(context, CreateGrouplairGroupActivity::class.java).putExtra(EXTRA_GROUP, groupId).putExtra(EXTRA_NAME, name)
    }
}
