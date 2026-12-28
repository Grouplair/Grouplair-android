package org.thoughtcrime.securesms.grouplair

import android.view.WindowManager
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.delay
import network.loki.messenger.R
import org.thoughtcrime.securesms.ui.components.AccentFillButton
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalType

/** Brand look of the popup and the "Report a bug" button; the same in light and dark themes. */
object VipGradient {
    val card = Brush.linearGradient(listOf(Color(0xFF4A1530), Color(0xFF1B1235), Color(0xFF5B21B6)), start = Offset(0f, Float.POSITIVE_INFINITY), end = Offset(Float.POSITIVE_INFINITY, 0f))
    val button = Brush.horizontalGradient(listOf(Color(0xFF6B2140), Color(0xFF4C1D95)))
    val gold = Brush.horizontalGradient(listOf(Color(0xFFFCD34D), Color(0xFFF59E0B)))
    val text = Color(0xFFF8FAFC)
    val textSoft = Color(0xFFD7DCE6)
    private val tiles = listOf(0xFFF43F5E to 0xFF9333EA, 0xFFD43F99 to 0xFF4F46E5, 0xFFFB7185 to 0xFFD43F99, 0xFF9333EA to 0xFF2563EB)

    /** Same colours per group as the letter tiles on grouplair.com. */
    fun tile(id: Int): Brush = tiles[Math.floorMod(id, tiles.size)].let { (a, b) -> Brush.linearGradient(listOf(Color(a), Color(b))) }
}

/** Where a view is on the screen, also when it lives in another window (the account menu is one). */
fun LayoutCoordinates?.screenRect(): Rect? {
    if (this == null || !isAttached) return null
    return Rect(localToScreen(Offset.Zero), Size(size.width.toFloat(), size.height.toFloat()))
}

/** First and last step. */
@Composable
fun ReportTourPopups(tour: ReportTour, step: ReportTour.Step?) {
    when (step) {
        ReportTour.Step.INTRO -> VipPopup(R.string.grouplair_tour_title, R.string.grouplair_tour_text, R.string.grouplair_tour_show) { tour.done(step) }
        ReportTour.Step.DONE -> VipPopup(R.string.grouplair_tour_done_title, R.string.grouplair_tour_done_text, R.string.grouplair_tour_done_button) { tour.done(step) }
        else -> Unit
    }
}

@Composable
private fun VipPopup(title: Int, text: Int, button: Int, onClick: () -> Unit) {
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        val shape = RoundedCornerShape(26.dp)
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(shape).background(VipGradient.card).border(1.dp, Color(0xFFA21CAF), shape)
                .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("VIP", style = LocalType.current.base, fontWeight = FontWeight.Bold, color = Color(0xFF1C1203),
                modifier = Modifier.clip(RoundedCornerShape(50)).background(VipGradient.gold).padding(horizontal = 16.dp, vertical = 5.dp))
            Text(stringResource(title), style = LocalType.current.h4, color = VipGradient.text, textAlign = TextAlign.Center)
            Text(stringResource(text), style = LocalType.current.base, color = VipGradient.textSoft, textAlign = TextAlign.Center)
            AccentFillButton(stringResource(button), Modifier.fillMaxWidth().padding(top = 6.dp), onClick = onClick)
        }
    }
}

/**
 * Darkens the whole screen except [target]; only that spot can be tapped, and the tap comes here instead of to the view below.
 * A full-screen dialog, so it also covers the account menu.
 */
@Composable
fun TourSpotlight(target: () -> Rect?, counter: Int, title: Int, text: Int, corner: Dp, margin: Dp = 0.dp, onTap: () -> Unit) {
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false,
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        val density = LocalDensity.current
        val accent = LocalColors.current.accent
        val window = (view.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.setDimAmount(0f)
            window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        }
        var hole by remember { mutableStateOf<Rect?>(null) }
        // Keeps following: the menu slides in, and the phone can be turned
        LaunchedEffect(Unit) {
            val origin = IntArray(2)
            var missing = 0
            while (true) {
                view.getLocationOnScreen(origin)
                hole = target()?.takeIf { it.width > 0f }?.translate(-origin[0].toFloat(), -origin[1].toFloat())
                    ?.inflate(with(density) { margin.toPx() })
                    ?.takeIf { it.top >= 0f && it.bottom <= view.height } // still sliding in, or out of view
                // Never leave someone in the dark: without a spot to tap, go on
                missing = if (hole == null) missing + 1 else 0
                if (missing > 80) { onTap(); return@LaunchedEffect }
                delay(50)
            }
        }
        val pulse by rememberInfiniteTransition(label = "tour").animateFloat(0.25f, 0.7f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "pulse")
        BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
            Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
                drawRect(Color.Black.copy(alpha = 0.76f))
                hole?.let { h ->
                    val r = CornerRadius(corner.toPx())
                    drawRoundRect(Color.Black, h.topLeft, h.size, r, blendMode = BlendMode.Clear)
                    drawRoundRect(accent.copy(alpha = pulse), h.topLeft - Offset(4.dp.toPx(), 4.dp.toPx()),
                        Size(h.width + 8.dp.toPx(), h.height + 8.dp.toPx()), CornerRadius(corner.toPx() + 4.dp.toPx()), style = Stroke(6.dp.toPx()))
                    drawRoundRect(accent, h.topLeft, h.size, r, style = Stroke(2.5.dp.toPx()))
                }
            }
            val h = hole ?: return@BoxWithConstraints
            val label = stringResource(title)
            with(density) {
                Box(Modifier.offset(h.left.toDp(), h.top.toDp()).size(h.width.toDp(), h.height.toDp())
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onTap)
                    .semantics { contentDescription = label })
                val below = h.center.y < constraints.maxHeight / 2f
                val arrowX = (h.center.x.toDp() - 24.dp).coerceIn(18.dp, 270.dp)
                Column(
                    Modifier.align(if (below) Alignment.TopStart else Alignment.BottomStart)
                        .padding(start = 16.dp, end = 16.dp)
                        .padding(top = if (below) h.bottom.coerceAtLeast(0f).toDp() + 14.dp else 0.dp,
                            bottom = if (below) 0.dp else (constraints.maxHeight - h.top).coerceAtLeast(0f).toDp() + 14.dp)
                        .widthIn(max = 320.dp)
                ) {
                    if (below) Arrow(Modifier.offset(arrowX, 8.dp))
                    Column(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).padding(horizontal = 18.dp, vertical = 14.dp)) {
                        Text(stringResource(R.string.grouplair_tour_counter, counter), style = LocalType.current.small, color = Color(0xFFBE185D), fontWeight = FontWeight.Bold)
                        Text(label, style = LocalType.current.h7, color = Color(0xFF0F172A))
                        Text(stringResource(text), style = LocalType.current.base, color = Color(0xFF334155))
                    }
                    if (!below) Arrow(Modifier.offset(arrowX, (-8).dp))
                }
            }
        }
    }
}

@Composable
private fun Arrow(modifier: Modifier) = Box(modifier.size(16.dp).rotate(45f).background(Color.White))
