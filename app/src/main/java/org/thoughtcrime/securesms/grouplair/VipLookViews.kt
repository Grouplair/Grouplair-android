package org.thoughtcrime.securesms.grouplair

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import network.loki.messenger.R
import org.thoughtcrime.securesms.ui.GetString
import org.thoughtcrime.securesms.ui.components.SessionSwitch
import org.thoughtcrime.securesms.ui.dialog.AlertDialog
import org.thoughtcrime.securesms.ui.dialog.DialogButtonData
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalType

private const val CYCLE_MS = 2400
private const val SLOW_CYCLE_MS = 6000
private const val GRADIENT_DP = 110f

private val RAINBOW = intArrayOf(0xFFFF5F6D.toInt(), 0xFFFFB347.toInt(), 0xFFFFF275.toInt(), 0xFF5EFC8D.toInt(),
    0xFF57C9FA.toInt(), 0xFFC993FF.toInt(), 0xFFFF5F6D.toInt())
private val CHANGE = intArrayOf(0xFF57C9FA.toInt(), 0xFFC993FF.toInt(), 0xFFFF95EF.toInt(), 0xFFFCB159.toInt(), 0xFF57C9FA.toInt())
private const val NEON_TEXT = 0xFFFF95EF.toInt()
private const val NEON_GLOW = 0xFFF43F8F.toInt()
private const val LOGO_GLOW = 0xFFD43F99.toInt()

/** The official account's name as in the logo: "Group" and a moving "lair". */
private const val LOGO_NAME = "Grouplair"
private const val LAIR_FROM = 5

/** First and last colour are the same, so the repeating gradient has no seam. */
private fun NameStyle.gradient(): IntArray? = when (this) {
    NameStyle.RAINBOW -> RAINBOW
    NameStyle.GOLD -> intArrayOf(0xFFD99A1C.toInt(), 0xFFF5C542.toInt(), 0xFFFFFBE0.toInt(), 0xFFF5C542.toInt(), 0xFFD99A1C.toInt())
    NameStyle.FIRE -> intArrayOf(0xFFFF3D00.toInt(), 0xFFFFB300.toInt(), 0xFFFFEA61.toInt(), 0xFFFF7A00.toInt(), 0xFFFF3D00.toInt())
    NameStyle.OCEAN -> intArrayOf(0xFF2DD4BF.toInt(), 0xFF57C9FA.toInt(), 0xFFA78BFA.toInt(), 0xFF57C9FA.toInt(), 0xFF2DD4BF.toInt())
    else -> null
}

/** Colour at [t] (0..1) of the slow colour change. */
private fun changeColour(t: Float): Int {
    val pos = t.coerceIn(0f, 1f) * (CHANGE.size - 1)
    val i = pos.toInt().coerceAtMost(CHANGE.size - 2)
    return androidx.core.graphics.ColorUtils.blendARGB(CHANGE[i], CHANGE[i + 1], pos - i)
}

private val VipLook.opaqueColor get() = 0xFF000000.toInt() or color

/** Reading [phase] inside createShader makes only the drawing repeat, not the composition. */
private class MovingGradient(private val colors: IntArray, private val width: Float, private val phase: State<Float>) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val shift = phase.value * width
        return LinearGradient(shift, 0f, shift + width, 0f, colors, null, Shader.TileMode.REPEAT)
    }
}

private class ChangingColour(private val phase: State<Float>) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val c = changeColour(phase.value)
        return LinearGradient(0f, 0f, 1f, 0f, c, c, Shader.TileMode.CLAMP)
    }
}

/** 0..1 in [durationMs], or standing still when the user turned system animations off. */
@Composable
private fun phase(durationMs: Int, reverse: Boolean = false): State<Float> {
    if (!ValueAnimator.areAnimatorsEnabled()) return remember { mutableFloatStateOf(0.3f) }
    return rememberInfiniteTransition(label = "vip").animateFloat(
        initialValue = 0f, targetValue = 1f, label = "vip",
        animationSpec = infiniteRepeatable(tween(durationMs, easing = LinearEasing), if (reverse) RepeatMode.Reverse else RepeatMode.Restart),
    )
}

@Composable
private fun glow(color: Int): Shadow {
    val strength by phase(CYCLE_MS / 2, reverse = true)
    return Shadow(Color(color), blurRadius = (2f + 8f * strength) * LocalDensity.current.density)
}

/** [base] in the name style of [look]; unchanged when there is none. */
@Composable
fun vipTextStyle(look: VipLook?, base: TextStyle): TextStyle {
    val style = look?.let { NameStyle.of(it.style) } ?: NameStyle.NONE
    val gradient = style.gradient()
    return when {
        gradient != null -> {
            val phase = phase(CYCLE_MS)
            val width = with(LocalDensity.current) { GRADIENT_DP.dp.toPx() }
            base.copy(brush = remember(style, width, phase) { MovingGradient(gradient, width, phase) })
        }
        style == NameStyle.COLOUR_CHANGE -> {
            val phase = phase(SLOW_CYCLE_MS)
            base.copy(brush = remember(phase) { ChangingColour(phase) })
        }
        style == NameStyle.NEON -> {
            base.copy(color = Color(NEON_TEXT), shadow = glow(NEON_GLOW))
        }
        style == NameStyle.OFFICIAL -> base.copy(
            // Slanted by hand: on some phones the system font has no italic and none is made up
            textGeometricTransform = TextGeometricTransform(skewX = -0.2f), fontWeight = FontWeight.ExtraBold, shadow = glow(LOGO_GLOW))
        style == NameStyle.FIXED -> base.copy(color = Color(look!!.opaqueColor))
        else -> base
    }
}

/** The name to show: as it is, or the logo for the official account. */
@Composable
fun vipNameText(look: VipLook?, name: String): AnnotatedString {
    if (look?.style != NameStyle.OFFICIAL.id) return AnnotatedString(name)
    val phase = phase(CYCLE_MS)
    val width = with(LocalDensity.current) { 70.dp.toPx() }
    val brush = remember(width, phase) { MovingGradient(LookDrawing.LAIR, width, phase) }
    return buildAnnotatedString {
        append(LOGO_NAME)
        addStyle(SpanStyle(brush = brush), LAIR_FROM, LOGO_NAME.length)
    }
}

/** The look of the account with this ID, kept up to date; null when it is no VIP. */
@Composable
fun rememberVipLook(accountId: String?): VipLook? {
    val looks = VipLooks.current ?: return null
    val state by looks.state.collectAsState()
    return looks.lookOf(accountId, state)
}

/** Turning ring around a round picture that fills this box, with the person's label on its lower edge. */
@Composable
fun BoxScope.VipRing(accountId: String?) {
    val looks = VipLooks.current ?: return
    val state by looks.state.collectAsState()
    val label = looks.labelOf(accountId, state) ?: return
    val gold = label == ProfileLabel.CROWN
    val ring = when {
        gold -> GOLD_RING
        label == ProfileLabel.OFFICIAL -> OFFICIAL_RING
        else -> RAINBOW
    }
    val phase = phase(CYCLE_MS * 2)
    Box(Modifier.matchParentSize().drawBehind {
        rotate(phase.value * 360f) {
            drawCircle(
                brush = Brush.sweepGradient(ring.map { Color(it) }),
                radius = size.minDimension / 2 + 5.dp.toPx(),
                style = Stroke(3.5.dp.toPx()),
            )
        }
    })
    val description = stringResource(when (label) {
        ProfileLabel.VIP -> R.string.grouplair_vip_verified
        ProfileLabel.OFFICIAL -> R.string.grouplair_official_verified
        else -> R.string.grouplair_owner_verified
    })
    val slide = phase(CYCLE_MS)
    val width = with(LocalDensity.current) { 90.dp.toPx() }
    val fill: Brush = when {
        label == ProfileLabel.VIP -> SolidColor(Color(NEON_GLOW))
        gold -> remember(slide, width) { MovingGradient(NameStyle.GOLD.gradient()!!, width, slide) }
        else -> remember(slide, width) { MovingGradient(OFFICIAL_LABEL, width, slide) }
    }
    val ink = if (gold) Color(0xFF2B1B00) else Color.White
    Row(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .offset(y = 13.dp)
            .wrapContentWidth(unbounded = true)
            .background(LocalColors.current.background, CircleShape)
            .padding(2.5.dp)
            .background(fill, CircleShape)
            .padding(horizontal = 11.dp, vertical = 1.dp)
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (label == ProfileLabel.CROWN) Icon(painterResource(R.drawable.ic_owner_crown), null, Modifier.padding(vertical = 1.5.dp).size(16.dp, 13.dp), tint = ink)
        if (label == ProfileLabel.OFFICIAL) Icon(painterResource(R.drawable.ic_official_check), null, Modifier.size(11.dp), tint = ink)
        if (label != ProfileLabel.CROWN) Text(
            text = stringResource(label.label).uppercase(), color = ink, fontSize = 12.sp, lineHeight = 16.sp,
            letterSpacing = 1.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false,
        )
    }
}

private val GOLD_RING = intArrayOf(0xFFD99A1C.toInt(), 0xFFFFF3BF.toInt(), 0xFFF5C542.toInt(), 0xFFD99A1C.toInt(),
    0xFFFFF3BF.toInt(), 0xFFF5C542.toInt(), 0xFFD99A1C.toInt())
private val OFFICIAL_RING = intArrayOf(0xFFFF3F94.toInt(), 0xFFA63FD4.toInt(), 0xFF6D5CFF.toInt(), 0xFFA63FD4.toInt(), 0xFFFF3F94.toInt())
private val OFFICIAL_LABEL = intArrayOf(0xFFD43F99.toInt(), 0xFF7A4BE0.toInt(), 0xFFD43F99.toInt())

private val FIXED_COLOURS = listOf(0xC993FF, 0x57C9FA, 0x2DD4BF, 0x5EFC8D, 0xFAD657, 0xFCB159, 0xFF6B6B, 0xFF95EF)

/** VIPs only: name style, colour, and whether protected groups may show it. */
@Composable
fun VipNameDialog(name: String, onDismiss: () -> Unit) {
    DisposableEffect(Unit) {
        onDispose { VipLooks.current?.syncGroupLook(StatusEmojis.current?.ownStatusId(withPass = true) ?: 0) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.grouplair_vip_name_style),
        text = stringResource(R.string.grouplair_status_description_name),
        content = {
            Column(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.6f).dp).verticalScroll(rememberScrollState())) {
                VipNamePicker(name)
            }
        },
        buttons = listOf(DialogButtonData(text = GetString(R.string.close), onClick = onDismiss)),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VipNamePicker(name: String) {
    val looks = VipLooks.current ?: return
    val state by looks.state.collectAsState()
    val shape = RoundedCornerShape(12.dp)

    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NameStyle.entries.filterNot { it.reserved }.forEach { style ->
                val label = stringResource(style.label)
                Text(
                    text = if (style == NameStyle.NONE) label else name.take(14),
                    maxLines = 1,
                    style = vipTextStyle(state.own.copy(style = style.id),
                        LocalType.current.base.copy(fontWeight = FontWeight.Bold, color = LocalColors.current.text)),
                    modifier = Modifier
                        .clip(shape)
                        .clickable { looks.setOwn(state.own.copy(style = style.id)) }
                        .border(2.dp, if (state.own.style == style.id) LocalColors.current.accent else LocalColors.current.borders, shape)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .semantics { contentDescription = label },
                )
            }
        }
        if (state.own.style == NameStyle.FIXED.id) FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FIXED_COLOURS.forEach { c ->
                Box(Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable { looks.setOwn(state.own.copy(color = c)) }
                    .border(2.dp, if (state.own.color == c) LocalColors.current.text else Color.Transparent, CircleShape)
                    .padding(4.dp)
                    .background(Color(0xFF000000.toInt() or c), CircleShape))
            }
        }
        val ownId = StatusEmojis.current?.ownHex()
        if (looks.isOwner(ownId, state)) {
            Text(stringResource(R.string.grouplair_profile_label), style = LocalType.current.h8, color = LocalColors.current.text)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProfileLabel.entries.filter { it.ownerChoice != null }.forEach { l ->
                    Text(stringResource(l.label), style = LocalType.current.base, color = LocalColors.current.text,
                        modifier = Modifier.clip(shape).clickable { looks.setOwnLabel(l) }
                            .border(2.dp, if (state.ownLabel == l.ownerChoice) LocalColors.current.accent else LocalColors.current.borders, shape)
                            .padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.grouplair_vip_in_groups), style = LocalType.current.base, color = LocalColors.current.text)
                Text(stringResource(R.string.grouplair_vip_in_groups_desc), style = LocalType.current.small, color = LocalColors.current.textSecondary)
            }
            SessionSwitch(checked = state.inGroups, onCheckedChange = looks::setInGroups,
                qaTag = R.string.qa_grouplair_vip_in_groups)
        }
        Text(stringResource(R.string.grouplair_status_later_vip), Modifier.fillMaxWidth(), style = LocalType.current.small,
            color = LocalColors.current.textSecondary, textAlign = TextAlign.Center)
    }
}

/** Name in the conversation list (a plain view): follows the account's look while on screen. */
class VipNameTextView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    AppCompatTextView(context, attrs) {

    private var accountId: String? = null
    private var look: VipLook? = null
    private var shader: LinearGradient? = null
    private val shaderMatrix = Matrix()
    private var normalColors = textColors
    private var scope: CoroutineScope? = null
    private var follow: Job? = null
    private val gradientWidth = GRADIENT_DP * resources.displayMetrics.density

    fun followAccount(hex: String?) {
        accountId = hex
        if (isAttachedToWindow) startFollowing() else applyLook()
    }

    private fun startFollowing() {
        follow?.cancel()
        applyLook()
        if (accountId == null) return
        val looks = VipLooks.current ?: return
        follow = scope?.launch { looks.state.collect { applyLook() } }
    }

    private fun applyLook() {
        val new = VipLooks.current?.lookOf(accountId)
        val official = new?.style == NameStyle.OFFICIAL.id
        if (official && text.toString() != LOGO_NAME || official && look != new) {
            text = android.text.SpannableString(LOGO_NAME).apply {
                setSpan(LookDrawing.MovingColours(LookDrawing.LAIR, 70 * resources.displayMetrics.density), LAIR_FROM, length,
                    android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        if (new == look) return
        look = new
        val style = NameStyle.of(new?.style ?: 0)
        paint.textSkewX = if (official) -0.2f else 0f
        shader = style.gradient()?.let { LinearGradient(0f, 0f, gradientWidth, 0f, it, null, Shader.TileMode.REPEAT) }
        paint.shader = shader
        setShadowLayer(0f, 0f, 0f, 0)
        when (style) {
            NameStyle.NEON -> setTextColor(NEON_TEXT)
            NameStyle.FIXED -> setTextColor(new!!.opaqueColor)
            else -> setTextColor(normalColors)
        }
        invalidate()
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        val style = NameStyle.of(look?.style ?: 0)
        val moving = ValueAnimator.areAnimatorsEnabled()
        fun phase(ms: Int) = if (moving) (SystemClock.uptimeMillis() % ms) / ms.toFloat() else 0.3f
        val glow = when (style) { NameStyle.NEON -> NEON_GLOW; NameStyle.OFFICIAL -> LOGO_GLOW; else -> null }
        if (glow != null) {
            val up = phase(CYCLE_MS).let { if (it < 0.5f) it * 2 else 2 - it * 2 }
            // On the paint, not setShadowLayer(): that one would invalidate while drawing
            paint.setShadowLayer((2f + 8f * up) * resources.displayMetrics.density, 0f, 0f, glow)
        }
        when (style) {
            NameStyle.COLOUR_CHANGE -> changeColour(phase(SLOW_CYCLE_MS)).let {
                paint.shader = LinearGradient(0f, 0f, 1f, 0f, it, it, Shader.TileMode.CLAMP)
            }
            else -> shader?.let {
                shaderMatrix.setTranslate(phase(CYCLE_MS) * gradientWidth, 0f)
                it.setLocalMatrix(shaderMatrix)
                paint.shader = it
            }
        }
        super.onDraw(canvas)
        if (moving && (shader != null || glow != null || style == NameStyle.COLOUR_CHANGE)) postInvalidateOnAnimation()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = CoroutineScope(Dispatchers.Main.immediate)
        if (accountId != null) startFollowing()
    }

    override fun onDetachedFromWindow() {
        scope?.cancel()
        scope = null
        super.onDetachedFromWindow()
    }
}
