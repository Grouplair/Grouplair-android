package org.thoughtcrime.securesms.grouplair

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import network.loki.messenger.R
import org.thoughtcrime.securesms.grouplair.CreateGrouplairGroupViewModel.Step
import org.thoughtcrime.securesms.ui.components.AccentFillButton
import org.thoughtcrime.securesms.ui.components.BasicAppBar
import org.thoughtcrime.securesms.ui.components.FillButton
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType
import org.thoughtcrime.securesms.ui.theme.monospace

private val Good = Color(0xFF34D399)

/** What has to happen, in order; an existing group is only published. */
fun createSteps(existing: Boolean, publish: Boolean): List<Step> = listOfNotNull(
    Step.CREATING.takeIf { !existing }, Step.ADDING_BOT, Step.PUBLISHING.takeIf { existing || publish })

/** Everything after the form (2026-12-28, example 1): the steps being ticked off, then the join code. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Centered(title: String, bottom: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(containerColor = LocalColors.current.background, topBar = { BasicAppBar(title = title) }) { paddings ->
        Column(Modifier.padding(paddings).fillMaxSize().padding(horizontal = LocalDimensions.current.spacing)) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.smallSpacing, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally, content = content)
            Box(Modifier.fillMaxWidth().padding(vertical = LocalDimensions.current.smallSpacing)) { bottom() }
        }
    }
}

@Composable
fun CreateProgress(name: String, step: Step, steps: List<Step>) = Centered(stringResource(R.string.grouplair_progress_title)) {
    Ring(R.drawable.ic_users_group_custom, listOf(LocalColors.current.accent, Color(0xFF9333EA), LocalColors.current.accent), turning = true)
    Name(name)
    Card {
        val now = steps.indexOf(step)
        steps.forEachIndexed { i, s ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LocalDimensions.current.smallSpacing)) {
                Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                    when {
                        i < now -> Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), tint = Good)
                        i == now -> CircularProgressIndicator(Modifier.size(18.dp), color = LocalColors.current.accent, strokeWidth = 2.5.dp)
                        else -> Box(Modifier.size(8.dp).clip(CircleShape).background(LocalColors.current.borders))
                    }
                }
                Text(stringResource(when (s) {
                    Step.CREATING -> if (i < now) R.string.grouplair_progress_created else R.string.grouplair_progress_creating
                    Step.ADDING_BOT -> if (i < now) R.string.grouplair_progress_bot_added else R.string.grouplair_progress_adding_bot
                    else -> R.string.grouplair_progress_publishing
                }), style = if (i == now) LocalType.current.h8 else LocalType.current.base,
                    color = if (i == now) LocalColors.current.text else LocalColors.current.textSecondary)
            }
        }
    }
    Text(stringResource(R.string.grouplair_progress_wait), style = LocalType.current.small, color = LocalColors.current.textSecondary)
}

@Composable
fun CreateDone(title: String, name: String, text: String, ok: Boolean, joinCode: String, onShare: () -> Unit,
               onView: (() -> Unit)?, onOpen: (() -> Unit)?) = Centered(title, bottom = {
    if (onOpen != null) AccentFillButton(stringResource(R.string.sucsession_create_open_group), Modifier.fillMaxWidth(), onClick = onOpen)
}) {
    if (ok) Ring(R.drawable.ic_check, listOf(Good, Good), tint = Good)
    else Ring(R.drawable.ic_users_group_custom, listOf(LocalColors.current.borders, LocalColors.current.borders))
    Name(name)
    Text(text, style = LocalType.current.base, color = LocalColors.current.textSecondary, textAlign = TextAlign.Center)
    if (joinCode.isNotBlank()) Card {
        Text(stringResource(R.string.grouplair_join_code), Modifier.fillMaxWidth(), style = LocalType.current.small,
            color = LocalColors.current.textSecondary, textAlign = TextAlign.Center)
        Text(joinCode, Modifier.fillMaxWidth(), style = LocalType.current.h2.monospace(), color = LocalColors.current.text, textAlign = TextAlign.Center)
    }
    if (joinCode.isNotBlank()) FillButton(stringResource(R.string.grouplair_share_code), Modifier.fillMaxWidth(), onClick = onShare)
    if (onView != null) FillButton(stringResource(R.string.sucsession_create_view_listing), Modifier.fillMaxWidth(), onClick = onView)
}

@Composable
fun CreateFailed(name: String, onClose: () -> Unit) = Centered(stringResource(R.string.groupCreate), bottom = {
    AccentFillButton(stringResource(R.string.close), Modifier.fillMaxWidth(), onClick = onClose)
}) {
    Ring(R.drawable.ic_x, listOf(LocalColors.current.danger, LocalColors.current.danger), tint = LocalColors.current.danger)
    Name(name)
    Text(stringResource(R.string.sucsession_create_failed), style = LocalType.current.base, color = LocalColors.current.textSecondary, textAlign = TextAlign.Center)
}

@Composable
private fun Name(name: String) =
    Text(name, style = LocalType.current.h4, color = LocalColors.current.text, textAlign = TextAlign.Center)

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(LocalColors.current.backgroundSecondary)
        .padding(LocalDimensions.current.smallSpacing),
    verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.smallSpacing), content = content)

@Composable
private fun Ring(icon: Int, colors: List<Color>, tint: Color = LocalColors.current.text, turning: Boolean = false) {
    val angle = if (turning) rememberInfiniteTransition(label = "ring")
        .animateFloat(0f, 360f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "ring").value else 0f
    Box(Modifier.size(160.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(160.dp)) {
            drawCircle(Brush.radialGradient(0.6f to colors[colors.size / 2].copy(alpha = 0.35f), 1f to Color.Transparent))
        }
        Canvas(Modifier.size(112.dp).rotate(angle).clip(CircleShape).background(LocalColors.current.backgroundSecondary)) {
            drawCircle(Brush.sweepGradient(colors), radius = size.minDimension / 2 - 2.dp.toPx(), style = Stroke(3.dp.toPx()))
        }
        Icon(painterResource(icon), null, Modifier.size(48.dp), tint = tint)
    }
}
