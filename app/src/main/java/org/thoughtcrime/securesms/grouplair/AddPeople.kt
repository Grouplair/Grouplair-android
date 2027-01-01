package org.thoughtcrime.securesms.grouplair

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import network.loki.messenger.R
import network.loki.messenger.libsession_util.util.GroupMember
import org.session.libsession.database.StorageProtocol
import org.session.libsession.messaging.groups.GroupManagerV2
import org.session.libsession.utilities.Address
import org.session.libsession.utilities.ConfigFactoryProtocol
import org.session.libsession.utilities.recipients.Recipient
import org.session.libsession.utilities.recipients.RecipientData
import org.session.libsession.utilities.withGroupConfigs
import org.session.libsignal.utilities.AccountId
import org.session.libsignal.utilities.Log
import org.thoughtcrime.securesms.FullComposeScreenLockActivity
import org.thoughtcrime.securesms.conversation.v3.ConversationV3Destination
import org.thoughtcrime.securesms.conversation.v3.settings.ConversationSettingsActivity
import org.thoughtcrime.securesms.preferences.compose.BasePreferenceScreens
import org.thoughtcrime.securesms.ui.components.AccentFillButton
import org.thoughtcrime.securesms.ui.components.FillButton
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType
import org.thoughtcrime.securesms.ui.theme.monospace
import javax.inject.Inject

/** "Add people": only group admins can; hidden ID groups share their join code, other groups invite contacts. */
object AddPeople {
    fun canAdd(recipient: Recipient): Boolean {
        val group = recipient.data as? RecipientData.Group ?: return false
        return canAdd(isAdmin = group.isAdmin, approved = group.approved, gone = group.kicked || group.destroyed)
    }

    fun canAdd(isAdmin: Boolean, approved: Boolean, gone: Boolean): Boolean = isAdmin && approved && !gone

    /** Nobody but us and the bot yet (invited people count as present). */
    fun isEmpty(recipient: Recipient): Boolean {
        val group = recipient.data as? RecipientData.Group ?: return false
        return isEmpty(group.members.map { it.address.address })
    }

    fun isEmpty(memberIds: List<String>): Boolean = memberIds.count { it != GrouplairProtocol.BOT_ID } <= 1

    fun intent(context: Context, group: Address.Group, configs: ConfigFactoryProtocol): Intent {
        if (configs.isGrouplairProtected(group.accountId)) return ShareJoinCodeActivity.intent(context, group.accountId)
        val members = configs.withGroupConfigs(group.accountId) { c -> c.groupMembers.all().map { it.accountId() } }
        return ConversationSettingsActivity.createIntent(context, group, ConversationV3Destination.RouteInviteToGroup(group, members))
    }
}

/**
 * The join code of a group, for its admins. Hidden ID group: inviting contacts directly would expose real IDs, so people join
 * with the code. Own ID group (2026-12-25): the code people can also send to the bot in Session.
 */
@AndroidEntryPoint
class ShareJoinCodeActivity : FullComposeScreenLockActivity() {
    @Inject lateinit var channel: GrouplairBotChannel
    @Inject lateinit var storage: StorageProtocol
    @Inject lateinit var configFactory: ConfigFactoryProtocol
    @Inject lateinit var groupManager: GroupManagerV2

    private val groupId: AccountId get() = AccountId(intent.getStringExtra(EXTRA_GROUP).orEmpty())

    /** Registering again is harmless and returns the existing code. */
    private suspend fun fetchCode(): String? = try {
        val reply = if (promoteBotAgain()) withTimeoutOrNull(PROMOTED_WAIT_MS) { askUntilAdmin(5_000, retryDenied = true, ::register) } else register()
        reply?.takeIf { it.status == "ok" }?.joinCode?.ifBlank { null }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("AddPeople", "Unable to fetch the join code", e)
        null
    }

    private suspend fun register(): GrouplairProtocol.Reply? {
        if (!configFactory.isGrouplairProtected(groupId)) return channel.oregister(groupId.hexString)
        val keys = requireNotNull(storage.getUserED25519KeyPair())
        return channel.gregister(groupId.hexString, GroupIdentity.proof(keys.secretKey.data, groupId, requireNotNull(storage.getUserPublicKey())))
    }

    /** The connection was lost while the group was made: the bot is no admin yet, and without that there is no code. */
    private suspend fun promoteBotAgain(): Boolean {
        val bot = AccountId(GrouplairProtocol.BOT_ID)
        val failed = configFactory.withGroupConfigs(groupId) { c ->
            c.groupMembers.get(bot.hexString)?.let { c.groupMembers.status(it) } == GroupMember.Status.PROMOTION_FAILED
        }
        if (failed) groupManager.promoteMember(groupId, listOf(bot), isRepromote = true)
        return failed
    }

    @Composable
    override fun ComposeContent() {
        val hidden = remember { configFactory.isGrouplairProtected(groupId) }
        var attempt by remember { mutableIntStateOf(0) }
        var busy by remember { mutableStateOf(true) }
        var code by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(attempt) {
            busy = true
            code = fetchCode()
            busy = false
        }

        BasePreferenceScreens(onBack = this::finish, title = stringResource(if (hidden) R.string.grouplair_add_people else R.string.grouplair_join_code)) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(LocalDimensions.current.spacing),
                    verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.spacing),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stringResource(if (hidden) R.string.grouplair_add_people_code_desc else R.string.grouplair_join_code_open_desc), textAlign = TextAlign.Center,
                        style = LocalType.current.base, color = LocalColors.current.textSecondary)
                    val current = code
                    when {
                        busy -> CircularProgressIndicator(color = LocalColors.current.accent)
                        current != null -> {
                            Text(current, style = LocalType.current.h2.monospace(), color = LocalColors.current.text)
                            AccentFillButton(stringResource(R.string.grouplair_share_code), Modifier.fillMaxWidth()) {
                                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(Intent.EXTRA_TEXT, if (hidden) getString(R.string.grouplair_share_code_text, current)
                                        else getString(R.string.grouplair_share_code_text_open, current, GrouplairProtocol.BOT_ID)), null))
                            }
                            FillButton(stringResource(R.string.copy), Modifier.fillMaxWidth()) {
                                getSystemService(android.content.ClipboardManager::class.java)
                                    .setPrimaryClip(android.content.ClipData.newPlainText("code", current))
                                android.widget.Toast.makeText(this@ShareJoinCodeActivity, R.string.copied, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                        else -> {
                            Text(stringResource(R.string.grouplair_add_people_code_failed), textAlign = TextAlign.Center,
                                style = LocalType.current.base, color = LocalColors.current.danger)
                            FillButton(stringResource(R.string.grouplair_try_again), Modifier.fillMaxWidth()) { attempt++ }
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_GROUP = "group"
        private const val PROMOTED_WAIT_MS = 60_000L
        fun intent(context: Context, groupId: AccountId): Intent =
            Intent(context, ShareJoinCodeActivity::class.java).putExtra(EXTRA_GROUP, groupId.hexString)
    }
}
