package org.thoughtcrime.securesms.home.startconversation.group

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import network.loki.messenger.R
import org.thoughtcrime.securesms.grouplair.CreateGroupForm
import org.thoughtcrime.securesms.grouplair.NameFilter
import org.thoughtcrime.securesms.ui.components.AccentFillButton
import org.thoughtcrime.securesms.ui.components.BackAppBar
import org.thoughtcrime.securesms.ui.components.RadioButtonIndicator
import org.thoughtcrime.securesms.ui.components.SessionOutlinedTextField
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType

/** "Create group" (2026-12-28): name and description, then bot or no bot, then the options or the people. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StepScaffold(title: String, onBack: () -> Unit, nextEnabled: Boolean, onNext: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(
        containerColor = LocalColors.current.backgroundSecondary,
        topBar = {
            BackAppBar(title = title, backgroundColor = LocalColors.current.backgroundSecondary, onBack = onBack,
                windowInsets = WindowInsets(0, 0, 0, 0)) // Insets handled by the dialog
        },
    ) { paddings ->
        Column(Modifier.padding(paddings).consumeWindowInsets(paddings).imePadding().fillMaxSize()
            .padding(horizontal = LocalDimensions.current.spacing)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = LocalDimensions.current.smallSpacing),
                verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.smallSpacing), content = content)
            AccentFillButton(stringResource(R.string.grouplair_next),
                Modifier.fillMaxWidth().padding(vertical = LocalDimensions.current.smallSpacing), enabled = nextEnabled, onClick = onNext)
        }
    }
}

@Composable
fun GroupDetailsScreen(name: String, description: String, onName: (String) -> Unit, onDescription: (String) -> Unit,
                       onNext: () -> Unit, onBack: () -> Unit) {
    StepScaffold(stringResource(R.string.groupCreate), onBack, CreateGroupForm.nameOk(name), onNext) {
        SessionOutlinedTextField(text = name, onChange = { onName(CreateGroupForm.fit(it, CreateGroupForm.MAX_NAME_BYTES)) }, singleLine = true,
            placeholder = stringResource(R.string.sucsession_create_name_hint), modifier = Modifier.fillMaxWidth())
        if (NameFilter.blocked(name) != null) {
            Text(stringResource(R.string.grouplair_name_not_allowed), style = LocalType.current.small, color = LocalColors.current.danger)
        }
        SessionOutlinedTextField(text = description, onChange = { onDescription(CreateGroupForm.fit(it, CreateGroupForm.MAX_GROUP_DESCRIPTION_BYTES)) },
            minLines = 3, placeholder = stringResource(R.string.grouplair_create_about), modifier = Modifier.fillMaxWidth())
        Small(R.string.grouplair_create_change_later)
    }
}

@Composable
fun GroupBotScreen(withBot: Boolean, onWithBot: (Boolean) -> Unit, onNext: () -> Unit, onBack: () -> Unit) {
    StepScaffold(stringResource(R.string.grouplair_bot_step_title), onBack, true, onNext) {
        Text(stringResource(R.string.grouplair_bot_step_question), style = LocalType.current.base, color = LocalColors.current.textSecondary)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.smallSpacing)) {
            BotCard(R.string.grouplair_bot_step_with, withBot, { onWithBot(true) }) {
                for (t in listOf(R.string.grouplair_bot_pro_code, R.string.grouplair_bot_pro_list, R.string.grouplair_bot_pro_spam, R.string.grouplair_bot_pro_welcome))
                    Point(R.drawable.ic_check, Color(0xFF34D399), t)
                Small(R.string.grouplair_bot_step_admin)
            }
            BotCard(R.string.grouplair_bot_step_without, !withBot, { onWithBot(false) }) {
                for (t in listOf(R.string.grouplair_bot_con_code, R.string.grouplair_bot_con_list, R.string.grouplair_bot_con_spam, R.string.grouplair_bot_con_welcome))
                    Point(R.drawable.ic_x, Color(0xFFF87171), t)
                Small(R.string.grouplair_bot_step_later)
            }
        }
    }
}

@Composable
private fun BotCard(@StringRes title: Int, selected: Boolean, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shape = MaterialTheme.shapes.small
    Column(
        Modifier.fillMaxWidth().clip(shape).background(LocalColors.current.backgroundTertiary)
            .border(1.5.dp, if (selected) LocalColors.current.accent else LocalColors.current.borders, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(LocalDimensions.current.smallSpacing),
        verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.xxsSpacing),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(title), Modifier.weight(1f), style = LocalType.current.h8, color = LocalColors.current.text)
            RadioButtonIndicator(selected = selected, enabled = true)
        }
        content()
    }
}

@Composable
private fun Point(@DrawableRes icon: Int, tint: Color, @StringRes text: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(LocalDimensions.current.xsSpacing)) {
        Icon(painterResource(icon), null, Modifier.padding(top = 2.dp).size(16.dp), tint = tint)
        Text(stringResource(text), Modifier.weight(1f), style = LocalType.current.base, color = LocalColors.current.text)
    }
}

@Composable
private fun Small(@StringRes text: Int) =
    Text(stringResource(text), style = LocalType.current.small, color = LocalColors.current.textSecondary)
