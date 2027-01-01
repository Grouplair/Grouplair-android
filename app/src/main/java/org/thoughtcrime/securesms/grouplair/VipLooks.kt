package org.thoughtcrime.securesms.grouplair

import androidx.annotation.StringRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import network.loki.messenger.R
import network.loki.messenger.libsession_util.ED25519
import org.session.libsession.network.SnodeClock
import org.session.libsignal.utilities.Hex
import org.thoughtcrime.securesms.auth.LoginStateRepository
import org.thoughtcrime.securesms.dependencies.ManagerScope
import org.thoughtcrime.securesms.preferences.PreferenceKey
import org.thoughtcrime.securesms.preferences.PreferenceStorage
import javax.inject.Inject
import javax.inject.Singleton

/** How a VIP's name is drawn. [id] goes over the wire: never reuse or renumber. */
enum class NameStyle(val id: Int, @StringRes val label: Int, val reserved: Boolean = false) {
    NONE(0, R.string.grouplair_vip_style_none),
    RAINBOW(1, R.string.grouplair_vip_style_rainbow),
    GOLD(2, R.string.grouplair_vip_style_gold),
    FIRE(3, R.string.grouplair_vip_style_fire),
    OCEAN(4, R.string.grouplair_vip_style_ocean),
    NEON(5, R.string.grouplair_vip_style_neon),
    COLOUR_CHANGE(6, R.string.grouplair_vip_style_change),
    FIXED(7, R.string.grouplair_vip_style_fixed),
    /** Only for the official Grouplair account: built in, never offered and never accepted from anyone else. */
    OFFICIAL(100, R.string.grouplair_vip_style_gold, reserved = true);

    companion object {
        /** NONE for ids of a newer app version. */
        fun of(id: Int): NameStyle = entries.firstOrNull { it.id == id } ?: NONE
    }
}

/**
 * Label under the ring on a profile. The owner picks one of those with an [ownerChoice] id (goes over the wire: never
 * reuse or renumber); everybody else with a pass is VIP.
 */
enum class ProfileLabel(val ownerChoice: Int?, @StringRes val label: Int) {
    VIP(null, R.string.grouplair_label_vip),
    CROWN(0, R.string.grouplair_label_crown), // 1 was "Owner", dropped before release
    OFFICIAL(2, R.string.grouplair_label_official);

    companion object { fun ofOwner(id: Int): ProfileLabel = entries.firstOrNull { it.ownerChoice == id } ?: CROWN }
}

/** [color] = 0xRRGGBB, only used by [NameStyle.FIXED]. [emoji] = [StatusEmoji] id, only filled for protected groups. */
@Serializable
data class VipLook(val style: Int = 0, val color: Int = DEFAULT_COLOR, val emoji: Int = 0) {
    companion object { const val DEFAULT_COLOR = 0xC993FF }
}

/** What a VIP's app adds to its messages: the server's signed pass and the chosen style. */
class VipPayload(val exp: Long, val sig: ByteArray, val style: Int, val color: Int, val ownerSig: ByteArray? = null, val label: Int = 0)

/**
 * Who is a Grouplair VIP and how their name looks (spec 2026-12-23).
 * Outside protected groups a VIP proves it with a 7-day pass, signed by the server over their Session ID and checked
 * here. In protected groups the bot says who is VIP ([setGroupVips], memory only).
 */
@Singleton
class VipLooks(
    private val prefs: PreferenceStorage,
    private val ownId: () -> String?,
    private val verify: (message: ByteArray, sig: ByteArray) -> Boolean,
    private val fetchPass: suspend () -> GrouplairProtocol.Reply?,
    private val sendLook: suspend (look: VipLook, inGroups: Boolean) -> GrouplairProtocol.Reply?,
    private val nowMs: () -> Long,
    private val scope: CoroutineScope,
) {
    @Inject constructor(prefs: PreferenceStorage, login: LoginStateRepository, channel: GrouplairBotChannel,
                        clock: SnodeClock, @ManagerScope scope: CoroutineScope) : this(
        prefs = prefs,
        ownId = login::getLocalNumber,
        verify = { message, sig ->
            PUBLIC_KEY.isNotEmpty() && ED25519.verify(
                ed25519PublicKey = Hex.fromStringCondensed(PUBLIC_KEY), signature = sig, message = message)
        },
        fetchPass = channel::vippass,
        sendLook = channel::viplook,
        nowMs = clock::currentTimeMillis,
        scope = scope,
    ) {
        current = this
    }

    @Serializable
    data class Pass(val id: String, val exp: Long, val sig: String, val ownerSig: String = "", val version: Int = 1)

    @Serializable
    data class Entry(val style: Int, val color: Int, val exp: Long, val sentAt: Long, val owner: Boolean = false, val label: Int = 0)

    data class State(
        val pass: Pass? = null,
        val own: VipLook = VipLook(),
        val inGroups: Boolean = false,
        val ownLabel: Int = 0,
        val others: Map<String, Entry> = emptyMap(),
        /** Group -> VIP member IDs in it, with their look when they show one there. */
        val groups: Map<String, Map<String, VipLook>> = emptyMap(),
    )

    private val mutableState = MutableStateFlow(State(
        pass = prefs[PASS], own = prefs[OWN] ?: VipLook(), inGroups = prefs[IN_GROUPS], ownLabel = prefs[OWN_LABEL], others = prefs[OTHERS].orEmpty()))
    val state: StateFlow<State> get() = mutableState

    private var lastAttemptMs = 0L
    private var renewing = false
    private var syncing = false

    private fun nowSeconds() = nowMs() / 1000

    private fun validPass(s: State): Pass? = s.pass?.takeIf { it.id == ownId() && it.exp > nowSeconds() }

    fun isOwnVip(s: State = mutableState.value): Boolean = validPass(s) != null

    /** For our outgoing messages; null when we are no VIP. */
    fun ownPayload(): VipPayload? {
        val s = mutableState.value
        return validPass(s)?.let { VipPayload(it.exp, Hex.fromStringCondensed(it.sig), s.own.style, s.own.color,
            it.ownerSig.takeIf(String::isNotEmpty)?.let(Hex::fromStringCondensed), if (it.ownerSig.isEmpty()) 0 else s.ownLabel) }
    }

    /** The newest message decides; a missing, expired or foreign pass = no VIP. */
    fun onVisibleMessage(senderHex: String, isSelf: Boolean, payload: VipPayload?, sentAt: Long) {
        if (isSelf) return
        val valid = payload?.takeIf { isValid(senderHex, it) }
        val owner = isOwnerPayload(senderHex, payload)
        synchronized(this) {
            val others = mutableState.value.others
            val known = others[senderHex]
            if (known == null && valid == null) return
            if (known != null && sentAt < known.sentAt) return
            val style = valid?.style?.takeUnless { NameStyle.of(it).reserved } ?: 0
            val entry = Entry(style, valid?.color ?: 0, valid?.exp ?: 0, sentAt, owner, if (owner) valid!!.label else 0)
            val updated = others + (senderHex to entry)
            mutableState.value = mutableState.value.copy(others = updated)
            // Without expired passes, or the list only grows
            if (known?.copy(sentAt = sentAt) != entry) prefs[OTHERS] = updated.filterValues { it.exp > nowSeconds() }
        }
    }

    private fun isValid(sender: String, p: VipPayload): Boolean =
        p.exp > nowSeconds() && p.exp <= nowSeconds() + MAX_VALID_SECONDS && signed(passMessage(sender, p.exp), p.sig)

    /** Whether [p] proves that [sender] is the owner of Grouplair. */
    fun isOwnerPayload(sender: String, p: VipPayload?): Boolean =
        p?.ownerSig != null && isValid(sender, p) && signed(ownerMessage(sender, p.exp), p.ownerSig)

    private fun signed(message: ByteArray, sig: ByteArray): Boolean =
        sig.size == 64 && runCatching { verify(message, sig) }.getOrDefault(false)

    /** From the bot's group info: all VIPs in this group, [looks] only for those who show one there. */
    fun setGroupVips(groupHex: String, vips: Set<String>, looks: Map<String, VipLook>) = synchronized(this) {
        val members = vips.associateWith { looks[it]?.takeUnless { l -> NameStyle.of(l.style).reserved } ?: VipLook() }
        mutableState.value = mutableState.value.let { it.copy(groups = it.groups + (groupHex to members)) }
    }

    private fun groupLook(hex: String, s: State): VipLook? = s.groups.values.firstNotNullOfOrNull { it[hex] }

    fun isVip(hex: String?, s: State = mutableState.value): Boolean = lookOf(hex, s) != null

    /** The look of a VIP, null for everyone else. */
    fun lookOf(hex: String?, s: State = mutableState.value): VipLook? = when {
        hex == null -> null
        isOfficial(hex) -> OFFICIAL_LOOK
        hex == ownId() -> s.own.takeIf { isOwnVip(s) }
        else -> s.others[hex]?.takeIf { it.exp > nowSeconds() }?.let { VipLook(it.style, it.color) } ?: groupLook(hex, s)
    }

    /** The owner of Grouplair: has emojis nobody else can show. In protected groups the bot checked that. */
    fun isOwner(hex: String?, s: State = mutableState.value): Boolean = when {
        hex == null -> false
        isOfficial(hex) -> true
        hex == ownId() -> validPass(s)?.ownerSig?.isNotEmpty() == true
        else -> s.others[hex]?.takeIf { it.exp > nowSeconds() }?.owner
            ?: (StatusEmoji.of(groupEmoji(hex, s))?.owner == true)
    }

    /** What the profile says under the ring, null for people without one. */
    fun labelOf(hex: String?, s: State = mutableState.value): ProfileLabel? = when {
        lookOf(hex, s) == null -> null
        isOfficial(hex!!) -> ProfileLabel.OFFICIAL
        !isOwner(hex, s) -> ProfileLabel.VIP
        hex == ownId() -> ProfileLabel.ofOwner(s.ownLabel)
        else -> ProfileLabel.ofOwner(s.others[hex]?.label ?: 0)
    }

    fun setOwnLabel(label: ProfileLabel) = synchronized(this) {
        val id = label.ownerChoice ?: return@synchronized
        prefs[OWN_LABEL] = id
        mutableState.value = mutableState.value.copy(ownLabel = id)
    }

    /** Status emoji a VIP shows in a protected group (0 = none); the official account always has the logo. */
    fun groupEmoji(hex: String, s: State = mutableState.value): Int =
        if (isOfficial(hex)) OFFICIAL_LOOK.emoji else groupLook(hex, s)?.emoji ?: 0

    fun setOwn(look: VipLook) = synchronized(this) {
        prefs[OWN] = look
        mutableState.value = mutableState.value.copy(own = look)
    }

    fun setInGroups(on: Boolean) = synchronized(this) {
        prefs[IN_GROUPS] = on
        mutableState.value = mutableState.value.copy(inGroups = on)
    }

    /**
     * Gets a new pass when needed. [ask] = also when we have none (a new VIP opens the picker); without it only
     * accounts that already have a pass contact the bot.
     */
    fun renewLater(ask: Boolean = false) {
        synchronized(this) {
            val pass = mutableState.value.pass?.takeIf { it.id == ownId() }
            val wait = if (pass == null) ASK_EVERY_MS else RENEW_EVERY_MS
            if (pass == null && !ask) return
            if (pass != null && pass.version >= PASS_VERSION && pass.exp - nowSeconds() > RENEW_BELOW_SECONDS) return
            if (renewing || (lastAttemptMs != 0L && nowMs() - lastAttemptMs < wait)) return
            renewing = true
            lastAttemptMs = nowMs()
        }
        scope.launch { try { renew() } finally { synchronized(this@VipLooks) { renewing = false } } }
    }

    /** No answer or an error keeps the current pass; only the server's clear "not_vip" removes it. */
    suspend fun renew() {
        val id = ownId() ?: return
        val reply = fetchPass() ?: return
        val pass = when (reply.status) {
            "ok" -> Pass(id, reply.exp, reply.sig, reply.ownerSig, PASS_VERSION).takeIf {
                it.exp > nowSeconds() && signedHex(passMessage(id, it.exp), it.sig) &&
                    (it.ownerSig.isEmpty() || signedHex(ownerMessage(id, it.exp), it.ownerSig))
            } ?: return
            "not_vip" -> null
            else -> return
        }
        synchronized(this) {
            if (ownId() != id) return
            if (pass == null) prefs.remove(PASS) else prefs[PASS] = pass
            mutableState.value = mutableState.value.copy(pass = pass)
        }
    }

    private fun signedHex(message: ByteArray, sigHex: String): Boolean =
        runCatching { signed(message, Hex.fromStringCondensed(sigHex)) }.getOrDefault(false)

    /** Tells the bot our look for protected groups, if it changed since the last time it was accepted. */
    fun syncGroupLook(ownEmoji: Int) {
        val s = mutableState.value
        if (!isOwnVip(s)) return
        // Switched off: send no look at all, so the server doesn't keep it
        val look = if (s.inGroups) s.own.copy(emoji = ownEmoji) else VipLook()
        val wanted = "${ownId()}:${s.inGroups}:$look"
        synchronized(this) {
            val sent = prefs[SYNCED]
            if (sent == wanted || (sent == null && !s.inGroups) || syncing) return
            syncing = true
        }
        scope.launch {
            try { if (sendLook(look, s.inGroups)?.status == "ok") prefs[SYNCED] = wanted } finally {
                synchronized(this@VipLooks) { syncing = false }
            }
        }
    }

    companion object {
        /** The app's instance, for views and composables without DI. */
        @Volatile var current: VipLooks? = null

        /** Public half of the key on the server (hex). Empty = no VIP looks. */
        const val PUBLIC_KEY = "5b28d2fb213fae4c4f72cc9d8f1780467ffb7a1c7a433acb174def9c185208eb"

        /** The official Grouplair account (the bot): recognised by its ID, so nobody can copy its look. */
        private val OFFICIAL_LOOK = VipLook(style = NameStyle.OFFICIAL.id, emoji = StatusEmoji.GROUPLAIR.id)
        private fun isOfficial(hex: String) = hex.equals(GrouplairProtocol.BOT_ID, ignoreCase = true)

        fun passMessage(id: String, exp: Long): ByteArray = "grouplair-vip-v1${id.lowercase()}$exp".toByteArray()

        fun ownerMessage(id: String, exp: Long): ByteArray = "grouplair-owner-v1${id.lowercase()}$exp".toByteArray()

        /** Older stored passes lack the owner signature: get a new one right away. */
        private const val PASS_VERSION = 2
        private const val DAY = 86_400L
        private const val MAX_VALID_SECONDS = 8 * DAY   // 7 days + room for clocks that differ
        private const val RENEW_BELOW_SECONDS = 6 * DAY
        private const val RENEW_EVERY_MS = 60 * 60_000L
        private const val ASK_EVERY_MS = 60_000L

        private val PASS = PreferenceKey.json<Pass>("grouplair.vip_pass")
        private val OWN = PreferenceKey.json<VipLook>("grouplair.vip_look")
        private val IN_GROUPS = PreferenceKey.boolean("grouplair.vip_look_groups", false)
        private val OWN_LABEL = PreferenceKey.integer("grouplair.owner_label", 0)
        private val OTHERS = PreferenceKey.json<Map<String, Entry>>("grouplair.vip_looks")
        private val SYNCED = PreferenceKey.string("grouplair.vip_look_synced")
    }
}
