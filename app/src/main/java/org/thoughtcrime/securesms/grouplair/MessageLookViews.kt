package org.thoughtcrime.securesms.grouplair

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.SystemClock
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.TextPaint
import android.text.style.BackgroundColorSpan
import android.text.style.CharacterStyle
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.view.View
import androidx.core.graphics.ColorUtils
import network.loki.messenger.R
import java.text.BreakIterator
import kotlin.math.PI
import kotlin.math.sin

/** Drawing of [MessageLook]s in plain views: spans for the text, [BubblePainter] for the bubble, [LookTicker] redraws. */
object LookDrawing {
    val RAINBOW = intArrayOf(0xFFFF5F6D.toInt(), 0xFFFFB347.toInt(), 0xFFFFF275.toInt(), 0xFF5EFC8D.toInt(),
        0xFF57C9FA.toInt(), 0xFFC993FF.toInt(), 0xFFFF5F6D.toInt())
    /** "lair" in the logo. */
    val LAIR = intArrayOf(0xFFFF3F94.toInt(), 0xFFA63FD4.toInt(), 0xFF6D5CFF.toInt(), 0xFFFF3F94.toInt())
    private const val DARK_BUBBLE = 0xFF1E293B.toInt()
    private const val GOLD_TEXT = 0xFF2B1B00.toInt()
    private const val ANNOUNCE = 0xFFFFD65C.toInt()

    val moving: Boolean get() = ValueAnimator.areAnimatorsEnabled()

    /** 0..1, the same for everything on screen; standing still when animations are off. */
    fun phase(ms: Int): Float = if (moving) (SystemClock.uptimeMillis() % ms) / ms.toFloat() else 0.3f
    fun swing(ms: Int): Float = phase(ms).let { if (it < 0.5f) it * 2 else 2 - it * 2 }

    fun opaque(rgb: Int) = 0xFF000000.toInt() or rgb

    fun textColour(look: MessageLook, normal: Int): Int = when (BubbleStyle.of(look.bubble)) {
        BubbleStyle.NONE -> normal
        BubbleStyle.GOLD -> GOLD_TEXT
        BubbleStyle.SOLID -> if (ColorUtils.calculateLuminance(opaque(look.color)) > 0.45) 0xFF111827.toInt() else 0xFFFFFFFF.toInt()
        else -> 0xFFFFFFFF.toInt()
    }

    fun animates(look: MessageLook): Boolean =
        BubbleStyle.of(look.bubble) in setOf(BubbleStyle.MOVING, BubbleStyle.RAINBOW_BORDER, BubbleStyle.GLOW_BORDER, BubbleStyle.GOLD, BubbleStyle.STARS) ||
            look.spans.any { TextEffect.of(it.effect) in setOf(TextEffect.RAINBOW, TextEffect.GLOW, TextEffect.WAVE, TextEffect.SHAKE, TextEffect.TYPE, TextEffect.PULSE) }

    /** Effects over the message text exactly as it was sent (so before mentions are replaced by names). */
    fun apply(context: Context, text: Spannable, look: MessageLook, shownSince: Long) {
        val density = context.resources.displayMetrics.density
        look.spans.forEach { s ->
            val from = s.from.coerceIn(0, text.length)
            val to = s.to.coerceIn(from, text.length)
            if (from == to) return@forEach
            fun set(vararg spans: Any) = spans.forEach { text.setSpan(it, from, to, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE) }
            when (TextEffect.of(s.effect)) {
                TextEffect.COLOUR -> set(ForegroundColorSpan(opaque(s.color)))
                TextEffect.RAINBOW -> set(MovingColours(RAINBOW, 140 * density), StyleSpan(Typeface.BOLD))
                TextEffect.GLOW -> set(Glow(opaque(s.color), density), StyleSpan(Typeface.BOLD))
                TextEffect.BIG -> set(RelativeSizeSpan(1.6f), StyleSpan(Typeface.BOLD))
                TextEffect.MARKER -> set(BackgroundColorSpan(0xFFFAD657.toInt()), ForegroundColorSpan(0xFF201500.toInt()), StyleSpan(Typeface.BOLD))
                TextEffect.BOLD -> set(StyleSpan(Typeface.BOLD))
                TextEffect.ITALIC -> set(StyleSpan(Typeface.ITALIC))
                TextEffect.UNDERLINE -> set(UnderlineSpan())
                TextEffect.STRIKE -> set(StrikethroughSpan())
                TextEffect.PULSE -> set(Pulse(), StyleSpan(Typeface.BOLD))
                TextEffect.WAVE -> perCharacter(text, from, to) { Wave(it, density) }
                TextEffect.SHAKE -> perCharacter(text, from, to) { Shake(it, density) }
                TextEffect.TYPE -> perCharacter(text, from, to) { Typed(it, shownSince) }
                null -> Unit
            }
        }
    }

    /** One span per visible character (an emoji or accented letter stays whole). */
    private fun perCharacter(text: Spannable, from: Int, to: Int, span: (Int) -> Any) {
        val it = BreakIterator.getCharacterInstance().apply { setText(text.substring(from, to)) }
        var start = it.first()
        var end = it.next()
        var n = 0
        while (end != BreakIterator.DONE) {
            text.setSpan(span(n++), from + start, from + end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            start = end
            end = it.next()
        }
    }

    /** The line above an announcement; only drawn, not part of the message. */
    fun withHeader(context: Context, look: MessageLook, body: CharSequence): CharSequence {
        if (BubbleStyle.of(look.bubble) != BubbleStyle.ANNOUNCEMENT) return body
        val header = context.getString(R.string.grouplair_announcement_header)
        return SpannableStringBuilder(header).append("\n").apply {
            setSpan(RelativeSizeSpan(0.72f), 0, header.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(StyleSpan(Typeface.BOLD), 0, header.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(ForegroundColorSpan(ANNOUNCE), 0, header.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }.append(body)
    }

    class MovingColours(colors: IntArray, private val width: Float) : CharacterStyle() {
        private val gradient = LinearGradient(0f, 0f, width, 0f, colors, null, Shader.TileMode.REPEAT)
        private val matrix = Matrix()
        override fun updateDrawState(tp: TextPaint) {
            matrix.setTranslate(phase(2400) * width, 0f)
            gradient.setLocalMatrix(matrix)
            tp.shader = gradient
        }
    }

    private class Glow(private val color: Int, private val density: Float) : CharacterStyle() {
        override fun updateDrawState(tp: TextPaint) {
            tp.color = ColorUtils.blendARGB(color, 0xFFFFFFFF.toInt(), 0.35f)
            tp.setShadowLayer((2f + 8f * swing(2400)) * density, 0f, 0f, color)
        }
    }

    private class Pulse : CharacterStyle() {
        override fun updateDrawState(tp: TextPaint) { tp.alpha = (90 + 165 * swing(1200)).toInt() }
    }

    private class Wave(private val n: Int, private val density: Float) : CharacterStyle() {
        override fun updateDrawState(tp: TextPaint) {
            tp.baselineShift += (sin((phase(1200) - n * 0.07f) * 2 * PI) * 3 * density).toInt()
        }
    }

    private class Shake(private val n: Int, private val density: Float) : CharacterStyle() {
        override fun updateDrawState(tp: TextPaint) {
            if (!moving) return
            val step = (SystemClock.uptimeMillis() / 60 + n * 3) % 4
            tp.baselineShift += ((if (step < 2) -1.2f else 1.2f) * density).toInt()
            tp.textSkewX = if (step % 2 == 0L) 0.12f else -0.12f
        }
    }

    /** Appears letter by letter once, then stays. */
    private class Typed(private val n: Int, private val since: Long) : CharacterStyle() {
        override fun updateDrawState(tp: TextPaint) {
            if (moving && SystemClock.uptimeMillis() - since < n * 70L) tp.alpha = 0
        }
    }

    /** Draws the bubble of [look] over the full size of a view. */
    class BubblePainter(private val look: MessageLook, private val density: Float) {
        private val style = BubbleStyle.of(look.bubble)
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE }
        private val matrix = Matrix()
        private val rect = RectF()
        private var width = 0f
        private var height = 0f

        /** The colours twice in a row, so it can slide one round without a repeating tile (that shows a hairline). */
        private fun sliding(w: Float, vararg colors: Int): Shader {
            val round = w * 1.6f
            return LinearGradient(-round, 0f, round, 0f, colors + colors + colors.first(), null, Shader.TileMode.CLAMP)
        }

        private fun prepare(w: Float, h: Float) {
            if (w == width && h == height) return
            width = w; height = h
            fill.shader = when (style) {
                BubbleStyle.GRADIENT -> LinearGradient(0f, 0f, w, h, 0xFFD43F99.toInt(), 0xFF5B3FD4.toInt(), Shader.TileMode.CLAMP)
                BubbleStyle.MOVING -> sliding(w, 0xFFB0307F.toInt(), 0xFF5B3FD4.toInt(), 0xFF1F7FB8.toInt())
                BubbleStyle.GOLD -> sliding(w, 0xFFD99A1C.toInt(), 0xFFF5C542.toInt(), 0xFFFFF3BF.toInt(), 0xFFF5C542.toInt())
                BubbleStyle.STARS -> LinearGradient(0f, 0f, w, h, 0xFF1B1546.toInt(), 0xFF3A1C6B.toInt(), Shader.TileMode.CLAMP)
                else -> null
            }
            line.shader = if (style == BubbleStyle.RAINBOW_BORDER) SweepGradient(w / 2, h / 2, RAINBOW, null) else null
        }

        fun draw(c: Canvas, w: Float, h: Float, radius: Float) {
            prepare(w, h)
            fill.color = if (style == BubbleStyle.SOLID) opaque(look.color) else DARK_BUBBLE
            if (style == BubbleStyle.MOVING || style == BubbleStyle.GOLD) {
                matrix.setTranslate(phase(4800) * w * 1.6f, 0f)
                fill.shader.setLocalMatrix(matrix)
            }
            if (style == BubbleStyle.GLOW_BORDER) {
                fill.setShadowLayer((3f + 7f * swing(2400)) * density, 0f, 0f, 0xFFF43F8F.toInt())
            }
            rect.set(0f, 0f, w, h)
            c.drawRoundRect(rect, radius, radius, fill)
            when (style) {
                BubbleStyle.RAINBOW_BORDER, BubbleStyle.GLOW_BORDER -> {
                    line.strokeWidth = (if (style == BubbleStyle.RAINBOW_BORDER) 2.5f else 1.5f) * density
                    line.color = 0xFFFF5FB0.toInt()
                    line.shader?.let { matrix.setRotate(phase(3600) * 360, w / 2, h / 2); it.setLocalMatrix(matrix) }
                    val half = line.strokeWidth / 2
                    rect.inset(half, half)
                    c.drawRoundRect(rect, radius - half, radius - half, line)
                }
                BubbleStyle.STARS -> {
                    val count = (w * h / (900 * density * density)).toInt().coerceIn(10, 60)
                    fill.shader = null
                    for (i in 0 until count) {
                        val twinkle = ((phase(2400) + i * 0.37f) % 1f).let { if (it < 0.5f) it * 2 else 2 - it * 2 }
                        fill.color = ColorUtils.setAlphaComponent(0xFFFFFFFF.toInt(), (40 + 170 * twinkle).toInt())
                        c.drawCircle(w * ((i * 37 % 97 + 1) / 99f), h * ((i * 53 % 89 + 5) / 99f), (0.8f + twinkle * 0.7f) * density, fill)
                    }
                    width = 0f // the gradient was replaced: prepare again
                }
                BubbleStyle.ANNOUNCEMENT -> {
                    fill.color = ANNOUNCE
                    c.save()
                    c.clipRect(0f, 0f, 5 * density, h)
                    c.drawRoundRect(0f, 0f, w, h, radius, radius, fill)
                    c.restore()
                }
                else -> Unit
            }
        }
    }
}

/** Redraws [views] about 30 times a second while [anchor] is on screen. */
class LookTicker(private val anchor: View, private val views: List<View>) : View.OnAttachStateChangeListener {
    private var active = false
    private val tick = object : Runnable {
        override fun run() {
            if (!active || !anchor.isAttachedToWindow) return
            views.forEach(View::invalidate)
            anchor.postDelayed(this, 33)
        }
    }

    init { anchor.addOnAttachStateChangeListener(this) }

    fun set(on: Boolean) {
        anchor.removeCallbacks(tick)
        active = on && LookDrawing.moving
        if (active && anchor.isAttachedToWindow) anchor.post(tick)
    }

    override fun onViewAttachedToWindow(v: View) { if (active) { anchor.removeCallbacks(tick); anchor.post(tick) } }
    override fun onViewDetachedFromWindow(v: View) { anchor.removeCallbacks(tick) }
}
