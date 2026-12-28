package org.thoughtcrime.securesms.grouplair

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.text.Editable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.CharacterStyle
import android.util.TypedValue
import android.view.Gravity
import android.widget.EditText
import android.widget.TextView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.isVisible
import network.loki.messenger.R
import org.thoughtcrime.securesms.ui.setThemedContent
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalType
import org.thoughtcrime.securesms.util.MessageBubbleView

/**
 * Owner only: the small bar above the message box, opened by holding the send button or selecting text. The message
 * box itself shows the result. Effects go on the selected text, or on everything when nothing is selected.
 */
class MessageLookEditor(private val input: EditText, private val bar: ComposeView) {
    private enum class Tab { BUBBLE, TEXT, COLOUR }

    /** One effect in the message box; as a span it moves along while the text is edited. */
    private class Mark(val effect: TextEffect, val color: Int)

    var isOpen by mutableStateOf(false)
        private set
    /** Send in the name of the official account. */
    var asGrouplair by mutableStateOf(false)
        private set
    private var canStyle = true
    private var hasBot by mutableStateOf(false)
    private var tab by mutableStateOf<Tab?>(null)
    private var bubble by mutableStateOf(BubbleStyle.NONE)
    private var bubbleColour by mutableIntStateOf(0x5B2EA6)
    private var colour by mutableIntStateOf(0x57C9FA)
    private var version by mutableIntStateOf(0) // marks changed: redraw which effects are on
    private val normalColours = input.textColors
    private val normalPadding = intArrayOf(input.paddingLeft, input.paddingTop, input.paddingRight, input.paddingBottom)
    private val ticker = LookTicker(input, listOf(input))
    private var refreshing = false

    init {
        bar.setThemedContent { Bar() }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) { if (isOpen && !refreshing) refresh() }
        })
    }

    /** [canStyle] false = only the official account may style here (group that hides member IDs). */
    fun open(canStyle: Boolean, hasBot: Boolean) {
        this.canStyle = canStyle
        this.hasBot = hasBot
        if (!canStyle) asGrouplair = true
        isOpen = true
        bar.isVisible = true
        if (selection() != null) tab = Tab.TEXT
        refresh()
    }

    fun close() {
        if (!isOpen) return
        isOpen = false
        asGrouplair = false
        tab = null
        bubble = BubbleStyle.NONE
        bar.isVisible = false
        input.text?.let { t -> t.getSpans(0, t.length, Mark::class.java).forEach(t::removeSpan) }
        refresh()
    }

    /** The chosen look for [body], the text that is really sent (trimmed, mentions as IDs). */
    fun look(body: String): MessageLook? {
        if (!isOpen) return null
        val text = input.text ?: return null
        val lead = text.length - text.trimStart().length
        val spans = marks(text).mapNotNull { m ->
            val from = text.getSpanStart(m)
            val to = text.getSpanEnd(m)
            if (from >= to) return@mapNotNull null
            if (text.substring(0, from).isBlank() && text.substring(to).isBlank()) return@mapNotNull LookSpan(m.effect.id, 0, body.length, m.color)
            val part = text.substring(from, to).trim()
            // Mentions get longer when they become IDs, so a part can only have moved to the right
            val at = if (part.isEmpty()) -1 else body.indexOf(part, (from - lead).coerceIn(0, body.length))
            if (at < 0) null else LookSpan(m.effect.id, at, at + part.length, m.color)
        }
        return MessageLook(bubble.id, bubbleColour, spans.take(MessageLook.MAX_SPANS)).takeUnless { it.isPlain }
    }

    private fun marks(t: Editable): List<Mark> = t.getSpans(0, t.length, Mark::class.java).toList()

    private fun selection(): IntRange? {
        val a = minOf(input.selectionStart, input.selectionEnd)
        val b = maxOf(input.selectionStart, input.selectionEnd)
        return if (a in 0 until b) a until b else null
    }

    private fun toggle(effect: TextEffect) {
        val t = input.text?.takeIf { it.isNotEmpty() } ?: return
        val sel = selection()
        val from = sel?.first ?: 0
        val to = sel?.let { it.last + 1 } ?: t.length
        val same = marks(t).filter { it.effect == effect && t.getSpanStart(it) == from && t.getSpanEnd(it) == to }
        val color = if (effect.usesColour) colour else 0xFFFFFF
        same.forEach(t::removeSpan)
        if (same.none { it.color == color }) {
            // On everything: text typed later gets it too
            t.setSpan(Mark(effect, color), from, to, if (sel == null) Spanned.SPAN_INCLUSIVE_INCLUSIVE else Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        refresh()
    }

    private fun isOn(effect: TextEffect): Boolean {
        val t = input.text ?: return false
        val sel = selection() ?: (0 until t.length)
        return marks(t).any { it.effect == effect && t.getSpanStart(it) <= sel.last && t.getSpanEnd(it) > sel.first }
    }

    private fun pickColour(c: Int) {
        colour = c
        if (selection() != null) return toggle(TextEffect.COLOUR)
        bubbleColour = c
        bubble = BubbleStyle.SOLID
        refresh()
    }

    /** Draws the current look in the message box. */
    private fun refresh() {
        val t = input.text ?: return
        refreshing = true
        try {
            t.getSpans(0, t.length, Drawn::class.java).forEach { d -> d.spans.forEach(t::removeSpan); t.removeSpan(d) }
            val look = MessageLook(if (isOpen) bubble.id else 0, bubbleColour, if (!isOpen) emptyList() else
                marks(t).map { LookSpan(it.effect.id, t.getSpanStart(it), t.getSpanEnd(it), it.color) })
            if (look.spans.isNotEmpty()) {
                // Draw on a copy, then take over only the drawing spans, so typing and spell checking keep their own
                val copy = SpannableString(t.toString())
                LookDrawing.apply(input.context, copy, look, 0L)
                val drawn = copy.getSpans(0, copy.length, CharacterStyle::class.java)
                drawn.forEach { t.setSpan(it, copy.getSpanStart(it), copy.getSpanEnd(it), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
                t.setSpan(Drawn(drawn), 0, t.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
            }
            val d = input.resources.displayMetrics.density
            if (BubbleStyle.of(look.bubble) == BubbleStyle.NONE) {
                input.background = null
                input.setTextColor(normalColours)
                normalPadding.let { input.setPadding(it[0], it[1], it[2], it[3]) }
            } else {
                input.background = BubbleDrawable(LookDrawing.BubblePainter(look, d), 16 * d)
                input.setTextColor(LookDrawing.textColour(look, 0xFFFFFFFF.toInt()))
                input.setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
            }
            ticker.set(LookDrawing.animates(look))
            version++
        } finally {
            refreshing = false
        }
    }

    private class Drawn(val spans: Array<CharacterStyle>)

    private class BubbleDrawable(private val painter: LookDrawing.BubblePainter, private val radius: Float) : Drawable() {
        override fun draw(canvas: Canvas) {
            canvas.save()
            canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
            painter.draw(canvas, bounds.width().toFloat(), bounds.height().toFloat(), radius)
            canvas.restore()
        }
        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: ColorFilter?) = Unit
        @Deprecated("Deprecated in Java") override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    @Composable
    private fun Bar() {
        AnimatedVisibility(visible = isOpen) {
            Column(Modifier.fillMaxWidth().background(LocalColors.current.background)) {
                when (tab) {
                    Tab.BUBBLE -> Options {
                        items(BubbleStyle.entries) { b ->
                            Option(stringResource(b.label), bubble == b, { bubble = b; refresh() }) { Sample(MessageLook(b.id, bubbleColour)) }
                        }
                    }
                    Tab.TEXT -> Options {
                        items(TextEffect.entries) { e ->
                            version // recompose when marks change
                            Option(stringResource(e.label), isOn(e), { toggle(e) }) {
                                Sample(MessageLook(0, 0, listOf(LookSpan(e.id, 0, 2, if (e == TextEffect.COLOUR || e == TextEffect.GLOW) colour else 0xFFFFFF))))
                            }
                        }
                    }
                    Tab.COLOUR -> Options {
                        items(COLOURS) { c ->
                            Option("#%06X".format(c), colour == c, { pickColour(c) }) {
                                Box(Modifier.size(26.dp).background(Color(LookDrawing.opaque(c)), CircleShape))
                            }
                        }
                    }
                    null -> Unit
                }
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TabButton(R.drawable.ic_message_square, R.string.grouplair_look_bubble, tab == Tab.BUBBLE) { switch(Tab.BUBBLE) }
                    TabButton(R.drawable.ic_text_style, R.string.grouplair_look_text, tab == Tab.TEXT) { switch(Tab.TEXT) }
                    TabButton(R.drawable.ic_palette, R.string.grouplair_look_colour, tab == Tab.COLOUR) { switch(Tab.COLOUR) }
                    if (hasBot) TabButton(R.drawable.ic_session, R.string.grouplair_look_send_as, asGrouplair) { if (canStyle) asGrouplair = !asGrouplair }
                    val close = stringResource(R.string.close)
                    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = ::close).semantics { contentDescription = close }, Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_x), null, Modifier.size(20.dp), tint = LocalColors.current.textSecondary)
                    }
                }
            }
        }
    }

    private fun switch(to: Tab) { tab = if (tab == to) null else to }

    @Composable
    private fun RowScope.TabButton(icon: Int, label: Int, on: Boolean, onClick: () -> Unit) {
        val tint = if (on) LocalColors.current.accentText else LocalColors.current.textSecondary
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)
                .background(if (on) LocalColors.current.accent.copy(alpha = 0.12f) else Color.Transparent).padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(painterResource(icon), null, Modifier.size(20.dp), tint = tint)
            Text(stringResource(label), style = LocalType.current.small.copy(fontSize = 11.sp), color = tint, maxLines = 1)
        }
    }

    @Composable
    private fun Options(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) = LazyRow(
        Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)

    @Composable
    private fun Option(label: String, on: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
        val shape = RoundedCornerShape(12.dp)
        Box(
            Modifier.height(46.dp).clip(shape).clickable(onClick = onClick)
                .border(if (on) 2.dp else 1.dp, if (on) LocalColors.current.accent else LocalColors.current.borders, shape)
                .padding(horizontal = 9.dp).semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { content() }
    }

    @Composable
    private fun Sample(look: MessageLook) {
        val text = LocalColors.current.text
        AndroidView(factory = ::LookSample, update = { it.show(look, android.graphics.Color.argb(255, (text.red * 255).toInt(), (text.green * 255).toInt(), (text.blue * 255).toInt())) })
    }

    private companion object {
        val COLOURS = listOf(0x5B2EA6, 0xD43F99, 0xF43F8F, 0xFF6B6B, 0xFCB159, 0xFAD657, 0x5EFC8D, 0x2DD4BF, 0x57C9FA, 0x2563EB, 0xFFFFFF, 0x111827)
    }
}

/** "Aa" in a look, drawn like in the chat. */
private class LookSample(context: Context) : MessageBubbleView(context) {
    private val label = TextView(context)
    private val ticker = LookTicker(this, listOf(this, label))

    init {
        val d = resources.displayMetrics.density
        cornerRadius = 10 * d
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        label.gravity = Gravity.CENTER
        label.minWidth = (34 * d).toInt()
        label.setPadding((7 * d).toInt(), (4 * d).toInt(), (7 * d).toInt(), (4 * d).toInt())
        addView(label)
    }

    fun show(look: MessageLook, textColour: Int) {
        this.look = look.takeUnless { BubbleStyle.of(it.bubble) == BubbleStyle.NONE }
        mainColor = 0
        label.setTextColor(LookDrawing.textColour(look, textColour))
        label.text = SpannableString("Aa").also { LookDrawing.apply(context, it, look, SystemClock.uptimeMillis() - 60_000) }
        ticker.set(LookDrawing.animates(look))
    }
}
