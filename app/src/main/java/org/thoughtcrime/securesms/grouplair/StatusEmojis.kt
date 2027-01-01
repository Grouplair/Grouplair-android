package org.thoughtcrime.securesms.grouplair

import androidx.annotation.RawRes
import androidx.annotation.StringRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import network.loki.messenger.R
import org.thoughtcrime.securesms.auth.LoginStateRepository
import org.thoughtcrime.securesms.preferences.PreferenceKey
import org.thoughtcrime.securesms.preferences.PreferenceStorage
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Moving emoji a Grouplair user can show next to their name. [id] goes over the wire: never reuse or renumber.
 * Nothing here may look like an admin or role badge (no crown, star, shield or tick); the VIP star is an exception,
 * and the crown is for the owner alone ([owner]: checked with a second signature).
 * [vip] = only for VIPs, and only shown for senders with a valid VIP pass.
 */
enum class StatusEmoji(val id: Int, @RawRes val image: Int, @StringRes val label: Int, val vip: Boolean = false,
                       val owner: Boolean = false) {
    EGGPLANT(1, R.raw.status_eggplant, R.string.grouplair_status_eggplant),
    PEACH(2, R.raw.status_peach, R.string.grouplair_status_peach),
    FLAME(3, R.raw.status_flame, R.string.grouplair_status_flame),
    HEART(4, R.raw.status_heart, R.string.grouplair_status_heart),
    LIGHTNING(5, R.raw.status_lightning, R.string.grouplair_status_lightning),
    RAINBOW(6, R.raw.status_rainbow, R.string.grouplair_status_rainbow),
    DEVIL(7, R.raw.status_devil, R.string.grouplair_status_devil),
    DIAMOND(8, R.raw.status_diamond, R.string.grouplair_status_diamond, vip = true),
    STAR(9, R.raw.status_star, R.string.grouplair_status_star, vip = true),
    SPARKLING_HEART(10, R.raw.status_sparkling_heart, R.string.grouplair_status_sparkling_heart, vip = true),
    ROCKET(11, R.raw.status_rocket, R.string.grouplair_status_rocket, vip = true),
    CROWN(12, R.raw.status_crown, R.string.grouplair_status_crown, vip = true, owner = true),
    DISCO(13, R.raw.status_disco, R.string.grouplair_status_disco, vip = true, owner = true),
    COOL(14, R.raw.status_cool, R.string.grouplair_status_cool, vip = true, owner = true),
    FIREWORKS(15, R.raw.status_fireworks, R.string.grouplair_status_fireworks, vip = true, owner = true),
    MASK(16, R.raw.status_mask, R.string.grouplair_status_mask, vip = true, owner = true),
    KISS(17, R.raw.status_kiss, R.string.grouplair_status_kiss, vip = true, owner = true),
    CHERRIES(18, R.raw.status_cherries, R.string.grouplair_status_cherries, vip = true, owner = true),
    CHAT(19, R.raw.status_chat, R.string.grouplair_status_chat, vip = true, owner = true),
    PEPPER(20, R.raw.status_pepper, R.string.grouplair_status_pepper, vip = true, owner = true),
    GROUPLAIR(21, R.raw.status_grouplair, R.string.grouplair_status_grouplair, vip = true, owner = true);

    companion object {
        /** Null for "no status" and for ids of a newer app version. */
        fun of(id: Int): StatusEmoji? = entries.firstOrNull { it.id == id }
    }
}

/** Our own status and the statuses of others, learned from the [GrouplairMarker] in their messages. */
@Singleton
class StatusEmojis(
    private val prefs: PreferenceStorage,
    private val isVip: (String) -> Boolean = { false },
    private val isOwner: (String) -> Boolean = { false },
    /** Emoji a VIP shows in a protected group, where messages carry none (0 = none). */
    private val groupEmoji: (String) -> Int = { 0 },
    private val ownId: () -> String?,
) {
    @Inject constructor(prefs: PreferenceStorage, login: LoginStateRepository, vipLooks: VipLooks) :
        this(prefs, { vipLooks.isVip(it) }, { vipLooks.isOwner(it) }, { vipLooks.groupEmoji(it) }, login::getLocalNumber) {
        current = this
    }

    @Serializable
    data class Entry(val status: Int, val sentAt: Long)

    data class State(val own: Int = 0, val others: Map<String, Entry> = emptyMap())

    private val mutableState = MutableStateFlow(State(prefs[OWN], prefs[OTHERS].orEmpty()))
    val state: StateFlow<State> get() = mutableState

    fun setOwn(status: StatusEmoji?) = synchronized(this) {
        prefs[OWN] = status?.id ?: 0
        mutableState.value = mutableState.value.copy(own = status?.id ?: 0)
    }

    /** The newest message decides; [status] 0 = none. Messages can arrive out of order, hence [sentAt]. */
    fun onVisibleMessage(senderHex: String, isSelf: Boolean, status: Int, sentAt: Long) {
        if (isSelf) return
        synchronized(this) {
            val others = mutableState.value.others
            val known = others[senderHex]
            if (known == null && status == 0) return
            if (known != null && sentAt < known.sentAt) return
            val updated = others + (senderHex to Entry(status, sentAt))
            mutableState.value = mutableState.value.copy(others = updated)
            // Without the people who show nothing any more, or the list only grows
            if (known?.status != status) prefs[OTHERS] = updated.filterValues { it.status != 0 }
        }
    }

    fun ownHex(): String? = ownId()

    /** Our status for an outgoing message; a VIP emoji only together with the VIP pass ([withPass]). */
    fun ownStatusId(withPass: Boolean): Int = StatusEmoji.of(mutableState.value.own)?.takeIf { !it.vip || withPass }?.id ?: 0

    fun statusOf(hex: String?, state: State = mutableState.value): StatusEmoji? = when (hex) {
        null -> null
        ownId() -> StatusEmoji.of(state.own)
        else -> StatusEmoji.of(state.others[hex]?.status ?: groupEmoji(hex))
    }?.takeIf { (!it.vip || isVip(hex!!)) && (!it.owner || isOwner(hex!!)) }

    companion object {
        /** The app's instance, for views and composables without DI. */
        @Volatile var current: StatusEmojis? = null

        private val OWN = PreferenceKey.integer("grouplair.status_emoji", 0)
        private val OTHERS = PreferenceKey.json<Map<String, Entry>>("grouplair.status_emojis")
    }
}
