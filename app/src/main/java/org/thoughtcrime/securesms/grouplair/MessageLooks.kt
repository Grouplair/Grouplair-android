package org.thoughtcrime.securesms.grouplair

import androidx.annotation.StringRes
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import network.loki.messenger.R
import org.thoughtcrime.securesms.preferences.PreferenceKey
import org.thoughtcrime.securesms.preferences.PreferenceStorage
import javax.inject.Inject
import javax.inject.Singleton

/** Ids go over the wire: never reuse or renumber. */
enum class BubbleStyle(val id: Int, @StringRes val label: Int) {
    NONE(0, R.string.grouplair_bubble_none),
    SOLID(1, R.string.grouplair_bubble_solid),
    GRADIENT(2, R.string.grouplair_bubble_gradient),
    MOVING(3, R.string.grouplair_bubble_moving),
    RAINBOW_BORDER(4, R.string.grouplair_bubble_rainbow),
    GLOW_BORDER(5, R.string.grouplair_bubble_glow),
    GOLD(6, R.string.grouplair_bubble_gold),
    STARS(7, R.string.grouplair_bubble_stars),
    ANNOUNCEMENT(8, R.string.grouplair_bubble_announcement);

    companion object { fun of(id: Int): BubbleStyle = entries.firstOrNull { it.id == id } ?: NONE }
}

/** Ids go over the wire: never reuse or renumber. [usesColour] = drawn in the chosen colour. */
enum class TextEffect(val id: Int, @StringRes val label: Int, val usesColour: Boolean = false) {
    COLOUR(1, R.string.grouplair_effect_colour, true),
    RAINBOW(2, R.string.grouplair_effect_rainbow),
    GLOW(3, R.string.grouplair_effect_glow, true),
    WAVE(4, R.string.grouplair_effect_wave),
    SHAKE(5, R.string.grouplair_effect_shake),
    TYPE(6, R.string.grouplair_effect_type),
    BIG(7, R.string.grouplair_effect_big),
    MARKER(8, R.string.grouplair_effect_marker),
    BOLD(9, R.string.grouplair_effect_bold),
    ITALIC(10, R.string.grouplair_effect_italic),
    UNDERLINE(11, R.string.grouplair_effect_underline),
    STRIKE(12, R.string.grouplair_effect_strike),
    PULSE(13, R.string.grouplair_effect_pulse);

    companion object { fun of(id: Int): TextEffect? = entries.firstOrNull { it.id == id } }
}

@Serializable
data class LookSpan(@SerialName("e") val effect: Int, @SerialName("f") val from: Int, @SerialName("t") val to: Int,
                    @SerialName("c") val color: Int = 0xFFFFFF)

/** How one message looks; [spans] are character ranges of the message text as it was sent. */
@Serializable
data class MessageLook(@SerialName("b") val bubble: Int = 0, @SerialName("c") val color: Int = 0x5B2EA6,
                       @SerialName("s") val spans: List<LookSpan> = emptyList()) {
    val isPlain: Boolean get() = BubbleStyle.of(bubble) == BubbleStyle.NONE && spans.isEmpty()

    fun toJson(): String = json.encodeToString(serializer(), this)

    /** Adds [effect] to a range, or removes it when exactly that range already has it (in the same colour). */
    fun toggled(effect: TextEffect, from: Int, to: Int, color: Int): MessageLook {
        val new = LookSpan(effect.id, from, to, if (effect.usesColour) color else 0xFFFFFF)
        return copy(spans = if (new in spans) spans - new
            else spans.filterNot { it.effect == new.effect && it.from == from && it.to == to } + new)
    }

    companion object {
        const val MAX_BYTES = 4_000
        const val MAX_SPANS = 60
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(bytes: ByteArray?): MessageLook? {
            if (bytes == null || bytes.size > MAX_BYTES) return null
            return runCatching { json.decodeFromString(serializer(), bytes.decodeToString()) }.getOrNull()
                ?.let { it.copy(spans = it.spans.take(MAX_SPANS).filter { s -> s.from in 0 until s.to }) }
                ?.takeUnless { it.isPlain }
        }
    }
}

/** Looks of styled messages (spec 2026-12-23): only the owner's and the official bot's, see [accepts]. */
@Singleton
class MessageLooks(private val prefs: PreferenceStorage, private val isOwner: (String, VipPayload?) -> Boolean) {
    @Inject constructor(prefs: PreferenceStorage, vipLooks: VipLooks) : this(prefs, vipLooks::isOwnerPayload) {
        current = this
    }

    private var looks: Map<String, MessageLook> = prefs[LOOKS].orEmpty()

    private fun key(author: String, sentAt: Long) = "${author.lowercase()}:$sentAt"

    fun of(author: String?, sentAt: Long): MessageLook? = author?.let { synchronized(this) { looks[key(it, sentAt)] } }

    fun put(author: String, sentAt: Long, look: MessageLook) = synchronized(this) {
        if (look.isPlain) return
        // Oldest first out; a look that is gone just means a normal looking message
        looks = (looks + (key(author, sentAt) to look)).let { all -> if (all.size > MAX) all.entries.drop(all.size - MAX).associate { it.toPair() } else all }
        prefs[LOOKS] = looks
    }

    /** [vip] = what came with this very message: the owner's signature must be valid for its sender. */
    fun onMessage(sender: String, sentAt: Long, look: MessageLook?, vip: VipPayload?) {
        if (look != null && accepts(sender, vip)) put(sender, sentAt, look)
    }

    private fun accepts(sender: String, vip: VipPayload?): Boolean =
        sender.equals(GrouplairProtocol.BOT_ID, ignoreCase = true) || isOwner(sender, vip)

    companion object {
        /** The app's instance, for views without DI. */
        @Volatile var current: MessageLooks? = null
        private const val MAX = 500
        private val LOOKS = PreferenceKey.json<Map<String, MessageLook>>("grouplair.message_looks")
    }
}
