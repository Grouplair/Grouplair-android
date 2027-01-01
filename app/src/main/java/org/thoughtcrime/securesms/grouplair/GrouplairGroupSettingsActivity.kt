package org.thoughtcrime.securesms.grouplair

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import network.loki.messenger.R
import org.session.libsignal.utilities.AccountId
import org.thoughtcrime.securesms.FullComposeScreenLockActivity
import org.thoughtcrime.securesms.preferences.compose.BasePreferenceScreens
import org.thoughtcrime.securesms.ui.components.AccentFillButton
import org.thoughtcrime.securesms.ui.components.FillButton
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType
import javax.inject.Inject

/** Grouplair: settings of one protected group — DM policy (admins change it) and, later, our profile in this group. */
@AndroidEntryPoint
class GrouplairGroupSettingsActivity : FullComposeScreenLockActivity() {
    @Inject lateinit var dmPolicy: GroupDmPolicy
    @Inject lateinit var channel: GrouplairBotChannel
    @Inject lateinit var profiles: GroupProfiles
    @Inject lateinit var avatars: GroupAvatarUploader
    @Inject lateinit var attachmentProcessor: org.thoughtcrime.securesms.attachments.AttachmentProcessor
    @Inject lateinit var configFactory: org.session.libsession.utilities.ConfigFactoryProtocol

    private val groupId: AccountId get() = AccountId(intent.getStringExtra(EXTRA_GROUP).orEmpty())
    private val isAdmin: Boolean get() = intent.getBooleanExtra(EXTRA_ADMIN, false)

    @Composable
    override fun ComposeContent() {
        var policy by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(true) }
        val scope = rememberCoroutineScope()
        var selfName by remember { mutableStateOf(profiles.get(groupId).name) }
        var reporting by remember { mutableStateOf(false) }
        // Own ID group (2026-12-15): DM policy only; no per-group profile or group report (those need a group identity)
        val protectedGroup = remember { configFactory.isGrouplairProtected(groupId) }
        val pickPicture = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.GetContent()
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            busy = true
            scope.launch {
                val ok = kotlin.runCatching {
                    val raw = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                    }
                    val processed = requireNotNull(attachmentProcessor.processAvatar(raw)) { "not an image" }
                    avatars.setPicture(groupId, processed.data)
                }.isSuccess
                busy = false
                Toast.makeText(this@GrouplairGroupSettingsActivity,
                    if (ok) R.string.grouplair_profile_saved else R.string.grouplair_profile_failed, Toast.LENGTH_SHORT).show()
            }
        }
        LaunchedEffect(groupId) {
            if (dmPolicy.refresh(groupId)) policy = dmPolicy.policy(groupId)
            busy = false
        }

        BasePreferenceScreens(onBack = this::finish, title = stringResource(
            if (protectedGroup) R.string.grouplair_group_settings else R.string.grouplair_group_settings_dms)) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(LocalDimensions.current.spacing),
                    verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.smallSpacing)
                ) {
                    Text(stringResource(R.string.grouplair_dm_policy_title), style = LocalType.current.h8, color = LocalColors.current.text)
                    OPTIONS.forEach { (value, label) ->
                        val selected = policy == value
                        val onClick: () -> Unit = onClick@{
                            if (selected) return@onClick
                            busy = true
                            scope.launch {
                                if (dmPolicy.set(groupId, value)) policy = dmPolicy.policy(groupId)
                                else Toast.makeText(this@GrouplairGroupSettingsActivity, R.string.grouplair_dm_policy_failed, Toast.LENGTH_LONG).show()
                                busy = false
                            }
                        }
                        val enabled = isAdmin && !busy
                        if (selected) AccentFillButton(stringResource(label), Modifier.fillMaxWidth(), enabled = enabled, onClick = onClick)
                        else FillButton(stringResource(label), Modifier.fillMaxWidth(), enabled = enabled, onClick = onClick)
                    }
                    if (!isAdmin) Text(stringResource(R.string.grouplair_dm_policy_admin_only), style = LocalType.current.small,
                        color = LocalColors.current.textSecondary)
                    if (!protectedGroup) Text(stringResource(R.string.grouplair_dm_policy_own_id_note), style = LocalType.current.small,
                        color = LocalColors.current.textSecondary)
                    if (busy) CircularProgressIndicator(color = LocalColors.current.accent)
                    if (!protectedGroup) return@Column

                    Text(stringResource(R.string.grouplair_profile_title), style = LocalType.current.h8, color = LocalColors.current.text)
                    org.thoughtcrime.securesms.ui.components.SessionOutlinedTextField(
                        text = selfName, onChange = { selfName = it.take(CreateGroupForm.MAX_NAME) }, singleLine = true,
                        placeholder = stringResource(R.string.grouplair_self_name_hint), modifier = Modifier.fillMaxWidth())
                    FillButton(stringResource(R.string.grouplair_profile_save), Modifier.fillMaxWidth(), enabled = selfName.isNotBlank()) {
                        avatars.setName(groupId, selfName)
                        Toast.makeText(this@GrouplairGroupSettingsActivity, R.string.grouplair_profile_saved, Toast.LENGTH_SHORT).show()
                    }
                    FillButton(stringResource(R.string.grouplair_profile_picture), Modifier.fillMaxWidth(), enabled = !busy) {
                        pickPicture.launch("image/*")
                    }
                    Text(stringResource(R.string.grouplair_profile_picture_desc), style = LocalType.current.small,
                        color = LocalColors.current.textSecondary)

                    // Safety: report the whole group to the grouplair.com moderators
                    if (!reporting) {
                        FillButton(stringResource(R.string.grouplair_report_group), Modifier.fillMaxWidth(), enabled = !busy) { reporting = true }
                    } else {
                        Text(stringResource(R.string.grouplair_report_title), style = LocalType.current.h8, color = LocalColors.current.text)
                        GroupReport.REASONS.forEach { reason ->
                            FillButton(stringResource(reason.label), Modifier.fillMaxWidth(), enabled = !busy) {
                                busy = true
                                scope.launch {
                                    val reply = channel.greport(groupId.hexString, reason.key, "")
                                    busy = false; reporting = false
                                    Toast.makeText(this@GrouplairGroupSettingsActivity, GroupReport.resultText(reply?.status), Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_GROUP = "group"
        private const val EXTRA_ADMIN = "admin"
        private val OPTIONS = listOf(
            GroupDmPolicy.OFF to R.string.grouplair_dm_policy_off,
            GroupDmPolicy.VIPS to R.string.grouplair_dm_policy_vips,
            GroupDmPolicy.MEMBERS to R.string.grouplair_dm_policy_members,
        )

        fun intent(context: Context, groupId: String, isAdmin: Boolean) =
            Intent(context, GrouplairGroupSettingsActivity::class.java).putExtra(EXTRA_GROUP, groupId).putExtra(EXTRA_ADMIN, isAdmin)
    }
}
