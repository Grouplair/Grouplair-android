package org.thoughtcrime.securesms.grouplair.bot

import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonPrimitive
import network.loki.messenger.R
import org.thoughtcrime.securesms.FullComposeScreenLockActivity
import org.thoughtcrime.securesms.preferences.compose.BasePreferenceScreens
import org.thoughtcrime.securesms.ui.Cell
import org.thoughtcrime.securesms.ui.Divider
import org.thoughtcrime.securesms.ui.components.AccentFillButton
import org.thoughtcrime.securesms.ui.components.FillButton
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType
import javax.inject.Inject

/** Grouplair: everything about the moderation bot in one group (used to be on bot.grouplair.com). */
@AndroidEntryPoint
class BotAdminActivity : FullComposeScreenLockActivity() {
    private val viewModel: BotAdminViewModel by viewModels()
    private val groups: BotGroupsViewModel by viewModels()
    @Inject lateinit var notifier: BotEventNotifier
    private val groupId: String get() = intent.getStringExtra(BotAdminViewModel.EXTRA_GROUP).orEmpty()

    @Composable
    override fun ComposeContent() {
        val state by viewModel.state.collectAsState()
        // "" = main screen, "inbox", or the name of a settings page
        var screen by rememberSaveable { mutableStateOf(if (intent.getBooleanExtra(EXTRA_INBOX, false)) INBOX else "") }
        val page = BotPage.entries.firstOrNull { it.name == screen }
        val list = Lists.entries.firstOrNull { it.name == screen }
        var schedule by remember { mutableStateOf<BotSchedule?>(null) }
        val others by groups.state.collectAsState()
        val back = { if (schedule != null) schedule = null else screen = "" }
        BackHandler(enabled = screen.isNotEmpty(), onBack = back)
        LaunchedEffect(state.notice) {
            state.notice?.let {
                Toast.makeText(this@BotAdminActivity, noticeText(it), Toast.LENGTH_LONG).show()
                viewModel.noticeShown()
            }
        }
        LaunchedEffect(screen, state.load) {
            if (state.load != BotAdminViewModel.Load.READY) return@LaunchedEffect
            if (screen == INBOX) { viewModel.loadInbox(); notifier.clear(groupId) }
            if (list == Lists.SETUP) groups.load()
            list?.ops(state.group)?.let { if (it.isNotEmpty()) viewModel.fetch(*it.toTypedArray()) }
        }

        // Only when it takes a while: most changes are saved within half a second
        var slow by remember { mutableStateOf(false) }
        val busy = state.saving || state.busyItem != null
        LaunchedEffect(busy) { slow = false; if (busy) { delay(700); slow = true } }

        Box(Modifier.fillMaxSize()) {
        BasePreferenceScreens(
            onBack = { if (screen.isEmpty()) finish() else back() },
            title = stringResource(page?.title ?: list?.title ?: if (screen == INBOX) R.string.grouplair_bot_inbox else R.string.grouplair_bot_title),
        ) {
            when {
                state.load == BotAdminViewModel.Load.LOADING -> item { CircularProgressIndicator(color = LocalColors.current.accent) }
                state.load != BotAdminViewModel.Load.READY -> problem(state.load)
                screen == INBOX -> inbox(state)
                page != null -> settings(page, state)
                list != null -> item {
                    when (list) {
                        Lists.MEMBERS -> BotPeople(state, viewModel)
                        Lists.MODERATORS -> BotModerators(state, viewModel) { screen = Lists.MEMBERS.name }
                        Lists.SCHEDULES -> BotSchedules(state, viewModel, schedule) { schedule = it }
                        Lists.ACTIVITY -> BotActivityLog(state, viewModel)
                        Lists.SETUP -> BotQuickSetup(state, viewModel, others.groups?.filter { it.id != groupId && it.role != "moderator" } ?: if (others.failed) emptyList() else null)
                    }
                }
                else -> main(state) { screen = it }
            }
        }
        if (slow) CircularProgressIndicator(Modifier.align(Alignment.Center), color = LocalColors.current.accent)
        }
    }

    private fun LazyListScope.problem(load: BotAdminViewModel.Load) = item {
        Column(Modifier.fillMaxWidth().padding(LocalDimensions.current.spacing), verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.smallSpacing)) {
            Info(if (load == BotAdminViewModel.Load.OFFLINE) R.string.grouplair_bot_offline else R.string.grouplair_bot_no_access)
            AccentFillButton(stringResource(R.string.retry), Modifier.fillMaxWidth(), onClick = viewModel::reload)
        }
    }

    private fun LazyListScope.main(state: BotAdminViewModel.UiState, open: (String) -> Unit) {
        val g = state.group
        val free = !state.saving
        item {
            Block {
                BotRow(R.drawable.ic_bot, stringResource(if (g.active) R.string.grouplair_bot_on else R.string.grouplair_bot_off),
                    stringResource(if (g.botAdmin) R.string.grouplair_bot_is_admin else R.string.grouplair_bot_not_admin),
                    enabled = free && g.canManage, checked = g.active) { viewModel.change("active", JsonPrimitive(!g.active)) }
            }
        }
        if (g.role.isNotEmpty()) item {
            Block { BotRow(R.drawable.ic_inbox, stringResource(R.string.grouplair_bot_inbox), stringResource(R.string.grouplair_bot_inbox_empty).takeIf { g.open == 0 }, count = g.open) { open(INBOX) } }
        }
        if ("mute_group" in g.actions) item {
            Block {
                BotRow(R.drawable.ic_volume_off, stringResource(R.string.grouplair_bot_muted), null, enabled = free && g.botAdmin, checked = g.muted) {
                    viewModel.groupAction(if (g.muted) "unmute_group" else "mute_group")
                }
                Divider()
                BotRow(R.drawable.ic_moon, stringResource(R.string.grouplair_bot_sleep), stringResource(R.string.grouplair_bot_sleep_desc), enabled = free && (g.botAdmin || g.sleeping), checked = g.sleeping) {
                    viewModel.groupAction(if (g.sleeping) "wake" else "sleep")
                }
            }
        }
        val pages = BotPage.entries.filter { it.visible(g).isNotEmpty() }
        if (pages.isNotEmpty()) item {
            Block {
                pages.forEachIndexed { i, p ->
                    if (i > 0) Divider()
                    BotRow(pageIcon(p), stringResource(p.title), summary(p, g)) { open(p.name) }
                }
            }
        }
        val lists = Lists.entries.filter { it.allowed(g) }
        if (lists.isNotEmpty()) item {
            Block {
                lists.forEachIndexed { i, l ->
                    if (i > 0) Divider()
                    val sub = when (l) {
                        Lists.MEMBERS -> "${g.members}"
                        Lists.MODERATORS -> if (g.moderators.isEmpty()) stringResource(R.string.grouplair_bot_none) else "${g.moderators.size}"
                        Lists.SCHEDULES -> stringResource(R.string.grouplair_bot_schedules_desc)
                        Lists.ACTIVITY -> stringResource(if (g.canManage) R.string.grouplair_bot_activity_desc else R.string.grouplair_bot_activity_desc_log)
                        Lists.SETUP -> stringResource(R.string.grouplair_bot_setup_desc)
                    }
                    BotRow(l.icon, stringResource(l.title), sub) { open(l.name) }
                }
            }
        }
        if (g.canManage && !g.active) item { Info(R.string.grouplair_bot_off_info) }
    }

    @Composable
    private fun summary(page: BotPage, g: BotGroup): String {
        fun on(vararg p: Pair<String, Int>) = p.filter { g.isOn(it.first) }.map { it.second }
        val parts = when (page) {
            BotPage.FILTERS -> on("antiLink.enabled" to R.string.grouplair_bot_links, "wordFilter.enabled" to R.string.grouplair_bot_words,
                "spam.enabled" to R.string.grouplair_bot_spam, "messageTypes.enabled" to R.string.grouplair_bot_types)
            BotPage.NEW_MEMBERS -> on("newMembers.joinApproval" to R.string.grouplair_bot_sum_approval, "newMembers.captcha.enabled" to R.string.grouplair_bot_sum_captcha,
                "newMembers.waits.enabled" to R.string.grouplair_bot_waits, "welcome.enabled" to R.string.grouplair_bot_welcome)
            BotPage.RULES -> if (g.string("rules").isBlank()) listOf(R.string.grouplair_bot_rules_none) else listOf(if (g.isOn("rulesOnJoin.enabled")) R.string.grouplair_bot_sum_rules_join else R.string.grouplair_bot_sum_rules)
            BotPage.WARNINGS -> on("warnings.autoKick" to R.string.grouplair_bot_auto_kick)
        }
        return if (parts.isEmpty()) stringResource(R.string.grouplair_bot_nothing_on) else parts.map { stringResource(it) }.joinToString(", ")
    }

    private fun LazyListScope.settings(page: BotPage, state: BotAdminViewModel.UiState) {
        val g = state.group
        if (page == BotPage.FILTERS || page == BotPage.WARNINGS) item { Info(R.string.grouplair_bot_admins_exempt) }
        items(page.visible(g), key = { it.title }) { section -> BotSectionCell(section, g, !state.saving, viewModel::change) }
        if (page == BotPage.RULES && g.string("rules").isNotBlank()) item {
            FillButton(stringResource(R.string.grouplair_bot_post_rules), Modifier.fillMaxWidth(), enabled = !state.saving, onClick = viewModel::postRules)
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    private fun LazyListScope.inbox(state: BotAdminViewModel.UiState) {
        val list = state.inbox
        if (list == null) return item { CircularProgressIndicator(color = LocalColors.current.accent) }
        if (list.isEmpty()) return item { Info(R.string.grouplair_bot_inbox_empty) }
        items(list, key = { it.id }) { n ->
            Cell(Modifier.padding(bottom = LocalDimensions.current.smallSpacing)) {
                Column(Modifier.fillMaxWidth().padding(LocalDimensions.current.smallSpacing), verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.xxsSpacing)) {
                    val who = n.targetName.ifEmpty { n.targetId.take(8) + "…" + n.targetId.takeLast(4) }
                    Text(when (n.kind) {
                        "join_request" -> stringResource(R.string.grouplair_bot_item_join, who)
                        "member_approval" -> stringResource(R.string.grouplair_bot_item_approve, who)
                        "report" -> stringResource(R.string.grouplair_bot_item_report, who)
                        else -> n.title
                    }, style = LocalType.current.h8, color = LocalColors.current.text)
                    val text = n.messageText.ifEmpty { if (n.kind == "join_request" || n.kind == "member_approval") "" else n.detail }
                    if (text.isNotBlank()) Text(text, style = LocalType.current.base, color = LocalColors.current.text)
                    Text(DateUtils.getRelativeTimeSpanString(n.ts).toString(), style = LocalType.current.small, color = LocalColors.current.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(LocalDimensions.current.xsSpacing)) {
                        n.actions.mapNotNull { a -> actionText(a)?.let { a to it } }.forEachIndexed { i, (action, label) ->
                            val free = state.busyItem == null
                            if (i == 0) AccentFillButton(stringResource(label), enabled = free) { viewModel.inboxAction(n, action) }
                            else FillButton(stringResource(label), enabled = free) { viewModel.inboxAction(n, action) }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Block(content: @Composable () -> Unit) = Cell(Modifier.padding(bottom = LocalDimensions.current.smallSpacing)) { Column { content() } }

    @Composable
    private fun Info(@StringRes text: Int) = Text(stringResource(text), Modifier.fillMaxWidth().padding(LocalDimensions.current.smallSpacing),
        style = LocalType.current.base, color = LocalColors.current.textSecondary, textAlign = TextAlign.Center)

    private fun pageIcon(p: BotPage) = when (p) {
        BotPage.FILTERS -> R.drawable.ic_shield
        BotPage.NEW_MEMBERS -> R.drawable.ic_user_round_plus
        BotPage.RULES -> R.drawable.ic_book
        BotPage.WARNINGS -> R.drawable.ic_triangle_alert
    }

    @StringRes
    private fun actionText(action: String): Int? = when (action) {
        "approve" -> R.string.grouplair_bot_do_approve
        "reject" -> R.string.grouplair_bot_do_reject
        "delete" -> R.string.grouplair_bot_do_delete
        "warn" -> R.string.sucsession_mod_warn
        "mute" -> R.string.grouplair_bot_do_timeout
        "dismiss" -> R.string.grouplair_bot_do_dismiss
        else -> null
    }

    @StringRes
    private fun noticeText(n: BotAdminViewModel.Notice): Int = when (n) {
        BotAdminViewModel.Notice.OFFLINE -> R.string.grouplair_bot_not_saved
        BotAdminViewModel.Notice.SAVED_BY_OTHER -> R.string.grouplair_bot_other_admin
        BotAdminViewModel.Notice.FAILED -> R.string.sucsession_join_error
        BotAdminViewModel.Notice.DENIED -> R.string.sucsession_mod_denied
        BotAdminViewModel.Notice.NOT_ADMIN -> R.string.sucsession_mod_not_admin
        BotAdminViewModel.Notice.TOO_LONG -> R.string.grouplair_bot_message_too_long
        BotAdminViewModel.Notice.POSTED -> R.string.grouplair_bot_posted
        BotAdminViewModel.Notice.BUSY -> R.string.grouplair_bot_busy
        BotAdminViewModel.Notice.NO_RULES -> R.string.grouplair_bot_rules_none
        BotAdminViewModel.Notice.PROTECTED -> R.string.sucsession_mod_protected
        BotAdminViewModel.Notice.DONE -> R.string.sucsession_mod_done
    }

    /** Pages that show a list from the bot; [ops] = what to ask for. */
    private enum class Lists(@StringRes val title: Int, val icon: Int, val allowed: (BotGroup) -> Boolean, val ops: (BotGroup) -> List<String>) {
        MEMBERS(R.string.grouplair_bot_members, R.drawable.ic_users_round, { it.role.isNotEmpty() }, { listOf("members") + if ("ban" in it.perms) listOf("bans") else emptyList() }),
        MODERATORS(R.string.grouplair_bot_moderators, R.drawable.ic_owner_crown, { it.isAdmin }, { emptyList() }),
        SCHEDULES(R.string.grouplair_bot_schedules, R.drawable.ic_timer, { it.canManage }, { listOf("schedules") }),
        ACTIVITY(R.string.grouplair_bot_activity, R.drawable.ic_layout_dashboard, { it.role.isNotEmpty() }, { listOf("log") + if (it.canManage) listOf("history", "stats") else emptyList() }),
        SETUP(R.string.grouplair_bot_setup, R.drawable.ic_pro_sparkle_custom, { it.canManage }, { emptyList() }),
    }

    companion object {
        private const val INBOX = "inbox"
        private const val EXTRA_INBOX = "inbox"
        /** [asAccount]: a group we only reach as the owner of Grouplair. */
        fun intent(context: Context, groupId: String, asAccount: Boolean = false, inbox: Boolean = false): Intent =
            Intent(context, BotAdminActivity::class.java).putExtra(BotAdminViewModel.EXTRA_GROUP, groupId)
                .putExtra(BotAdminViewModel.EXTRA_ACCOUNT, asAccount).putExtra(EXTRA_INBOX, inbox)
    }
}
