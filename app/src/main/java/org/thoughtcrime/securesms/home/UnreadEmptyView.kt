package org.thoughtcrime.securesms.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import network.loki.messenger.R
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Grouplair: shown when the unread-only filter is on and nothing is unread.
 * A curved arrow points up at the filter button ([targetX] = its centre in px, relative to this view).
 */
@Composable
internal fun UnreadEmptyView(
    targetX: Float?,
    @androidx.annotation.StringRes title: Int = R.string.grouplair_no_unread,
    @androidx.annotation.StringRes hint: Int = R.string.grouplair_no_unread_hint,
) {
    val accent = LocalColors.current.accent
    val density = LocalDensity.current
    var textTop by remember { mutableFloatStateOf(-1f) }
    var textCenterX by remember { mutableFloatStateOf(-1f) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = maxHeight * 0.28f)
                .fillMaxWidth()
                .padding(horizontal = 40.dp)
                .onGloballyPositioned {
                    textTop = it.positionInParent().y
                    textCenterX = it.positionInParent().x + it.size.width / 2f
                }
        ) {
            Text(
                stringResource(title),
                style = LocalType.current.h8,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = LocalDimensions.current.xsSpacing)
            )
            Text(
                stringResource(hint),
                style = LocalType.current.small,
                color = LocalColors.current.textSecondary,
                textAlign = TextAlign.Center
            )
        }

        if (targetX != null && textTop > 0f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val gap = with(density) { 10.dp.toPx() }
                val start = Offset(textCenterX + size.width * 0.12f, textTop - gap)
                val end = Offset(targetX, with(density) { 6.dp.toPx() })
                val control = Offset(end.x, start.y - (start.y - end.y) * 0.15f)
                val stroke = with(density) { 2.dp.toPx() }
                drawPath(
                    Path().apply {
                        moveTo(start.x, start.y)
                        quadraticTo(control.x, control.y, end.x, end.y)
                    },
                    color = accent,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                // Arrow head along the tangent at the end (control -> end).
                val angle = atan2(end.y - control.y, end.x - control.x)
                val head = with(density) { 12.dp.toPx() }
                val spread = Math.toRadians(28.0).toFloat()
                drawPath(
                    Path().apply {
                        moveTo(end.x - head * cos(angle - spread), end.y - head * sin(angle - spread))
                        lineTo(end.x, end.y)
                        lineTo(end.x - head * cos(angle + spread), end.y - head * sin(angle + spread))
                    },
                    color = accent,
                    style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}
