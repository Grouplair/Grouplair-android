package org.thoughtcrime.securesms.grouplair.bot

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import network.loki.messenger.R
import org.thoughtcrime.securesms.ui.CategoryCell
import org.thoughtcrime.securesms.ui.Cell
import org.thoughtcrime.securesms.ui.Divider
import org.thoughtcrime.securesms.ui.GetString
import org.thoughtcrime.securesms.ui.components.BorderlessButton
import org.thoughtcrime.securesms.ui.components.FillButton
import org.thoughtcrime.securesms.ui.components.SessionOutlinedTextField
import org.thoughtcrime.securesms.ui.dialog.AlertDialog
import org.thoughtcrime.securesms.ui.dialog.DialogButtonData
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType

/** Asks "are you sure" in the app's own style. */
@Composable
fun BotConfirm(title: String, text: String, @StringRes yes: Int, onDismiss: () -> Unit, onYes: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, title = title, text = text,
    buttons = listOf(DialogButtonData(GetString(yes), color = LocalColors.current.danger, onClick = onYes), DialogButtonData(GetString(R.string.cancel))))

@Composable
private fun PlainRow(title: String, subtitle: String = "", color: Color = LocalColors.current.text, end: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clickable(enabled = onClick != null) { onClick?.invoke() }.padding(horizontal = LocalDimensions.current.smallSpacing, vertical = LocalDimensions.current.xsSpacing),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = LocalType.current.h8, color = color)
            if (subtitle.isNotBlank()) Text(subtitle, style = LocalType.current.small, color = LocalColors.current.textSecondary)
        }
        end?.invoke()
    }
}

@Composable
private fun Hint(text: String) = Text(text, Modifier.fillMaxWidth().padding(LocalDimensions.current.smallSpacing), style = LocalType.current.base, color = LocalColors.current.textSecondary)

@Composable
private fun Loading() = CircularProgressIndicator(color = LocalColors.current.accent)

private fun ago(ts: Long): String = DateUtils.getRelativeTimeSpanString(ts, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()

// ---------------------------------------------------------------- members

enum class MemberOption(@StringRes val label: Int, val action: String, val minutes: Int? = null, @StringRes val confirm: Int? = null, val danger: Boolean = false) {
    WARN(R.string.sucsession_mod_warn, "warn"),
    CLEAR(R.string.grouplair_bot_clear_warnings, "resetwarns"),
    TIMEOUT_30M(R.string.sucsession_mod_timeout_30m, "timeout", 30),
    TIMEOUT_2H(R.string.sucsession_mod_timeout_2h, "timeout", 120),
    TIMEOUT_1D(R.string.sucsession_mod_timeout_1d, "timeout", 1440),
    MUTE(R.string.grouplair_bot_mute, "mute_member"),
    UNMUTE(R.string.grouplair_bot_unmute, "unmute_member"),
    KICK(R.string.sucsession_mod_kick, "kick", confirm = R.string.grouplair_bot_kick_sure, danger = true),
    BAN(R.string.sucsession_mod_ban, "ban", confirm = R.string.grouplair_bot_ban_sure, danger = true),
    PROMOTE(R.string.grouplair_bot_make_admin, "promote", confirm = R.string.grouplair_bot_make_admin_sure, danger = true);

    companion object {
        /** What this person may do to [m]: admins and the bot are left alone, and only what makes sense now. */
        fun of(g: BotGroup, m: BotMember): List<MemberOption> = if (m.admin || m.bot || m.pending) emptyList() else entries.filter { o ->
            when (o) {
                CLEAR -> m.warnings > 0 && "warn" in g.actions
                UNMUTE -> m.muted && o.action in g.actions
                MUTE, TIMEOUT_30M, TIMEOUT_2H, TIMEOUT_1D -> !m.muted && g.botAdmin && o.action in g.actions
                PROMOTE -> g.isAdmin && g.botAdmin
                WARN -> o.action in g.actions
                KICK, BAN -> g.botAdmin && o.action in g.actions
            }
        }
    }
}

@Composable
fun BotPeople(state: BotAdminViewModel.UiState, vm: BotAdminViewModel) {
    val g = state.group
    val data = state.data["members"] ?: return Loading()
    val all = remember(data) { BotMember.parseAll(data).filterNot { it.bot } }
    var query by rememberSaveable { mutableStateOf("") }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var sure by rememberSaveable { mutableStateOf<MemberOption?>(null) }
    var rights by rememberSaveable { mutableStateOf<String?>(null) }
    val mods = g.moderators.associateBy { it.id }
    val list = all.filter { query.isBlank() || it.shown.contains(query.trim(), true) || it.id.startsWith(query.trim(), true) }

    Column(verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.smallSpacing)) {
        SessionOutlinedTextField(text = query, onChange = { query = it }, placeholder = stringResource(R.string.grouplair_bot_search_member), singleLine = true, showClear = true, modifier = Modifier.fillMaxWidth())
        if (list.isEmpty()) Hint(stringResource(R.string.grouplair_bot_nobody)) else Cell { Column {
            list.forEachIndexed { i, m ->
                if (i > 0) Divider()
                PlainRow(m.shown, memberLine(m, mods[m.id] != null), onClick = if (state.saving) null else ({ openId = m.id }))
            }
        } }
        val bans = state.data["bans"]?.list("bans").orEmpty().mapNotNull { it as? JsonObject }
        if (bans.isNotEmpty()) CategoryCell(title = stringResource(R.string.grouplair_bot_banned)) { Column {
            bans.forEachIndexed { i, b ->
                if (i > 0) Divider()
                val p = b["person"] as? JsonObject
                PlainRow(p?.text("name").orEmpty().ifEmpty { BotMember.shortId(p?.text("id").orEmpty()) }, ago(b.long("ts")), end = {
                    BorderlessButton(stringResource(R.string.grouplair_bot_unban), color = LocalColors.current.accent) { if (!state.saving) vm.perform("ban.remove", mapOf("item" to JsonPrimitive(b.long("id"))), "bans") }
                })
            }
        } }
    }

    val m = all.firstOrNull { it.id == openId } ?: return
    val asking = sure
    when {
        asking != null -> BotConfirm(stringResource(asking.label), stringResource(asking.confirm!!, m.shown), R.string.yes, { sure = null; openId = null }) { vm.memberAction(m.id, asking.action) }
        rights == m.id -> RightsDialog(m.shown, mods[m.id]?.perms.orEmpty(), g.modPerms, { rights = null; openId = null }) { vm.setModerator(m.id, m.name, it) }
        else -> AlertDialog(onDismissRequest = { openId = null }, title = m.shown, text = memberLine(m, mods[m.id] != null).ifBlank { null }, showCloseButton = true, content = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                val options = MemberOption.of(g, m)
                options.forEach { o -> PlainRow(stringResource(o.label), color = if (o.danger) LocalColors.current.danger else LocalColors.current.text) {
                    if (o.confirm != null) sure = o else { openId = null; vm.memberAction(m.id, o.action, o.minutes) }
                } }
                if (g.isAdmin && !m.admin && !m.pending) PlainRow(stringResource(if (mods[m.id] == null) R.string.grouplair_bot_make_mod else R.string.grouplair_bot_change_rights)) { rights = m.id }
                if (options.isEmpty() && (m.admin || m.pending)) Hint(stringResource(if (m.admin) R.string.grouplair_bot_admins_exempt else R.string.grouplair_bot_pending_info))
            }
        })
    }
}

@Composable
private fun memberLine(m: BotMember, moderator: Boolean): String = buildList {
    if (m.admin) add(stringResource(R.string.grouplair_bot_tag_admin))
    if (moderator) add(stringResource(R.string.grouplair_bot_tag_mod))
    if (m.pending) add(stringResource(R.string.grouplair_bot_tag_pending))
    if (m.muted) add(if (m.mutedUntil == 0L) stringResource(R.string.grouplair_bot_tag_muted) else stringResource(R.string.grouplair_bot_tag_muted_until, DateUtils.formatDateTime(androidx.compose.ui.platform.LocalContext.current, m.mutedUntil, DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL)))
    if (m.warnings > 0) add(stringResource(R.string.grouplair_bot_tag_warnings, m.warnings))
    if (m.lastAt > 0) add(stringResource(R.string.grouplair_bot_tag_active, ago(m.lastAt)))
}.joinToString(", ")

// ---------------------------------------------------------------- moderators

private val RIGHTS = mapOf("warn" to R.string.grouplair_bot_right_warn, "delete" to R.string.grouplair_bot_right_delete, "timeout" to R.string.grouplair_bot_right_timeout,
    "kick" to R.string.grouplair_bot_right_kick, "ban" to R.string.grouplair_bot_right_ban, "mute" to R.string.grouplair_bot_right_mute, "tagall" to R.string.grouplair_bot_right_tagall,
    "rules" to R.string.grouplair_bot_right_rules, "settings" to R.string.grouplair_bot_right_settings)

@Composable
fun RightsDialog(name: String, current: List<String>, available: List<String>, onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    var chosen by remember { mutableStateOf(current.ifEmpty { listOf("warn", "delete", "timeout") }.toSet()) }
    AlertDialog(onDismissRequest = onDismiss, title = name, text = stringResource(R.string.grouplair_bot_rights_text),
        buttons = listOf(DialogButtonData(GetString(R.string.save), enabled = chosen.isNotEmpty(), onClick = { if (chosen != current.toSet()) onSave(RIGHTS.keys.filter { it in chosen }) }), DialogButtonData(GetString(R.string.cancel))),
        content = {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                RIGHTS.filter { it.key in available }.forEach { (perm, label) ->
                    val flip = { chosen = if (perm in chosen) chosen - perm else chosen + perm }
                    PlainRow(stringResource(label), end = {
                        Checkbox(checked = perm in chosen, onCheckedChange = { flip() }, colors = CheckboxDefaults.colors(checkedColor = LocalColors.current.accent))
                    }, onClick = flip)
                }
            }
        })
}

@Composable
fun BotModerators(state: BotAdminViewModel.UiState, vm: BotAdminViewModel, openMembers: () -> Unit) {
    val g = state.group
    var edit by rememberSaveable { mutableStateOf<String?>(null) }
    var remove by rememberSaveable { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.smallSpacing)) {
        Hint(stringResource(R.string.grouplair_bot_mods_info))
        if (g.moderators.isNotEmpty()) Cell { Column {
            g.moderators.forEachIndexed { i, m ->
                if (i > 0) Divider()
                PlainRow(m.name.ifEmpty { BotMember.shortId(m.id) }, m.perms.mapNotNull { RIGHTS[it] }.map { stringResource(it) }.joinToString(", "), end = {
                    BorderlessButton(stringResource(R.string.remove), color = LocalColors.current.danger) { if (!state.saving) remove = m.id }
                }, onClick = if (state.saving) null else ({ edit = m.id }))
            }
        } }
        FillButton(stringResource(R.string.grouplair_bot_add_mod), Modifier.fillMaxWidth(), enabled = !state.saving, onClick = openMembers)
    }
    g.moderators.firstOrNull { it.id == edit }?.let { m -> RightsDialog(m.name.ifEmpty { BotMember.shortId(m.id) }, m.perms, g.modPerms, { edit = null }) { vm.setModerator(m.id, m.name, it) } }
    g.moderators.firstOrNull { it.id == remove }?.let { m ->
        BotConfirm(stringResource(R.string.grouplair_bot_mod_remove), stringResource(R.string.grouplair_bot_mod_remove_sure, m.name.ifEmpty { BotMember.shortId(m.id) }), R.string.remove, { remove = null }) { vm.setModerator(m.id, m.name, emptyList()) }
    }
}

// ---------------------------------------------------------------- activity

private val LOG = mapOf("word_filter" to R.string.grouplair_bot_log_word, "anti_link" to R.string.grouplair_bot_log_link, "message_type" to R.string.grouplair_bot_log_type, "spam" to R.string.grouplair_bot_log_spam,
    "new_member_wait" to R.string.grouplair_bot_log_wait, "warn" to R.string.grouplair_bot_log_warn, "reset_warnings" to R.string.grouplair_bot_log_reset, "timeout" to R.string.grouplair_bot_log_timeout,
    "untimeout" to R.string.grouplair_bot_log_untimeout, "kick" to R.string.grouplair_bot_log_kick, "ban" to R.string.grouplair_bot_log_ban, "unban" to R.string.grouplair_bot_log_unban,
    "delete" to R.string.grouplair_bot_log_delete, "mute" to R.string.grouplair_bot_log_mute, "unmute" to R.string.grouplair_bot_log_unmute, "sleep_on" to R.string.grouplair_bot_log_sleep_on,
    "sleep_off" to R.string.grouplair_bot_log_sleep_off, "sleep" to R.string.grouplair_bot_log_sleep, "settings" to R.string.grouplair_bot_log_settings, "message" to R.string.grouplair_bot_log_message,
    "scheduled" to R.string.grouplair_bot_log_scheduled, "join_request" to R.string.grouplair_bot_log_join, "approval" to R.string.grouplair_bot_log_approval, "report" to R.string.grouplair_bot_log_report,
    "captcha" to R.string.grouplair_bot_captcha, "raid" to R.string.grouplair_bot_log_raid, "promote" to R.string.grouplair_bot_log_promote, "invite" to R.string.grouplair_bot_log_invite,
    "joined" to R.string.grouplair_bot_log_bot_joined, "promoted" to R.string.grouplair_bot_log_bot_admin, "left" to R.string.grouplair_bot_log_bot_left)

@Composable
private fun logTitle(type: String): String = LOG[type]?.let { stringResource(it) } ?: type.replace('_', ' ').replaceFirstChar { it.uppercase() }

@Composable
fun BotActivityLog(state: BotAdminViewModel.UiState, vm: BotAdminViewModel) {
    var tab by rememberSaveable { mutableStateOf("log") }
    var undo by rememberSaveable { mutableStateOf<Long?>(null) }
    val g = state.group
    Column(verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.smallSpacing)) {
        if (g.canManage) Row(horizontalArrangement = Arrangement.spacedBy(LocalDimensions.current.xsSpacing)) {
            listOf("log" to R.string.grouplair_bot_tab_log, "history" to R.string.grouplair_bot_tab_changes, "stats" to R.string.grouplair_bot_tab_numbers).forEach { (key, label) ->
                BotChip(selected = tab == key, onClick = { tab = key }, label = { Text(stringResource(label)) })
            }
        }
        val data = state.data[tab]
        when {
            data == null -> Loading()
            tab == "log" -> {
                val rows = data.list("log").mapNotNull { it as? JsonObject }
                if (rows.isEmpty()) return@Column Hint(stringResource(R.string.grouplair_bot_log_empty))
                Cell { Column {
                    rows.forEachIndexed { i, r ->
                        if (i > 0) Divider()
                        fun person(key: String) = (r[key] as? JsonObject)?.let { p -> p.text("name").ifEmpty { BotMember.shortId(p.text("id")) } }.orEmpty()
                        val target = person("target"); val by = person("by")
                        PlainRow(logTitle(r.text("type")) + if (target.isNotBlank()) ": $target" else "",
                            listOf(r.text("detail").take(140).takeUnless { it.startsWith("Settings changed in") }.orEmpty(), if (by.isBlank()) "" else stringResource(R.string.grouplair_bot_log_by, by), ago(r.long("ts"))).filter { it.isNotBlank() }.joinToString("\n"))
                    }
                } }
                if (rows.size % 50 == 0) FillButton(stringResource(R.string.grouplair_bot_more), Modifier.fillMaxWidth(), onClick = vm::moreLog)
            }
            tab == "history" -> {
                val rows = data.list("history").mapNotNull { it as? JsonObject }
                if (rows.isEmpty()) return@Column Hint(stringResource(R.string.grouplair_bot_no_changes))
                Cell { Column {
                    rows.forEachIndexed { i, h ->
                        if (i > 0) Divider()
                        val what = h.list("changes").mapNotNull { it as? JsonObject }.map { changeText(it) }.distinct()
                        PlainRow(h.text("by").substringBefore(" ("), (what.take(6) + listOfNotNull(if (what.size > 6) "…" else null) + ago(h.long("ts"))).joinToString("\n"), end = if (!g.isAdmin) null else ({
                            BorderlessButton(stringResource(R.string.grouplair_bot_undo), color = LocalColors.current.accent) { if (!state.saving) undo = h.long("id") }
                        }))
                    }
                } }
            }
            else -> {
                val series = data.list("series").mapNotNull { it as? JsonObject }
                Cell { Column {
                    PlainRow(stringResource(R.string.grouplair_bot_num_messages), end = { Number(series.sumOf { it.int("messages") }) }); Divider()
                    PlainRow(stringResource(R.string.grouplair_bot_num_joins), end = { Number(series.sumOf { it.int("joins") }) }); Divider()
                    PlainRow(stringResource(R.string.grouplair_bot_num_leaves), end = { Number(series.sumOf { it.int("leaves") }) })
                } }
                val actions = (data["actions"] as? JsonObject).orEmpty()
                if (actions.isNotEmpty()) CategoryCell(title = stringResource(R.string.grouplair_bot_num_actions)) { Column {
                    actions.keys.forEachIndexed { i, k -> if (i > 0) Divider(); PlainRow(logTitle(k), end = { Number(JsonObject(actions).int(k)) }) }
                } }
                val top = data.list("top").mapNotNull { it as? JsonObject }
                if (top.isNotEmpty()) CategoryCell(title = stringResource(R.string.grouplair_bot_num_top)) { Column {
                    top.forEachIndexed { i, t -> if (i > 0) Divider(); PlainRow(t.text("name").ifEmpty { BotMember.shortId(t.text("id")) }, end = { Number(t.int("messages")) }) }
                } }
                Hint(stringResource(R.string.grouplair_bot_num_period))
            }
        }
    }
    undo?.let { id -> BotConfirm(stringResource(R.string.grouplair_bot_undo), stringResource(R.string.grouplair_bot_undo_sure), R.string.grouplair_bot_undo, { undo = null }) {
        vm.perform("history.restore", mapOf("item" to JsonPrimitive(id)), "history", "log")
    } }
}

@Composable
private fun Number(n: Int) = Text("$n", style = LocalType.current.h8, color = LocalColors.current.accent)

object BotChanges {
    /** The line on a settings page this change belongs to; a detail without its own line belongs to its nearest part. */
    fun titleOf(path: String): Int? {
        if (path == "active") return R.string.grouplair_bot_title
        if (path == "moderators" || path.startsWith("moderators.")) return R.string.grouplair_bot_moderators
        val rows = BotPage.entries.flatMap { it.sections }.flatMap { it.rows }
        rows.firstOrNull { path == it.path || path.startsWith(it.path + ".") }?.let { return it.title }
        if (path.startsWith("bans.")) return R.string.grouplair_bot_log_ban
        var part = path.substringBeforeLast('.', "")
        while (part.isNotEmpty()) {
            (rows.firstOrNull { it.path == "$part.enabled" } ?: rows.firstOrNull { it.path.startsWith("$part.") })?.let { return it.title }
            part = part.substringBeforeLast('.', "")
        }
        return null
    }
}

@Composable
private fun changeText(c: JsonObject): String {
    val path = c.text("path")
    val title = BotChanges.titleOf(path)?.let { stringResource(it) } ?: stringResource(R.string.grouplair_bot_other_setting)
    val to: JsonElement? = c["to"]
    val row = BotPage.entries.flatMap { it.sections }.flatMap { it.rows }.firstOrNull { it.path == path }
    val value = when {
        to is JsonPrimitive && to !is JsonNull && to.booleanOrNull != null -> stringResource(if (to.booleanOrNull == true) R.string.grouplair_bot_val_on else R.string.grouplair_bot_val_off)
        row is BotSetting.Choice -> BotOptions.selected(row.options, to)?.let { stringResource(it.label) }.orEmpty()
        else -> stringResource(R.string.grouplair_bot_val_changed)
    }
    return if (value.isBlank()) title else "$title: $value"
}

// ---------------------------------------------------------------- quick setup

@Composable
fun BotQuickSetup(state: BotAdminViewModel.UiState, vm: BotAdminViewModel, others: List<BotGroupRow>?) {
    var template by rememberSaveable { mutableStateOf<BotTemplate?>(null) }
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.smallSpacing)) {
        CategoryCell(title = stringResource(R.string.grouplair_bot_setup_kind)) { Column {
            BotTemplate.entries.forEachIndexed { i, t -> if (i > 0) Divider(); PlainRow(stringResource(t.title), stringResource(t.desc), onClick = if (state.saving) null else ({ template = t })) }
        } }
        if (others == null) Loading() else if (others.isNotEmpty()) CategoryCell(title = stringResource(R.string.grouplair_bot_setup_copy)) { Column {
            others.forEachIndexed { i, o -> if (i > 0) Divider(); PlainRow(o.name, onClick = if (state.saving) null else ({ source = o.id })) }
        } }
    }
    template?.let { t -> BotConfirm(stringResource(t.title), stringResource(R.string.grouplair_bot_setup_sure), R.string.grouplair_bot_setup_yes, { template = null }) { vm.applyTemplate(t) } }
    others?.firstOrNull { it.id == source }?.let { o -> BotConfirm(o.name, stringResource(R.string.grouplair_bot_copy_sure), R.string.grouplair_bot_setup_yes, { source = null }) { vm.copyFrom(o) } }
}
