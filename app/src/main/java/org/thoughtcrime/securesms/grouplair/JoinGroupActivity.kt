package org.thoughtcrime.securesms.grouplair

import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dagger.hilt.android.AndroidEntryPoint
import network.loki.messenger.R
import org.session.libsession.utilities.Address
import org.session.libsignal.utilities.AccountId
import org.thoughtcrime.securesms.FullComposeScreenLockActivity
import org.thoughtcrime.securesms.conversation.v2.ConversationActivityV2
import org.thoughtcrime.securesms.home.HomeActivity
import org.thoughtcrime.securesms.ui.components.AccentFillButton
import org.thoughtcrime.securesms.ui.components.BaseBottomSheet
import org.thoughtcrime.securesms.ui.components.SessionOutlinedTextField
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalType

/** Opened by the Join button on grouplair.com. Nothing happens without a tap: any website can open such a link. */
@AndroidEntryPoint
class JoinGroupActivity : FullComposeScreenLockActivity() {
    private val viewModel: JoinGroupViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // The colour theme is put on top of the manifest theme and would make the window opaque (black) again
        theme.applyStyle(R.style.ThemeOverlay_Grouplair_Translucent, true)
        window.setFormat(PixelFormat.TRANSLUCENT)
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        viewModel.open(JoinLink.codeFrom(intent?.dataString))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.open(JoinLink.codeFrom(intent.dataString))
    }

    private fun openChat(group: AccountId) {
        startActivities(arrayOf(
            Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            ConversationActivityV2.createIntent(this, Address.Group(group)),
        ))
        finish()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun ComposeContent() {
        val s by viewModel.state.collectAsState()
        BaseBottomSheet(sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), onDismissRequest = this::finish) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    s.code == null -> {
                        Body(stringResource(R.string.sucsession_join_unknown))
                        AccentFillButton(stringResource(R.string.close), Modifier.fillMaxWidth()) { finish() }
                    }
                    s.loading -> CircularProgressIndicator(Modifier.padding(vertical = 60.dp), color = LocalColors.current.accent)
                    s.finished -> Finished(s)
                    else -> Ask(s)
                }
            }
        }
    }

    @Composable
    private fun Ask(s: JoinGroupViewModel.UiState) {
        val group = s.group
        Tile(group?.id ?: 0, s.name)
        Title(group?.name ?: stringResource(R.string.grouplair_join_sheet_unlisted))
        if (group != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(pluralStringResource(R.plurals.grouplair_members, group.members, group.members), style = LocalType.current.base, color = LocalColors.current.textSecondary)
                if (group.isAdult) Text("18+", style = LocalType.current.small, fontWeight = FontWeight.Bold, color = LocalColors.current.accentText)
            }
            if (group.description.isNotBlank()) Text(group.description, style = LocalType.current.base, color = LocalColors.current.text,
                textAlign = TextAlign.Center, maxLines = 6, overflow = TextOverflow.Ellipsis)
        } else Body(stringResource(R.string.grouplair_join_sheet_unlisted_desc))

        if (s.answered) Text(
            if (s.status == "ratelimited" && s.retryAfter > 0) JoinResultText.cooldown(this, s.retryAfter) else stringResource(JoinResultText.messageFor(s.status)),
            style = LocalType.current.base, color = LocalColors.current.danger, textAlign = TextAlign.Center)
        if (s.busy) {
            CircularProgressIndicator(Modifier.padding(6.dp), color = LocalColors.current.accent)
            Body(stringResource(R.string.grouplair_join_sheet_busy))
        } else AccentFillButton(stringResource(R.string.grouplair_join_sheet_button), Modifier.fillMaxWidth().padding(top = 6.dp), onClick = viewModel::join)

        if (s.canPickName && !s.busy) PickName(s)
        Text(
            stringResource(when { group == null -> R.string.grouplair_join_id_notice; group.hidesIds -> R.string.grouplair_join_sheet_hidden; else -> R.string.grouplair_join_sheet_visible }),
            style = LocalType.current.small, color = LocalColors.current.textSecondary, textAlign = TextAlign.Center)
    }

    @Composable
    private fun PickName(s: JoinGroupViewModel.UiState) {
        var editing by rememberSaveable { mutableStateOf(false) }
        if (editing) SessionOutlinedTextField(text = s.selfName, onChange = viewModel::onSelfName, placeholder = stringResource(R.string.grouplair_self_name_hint),
            singleLine = true, enabled = !s.busy, modifier = Modifier.fillMaxWidth())
        else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.grouplair_join_sheet_as, s.accountName), style = LocalType.current.base, color = LocalColors.current.textSecondary)
            Text(stringResource(R.string.grouplair_join_sheet_change), style = LocalType.current.base, fontWeight = FontWeight.Bold, color = LocalColors.current.accentText,
                modifier = Modifier.clickable(enabled = !s.busy) { editing = true })
        }
    }

    @Composable
    private fun Finished(s: JoinGroupViewModel.UiState) {
        val chat = s.chat
        Tile(s.group?.id ?: 0, s.name)
        Title(stringResource(when {
            chat != null -> R.string.grouplair_join_sheet_in
            s.status == "pending" -> R.string.grouplair_join_sheet_asked
            else -> R.string.grouplair_join_sheet_adding
        }))
        when {
            chat != null -> {
                Body(stringResource(R.string.grouplair_join_sheet_in_desc, s.name))
                AccentFillButton(stringResource(R.string.grouplair_join_sheet_open), Modifier.fillMaxWidth().padding(top = 6.dp)) { openChat(chat) }
            }
            else -> {
                Body(stringResource(JoinResultText.messageFor(s.status), s.name))
                // The invite is on its way; the button changes to "Open chat" as soon as it is here
                if (s.status == "invited" && s.group != null) CircularProgressIndicator(Modifier.padding(6.dp), color = LocalColors.current.accent)
                AccentFillButton(stringResource(R.string.sucsession_join_done), Modifier.fillMaxWidth().padding(top = 6.dp)) { finish() }
            }
        }
    }

    @Composable
    private fun Title(text: String) = Text(text, style = LocalType.current.h4, color = LocalColors.current.text, textAlign = TextAlign.Center)

    @Composable
    private fun Body(text: String) = Text(text, style = LocalType.current.base, color = LocalColors.current.textSecondary, textAlign = TextAlign.Center)

    @Composable
    private fun Tile(id: Int, name: String) = Box(
        Modifier.size(76.dp).clip(RoundedCornerShape(22.dp)).background(VipGradient.tile(id)), contentAlignment = Alignment.Center
    ) {
        Text(name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "#", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
    }
}
