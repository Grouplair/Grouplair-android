package org.thoughtcrime.securesms.grouplair.bot

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import network.loki.messenger.R
import org.thoughtcrime.securesms.ui.CategoryCell
import org.thoughtcrime.securesms.ui.Divider
import org.thoughtcrime.securesms.ui.GetString
import org.thoughtcrime.securesms.ui.RadioOption
import org.thoughtcrime.securesms.ui.SwitchActionRowItem
import org.thoughtcrime.securesms.ui.components.DialogTitledRadioButton
import org.thoughtcrime.securesms.ui.components.SessionOutlinedTextField
import org.thoughtcrime.securesms.ui.components.SessionSwitch
import org.thoughtcrime.securesms.ui.dialog.AlertDialog
import org.thoughtcrime.securesms.ui.dialog.DialogButtonData
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType

/** One line of the main screen: icon, title, short text, and a switch, a number or an arrow. */
@Composable
fun BotRow(@DrawableRes icon: Int, title: String, subtitle: String? = null, enabled: Boolean = true, checked: Boolean? = null, count: Int? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = LocalDimensions.current.minItemButtonHeight).clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = LocalDimensions.current.smallSpacing, vertical = LocalDimensions.current.xsSpacing),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LocalDimensions.current.smallSpacing),
    ) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = LocalColors.current.accent)
        Column(Modifier.weight(1f)) {
            Text(title, style = LocalType.current.h8, color = LocalColors.current.text)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = LocalType.current.small, color = LocalColors.current.textSecondary)
        }
        when {
            checked != null -> SessionSwitch(checked = checked, onCheckedChange = { onClick() }, enabled = enabled, qaTag = R.string.qa_sucsession_generic_toggle)
            count != null && count > 0 -> Text("$count", style = LocalType.current.h8, color = LocalColors.current.accent)
            else -> Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(18.dp), tint = LocalColors.current.textSecondary)
        }
    }
}

/** A chip in the app's own colours. */
@Composable
fun BotChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit) = androidx.compose.material3.FilterChip(selected = selected, onClick = onClick, label = label,
    colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(labelColor = LocalColors.current.text,
        selectedContainerColor = LocalColors.current.accent, selectedLabelColor = LocalColors.current.textOnAccent))

/** Draws the settings of one page; every change goes straight to [onChange]. */
@Composable
fun BotSectionCell(section: BotSection, group: BotGroup, enabled: Boolean, onChange: (Map<String, JsonElement>) -> Unit) {
    CategoryCell(Modifier.padding(bottom = LocalDimensions.current.smallSpacing), title = stringResource(section.title)) {
        Column {
            section.rows.forEachIndexed { i, row ->
                if (i > 0) Divider()
                when (row) {
                    is BotSetting.Toggle -> SwitchActionRowItem(
                        title = AnnotatedString(stringResource(row.title)),
                        subtitle = row.desc?.let { AnnotatedString(stringResource(it)) },
                        subtitleColor = LocalColors.current.textSecondary,
                        checked = group.isOn(row.path), enabled = enabled,
                        qaTag = R.string.qa_sucsession_generic, switchQaTag = R.string.qa_sucsession_generic_toggle,
                        onCheckedChange = { on -> onChange(mapOf<String, JsonElement>(row.path to JsonPrimitive(on)) + if (on) row.also else emptyMap()) })
                    is BotSetting.Choice -> ChoiceRow(row, group, enabled, onChange)
                    is BotSetting.Text -> TextRow(row, group, enabled, onChange)
                    is BotSetting.Words -> WordsRow(row, group, enabled, onChange)
                }
            }
        }
    }
}

@Composable
internal fun BotValueRow(title: String, value: String, enabled: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = LocalDimensions.current.smallSpacing, vertical = LocalDimensions.current.xsSpacing)) {
        Text(title, style = LocalType.current.h8, color = LocalColors.current.text)
        Text(value, style = LocalType.current.small, color = LocalColors.current.accent, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ChoiceRow(row: BotSetting.Choice, group: BotGroup, enabled: Boolean, onChange: (Map<String, JsonElement>) -> Unit) {
    var open by rememberSaveable(row.path) { mutableStateOf(false) }
    val selected = BotOptions.selected(row.options, group[row.path])
    BotValueRow(stringResource(row.title), selected?.let { stringResource(it.label) } ?: BotOptions.custom(group[row.path]), enabled) { open = true }
    if (open) AlertDialog(onDismissRequest = { open = false }, title = stringResource(row.title), content = {
        row.options.forEach { o ->
            DialogTitledRadioButton(option = RadioOption(value = o, title = GetString(o.label), selected = o == selected)) {
                open = false
                if (o != selected) onChange(mapOf(row.path to o.value))
            }
        }
    })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextRow(row: BotSetting.Text, group: BotGroup, enabled: Boolean, onChange: (Map<String, JsonElement>) -> Unit) {
    var open by rememberSaveable(row.path) { mutableStateOf(false) }
    val current = BotText.toEditor(group.string(row.path), row.vars)
    BotValueRow(stringResource(row.title), BotText.plain(current).ifBlank { stringResource(row.hint) }, enabled) { open = true }
    if (!open) return
    var text by rememberSaveable(row.path + "text") { mutableStateOf(current) }
    // some room for names that are longer than their code
    val max = group.maxMessage - 200
    AlertDialog(
        onDismissRequest = { open = false },
        title = stringResource(row.title),
        buttons = listOf(
            DialogButtonData(GetString(R.string.save), enabled = text.length <= max, onClick = { if (text != current) onChange(mapOf(row.path to JsonPrimitive(BotText.fromEditor(text.trim(), row.vars)))) }),
            DialogButtonData(GetString(R.string.cancel)),
        ),
        content = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.xsSpacing)) {
                SessionOutlinedTextField(text = text, onChange = { text = it }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 10,
                    error = if (text.length > max) stringResource(R.string.grouplair_bot_too_long, max) else null)
                if (row.vars.isNotEmpty()) {
                    Text(stringResource(R.string.grouplair_bot_insert), style = LocalType.current.small, color = LocalColors.current.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(LocalDimensions.current.xxsSpacing)) {
                        row.vars.forEach { v -> BotChip(selected = false, onClick = { text = text.trimEnd() + " [${v.label}]" }, label = { Text(v.label) }) }
                    }
                    Text(stringResource(R.string.grouplair_bot_preview), style = LocalType.current.small, color = LocalColors.current.textSecondary)
                    Text(BotText.preview(text, group.name, group.string("rules"), row.vars), style = LocalType.current.base, color = LocalColors.current.text)
                }
            }
        })
}

@Composable
private fun WordsRow(row: BotSetting.Words, group: BotGroup, enabled: Boolean, onChange: (Map<String, JsonElement>) -> Unit) {
    var open by rememberSaveable(row.path) { mutableStateOf(false) }
    val current = group.words(row.path)
    BotValueRow(stringResource(row.title), current.joinToString(", ").ifEmpty { stringResource(R.string.grouplair_bot_none) }, enabled) { open = true }
    if (!open) return
    var text by rememberSaveable(row.path + "text") { mutableStateOf(current.joinToString("\n")) }
    AlertDialog(
        onDismissRequest = { open = false },
        title = stringResource(row.title),
        text = stringResource(row.desc),
        buttons = listOf(
            DialogButtonData(GetString(R.string.save), onClick = {
                val words = BotWords.parse(text)
                if (words != current) onChange(mapOf(row.path to JsonArray(words.map(::JsonPrimitive))))
            }),
            DialogButtonData(GetString(R.string.cancel)),
        ),
        content = { SessionOutlinedTextField(text = text, onChange = { text = it }, modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp), minLines = 4) })
}

object BotWords {
    /** One per line or separated by commas; empty ones and doubles left out. */
    fun parse(text: String): List<String> = text.split('\n', ',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
}
