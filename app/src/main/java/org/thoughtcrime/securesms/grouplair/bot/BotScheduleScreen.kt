package org.thoughtcrime.securesms.grouplair.bot

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import kotlinx.serialization.json.JsonPrimitive
import network.loki.messenger.R
import org.thoughtcrime.securesms.ui.Cell
import org.thoughtcrime.securesms.ui.Divider
import org.thoughtcrime.securesms.ui.GetString
import org.thoughtcrime.securesms.ui.RadioOption
import org.thoughtcrime.securesms.ui.SwitchActionRowItem
import org.thoughtcrime.securesms.ui.components.AccentFillButton
import org.thoughtcrime.securesms.ui.components.BorderlessButton
import org.thoughtcrime.securesms.ui.components.DialogTitledRadioButton
import org.thoughtcrime.securesms.ui.components.FillButton
import org.thoughtcrime.securesms.ui.components.SessionOutlinedTextField
import org.thoughtcrime.securesms.ui.dialog.AlertDialog
import org.thoughtcrime.securesms.ui.dialog.DialogButtonData
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone

private val KINDS = listOf("once" to R.string.grouplair_bot_sch_once, "daily" to R.string.grouplair_bot_sch_daily, "weekly" to R.string.grouplair_bot_sch_weekly, "interval" to R.string.grouplair_bot_sch_interval)
private val INTERVALS = listOf(60 to R.string.grouplair_bot_sch_1h, 180 to R.string.grouplair_bot_sch_3h, 360 to R.string.grouplair_bot_sch_6h, 720 to R.string.grouplair_bot_sch_12h)
private val VARS = listOf(BotVar.GROUP, BotVar.COUNT, BotVar.RULES)

object BotTime {
    /** Day (from the date picker, UTC midnight) + time of day on this phone -> moment. */
    fun moment(dayUtcMs: Long, time: String, zone: ZoneId): Long =
        Instant.ofEpochMilli(dayUtcMs).atZone(ZoneOffset.UTC).toLocalDate().atTime(LocalTime.parse(time)).atZone(zone).toInstant().toEpochMilli()

    fun dayOf(at: Long, zone: ZoneId): Long = Instant.ofEpochMilli(at).atZone(zone).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    fun timeOf(at: Long, zone: ZoneId): String = Instant.ofEpochMilli(at).atZone(zone).toLocalTime().let { "%02d:%02d".format(it.hour, it.minute) }
}

@Composable
fun BotSchedules(state: BotAdminViewModel.UiState, vm: BotAdminViewModel, edit: BotSchedule?, onEdit: (BotSchedule?) -> Unit) {
    val data = state.data["schedules"] ?: return CircularProgressIndicator(color = LocalColors.current.accent)
    if (edit != null) return ScheduleEditor(edit, state, vm) { onEdit(null) }
    val list = remember(data) { BotSchedule.parseAll(data) }
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.smallSpacing)) {
        if (list.isEmpty()) Text(stringResource(R.string.grouplair_bot_sch_empty), Modifier.fillMaxWidth().padding(LocalDimensions.current.smallSpacing), style = LocalType.current.base, color = LocalColors.current.textSecondary)
        else Cell { Column {
            list.forEachIndexed { i, s ->
                if (i > 0) Divider()
                val next = when {
                    !s.enabled -> stringResource(R.string.grouplair_bot_sch_off)
                    s.next > 0 -> stringResource(R.string.grouplair_bot_sch_next, DateUtils.formatDateTime(context, s.next, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL))
                    else -> stringResource(R.string.grouplair_bot_sch_done)
                }
                BotRow(R.drawable.ic_timer, BotText.plain(BotText.toEditor(s.text, VARS)).lineSequence().first().take(60), next, enabled = !state.saving) { onEdit(s) }
            }
        } }
        FillButton(stringResource(R.string.grouplair_bot_sch_new), Modifier.fillMaxWidth(), enabled = !state.saving) { onEdit(BotSchedule()) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ScheduleEditor(start: BotSchedule, state: BotAdminViewModel.UiState, vm: BotAdminViewModel, close: () -> Unit) {
    val zone = remember { ZoneId.systemDefault() }
    var s by remember { mutableStateOf(start.copy(text = BotText.toEditor(start.text, VARS), time = if (start.kind == "once" && start.at > 0) BotTime.timeOf(start.at, zone) else start.time)) }
    var day by remember { mutableStateOf(BotTime.dayOf(if (start.at > 0) start.at else System.currentTimeMillis(), zone)) }
    var pick by remember { mutableStateOf("") }
    val context = LocalContext.current
    val max = state.group.maxMessage - 200
    val once = BotTime.moment(day, s.time, zone)
    val problem = when {
        s.text.isBlank() -> R.string.grouplair_bot_sch_no_text
        s.kind == "weekly" && s.days.isEmpty() -> R.string.grouplair_bot_sch_no_day
        s.kind == "once" && s.enabled && once <= System.currentTimeMillis() -> R.string.grouplair_bot_sch_past
        else -> null
    }
    Column(verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.smallSpacing)) {
        SessionOutlinedTextField(text = s.text, onChange = { s = s.copy(text = it) }, placeholder = stringResource(R.string.grouplair_bot_sch_text), minLines = 3, modifier = Modifier.fillMaxWidth(),
            error = if (s.text.length > max) stringResource(R.string.grouplair_bot_too_long, max) else null)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(LocalDimensions.current.xxsSpacing)) {
            VARS.forEach { v -> BotChip(selected = false, onClick = { s = s.copy(text = s.text.trimEnd() + " [${v.label}]") }, label = { Text(v.label) }) }
        }
        Cell { Column {
            Pick(R.string.grouplair_bot_sch_when, stringResource(KINDS.first { it.first == s.kind }.second)) { pick = "kind" }
            if (s.kind == "once") { Divider(); Pick(R.string.grouplair_bot_sch_date, DateUtils.formatDateTime(context, once, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY)) { pick = "date" } }
            if (s.kind != "interval") { Divider(); Pick(R.string.grouplair_bot_sch_time, s.time) { pick = "time" } }
            if (s.kind == "interval") { Divider(); Pick(R.string.grouplair_bot_rules_every, INTERVALS.firstOrNull { it.first == s.interval }?.let { stringResource(it.second) } ?: stringResource(R.string.grouplair_bot_sch_minutes, s.interval)) { pick = "interval" } }
            Divider()
            SwitchActionRowItem(title = AnnotatedString(stringResource(R.string.grouplair_bot_sch_on)), checked = s.enabled, onCheckedChange = { s = s.copy(enabled = it) },
                qaTag = R.string.qa_sucsession_generic, switchQaTag = R.string.qa_sucsession_generic_toggle)
        } }
        if (s.kind == "weekly") FlowRow(horizontalArrangement = Arrangement.spacedBy(LocalDimensions.current.xxsSpacing)) {
            // 0 = Sunday, like the bot; the week starts on Monday here
            listOf(1, 2, 3, 4, 5, 6, 0).forEach { d ->
                BotChip(selected = d in s.days, onClick = { s = s.copy(days = if (d in s.days) s.days - d else s.days + d) },
                    label = { Text(java.time.DayOfWeek.of(if (d == 0) 7 else d).getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())) })
            }
        }
        val botZone = state.group.timezone
        if ((s.kind == "daily" || s.kind == "weekly") && botZone.isNotEmpty() && TimeZone.getTimeZone(botZone).getOffset(System.currentTimeMillis()) != TimeZone.getDefault().getOffset(System.currentTimeMillis()))
            Note(stringResource(R.string.grouplair_bot_sch_zone, botZone.substringAfterLast('/').replace('_', ' ')))
        if (problem != null) Note(stringResource(problem))
        AccentFillButton(stringResource(R.string.save), Modifier.fillMaxWidth(), enabled = problem == null && s.text.length <= max && !state.saving) {
            val out = s.copy(text = BotText.fromEditor(s.text.trim(), VARS), at = when (s.kind) { "once" -> once; "interval" -> if (start.kind == "interval") s.at else System.currentTimeMillis() + s.interval * 60_000L; else -> 0 })
            vm.perform("schedule.save", mapOf("schedule" to out.toJson()), "schedules"); close()
        }
        if (start.id != null) BorderlessButton(stringResource(R.string.delete), Modifier.fillMaxWidth(), color = LocalColors.current.danger) { pick = "delete" }
    }
    val stop = { pick = "" }
    when (pick) {
        "kind" -> Options(R.string.grouplair_bot_sch_when, KINDS, s.kind, stop) { s = s.copy(kind = it) }
        "interval" -> Options(R.string.grouplair_bot_rules_every, INTERVALS, s.interval, stop) { s = s.copy(interval = it) }
        "delete" -> BotConfirm(stringResource(R.string.delete), stringResource(R.string.grouplair_bot_sch_delete_sure), R.string.delete, stop) { vm.perform("schedule.delete", mapOf("item" to JsonPrimitive(start.id!!)), "schedules"); close() }
        "time" -> {
            val t = LocalTime.parse(s.time)
            val c = LocalColors.current
            val p = rememberTimePickerState(t.hour, t.minute, DateFormat.is24HourFormat(context))
            AlertDialog(onDismissRequest = stop, title = stringResource(R.string.grouplair_bot_sch_time), content = { TimePicker(p, colors = TimePickerDefaults.colors(clockDialColor = c.background, selectorColor = c.accent, clockDialSelectedContentColor = c.textOnAccent, clockDialUnselectedContentColor = c.text,
                timeSelectorSelectedContainerColor = c.accent, timeSelectorSelectedContentColor = c.textOnAccent, timeSelectorUnselectedContainerColor = c.background, timeSelectorUnselectedContentColor = c.text,
                periodSelectorSelectedContainerColor = c.accent, periodSelectorSelectedContentColor = c.textOnAccent, periodSelectorUnselectedContentColor = c.text)) },
                buttons = listOf(DialogButtonData(GetString(R.string.save), onClick = { s = s.copy(time = "%02d:%02d".format(p.hour, p.minute)) }), DialogButtonData(GetString(R.string.cancel))))
        }
        "date" -> {
            val p = rememberDatePickerState(day)
            val c = LocalColors.current
            DatePickerDialog(onDismissRequest = stop, confirmButton = { BorderlessButton(stringResource(R.string.save), color = LocalColors.current.accent) { p.selectedDateMillis?.let { day = it }; stop() } },
                dismissButton = { BorderlessButton(stringResource(R.string.cancel), color = LocalColors.current.text) { stop() } }) {
                DatePicker(p, colors = DatePickerDefaults.colors(selectedDayContainerColor = c.accent, selectedDayContentColor = c.textOnAccent, todayDateBorderColor = c.accent, todayContentColor = c.accent))
            }
        }
    }
}

@Composable
private fun Note(text: String) = Text(text, Modifier.fillMaxWidth().padding(horizontal = LocalDimensions.current.smallSpacing), style = LocalType.current.small, color = LocalColors.current.textSecondary)

@Composable
private fun Pick(title: Int, value: String, onClick: () -> Unit) = BotValueRow(stringResource(title), value, true, onClick)

@Composable
private fun <T> Options(title: Int, options: List<Pair<T, Int>>, selected: T, close: () -> Unit, onPick: (T) -> Unit) = AlertDialog(onDismissRequest = close, title = stringResource(title), content = {
    options.forEach { (value, label) -> DialogTitledRadioButton(option = RadioOption(value = value, title = GetString(label), selected = value == selected)) { close(); onPick(value) } }
})
