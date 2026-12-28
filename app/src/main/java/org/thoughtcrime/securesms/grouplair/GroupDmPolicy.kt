package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.session.libsession.utilities.ConfigFactoryProtocol
import org.session.libsession.utilities.withGroupConfigs
import org.session.libsignal.utilities.AccountId
import org.thoughtcrime.securesms.dependencies.ManagerScope
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Who may DM our group identities (spec §1 "DM policy per group"): off (default) / vips / members, set by an admin via
 * the bot. Kept in memory only (VIP data never stored in the app); refreshed from the bot at most every 10 minutes.
 */
@Singleton
class GroupDmPolicy(
    private val ginfo: suspend (groupId: String) -> GrouplairProtocol.Reply?,
    private val gsettings: suspend (groupId: String, policy: String) -> GrouplairProtocol.Reply?,
    private val isMember: (AccountId, String) -> Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
    private val scope: CoroutineScope? = null,
    /** Hands the group's VIPs (and the looks they show there) to [VipLooks]. */
    private val onVips: (groupId: String, vips: Set<String>, looks: Map<String, VipLook>) -> Unit = { _, _, _ -> },
) {
    @Inject constructor(channel: GrouplairBotChannel, configFactory: ConfigFactoryProtocol, @ManagerScope scope: CoroutineScope,
                        vipLooks: VipLooks) : this(
        ginfo = { gid ->
            channel.ginfo(gid).also {
                org.session.libsignal.utilities.Log.d("GroupDmPolicy", "ginfo ${gid.take(8)}: ${it?.status ?: "no answer"}")
            }
        },
        gsettings = channel::gsettings,
        isMember = { g, peer ->
            kotlin.runCatching { configFactory.withGroupConfigs(g) { it.groupMembers.get(peer) != null } }.getOrDefault(false)
        },
        scope = scope,
        onVips = vipLooks::setGroupVips,
    ) {
        current = this
    }

    private class Info(val policy: String, val vips: Set<String>, val youVip: Boolean, val at: Long)

    private val infos = HashMap<String, Info>()
    private val refreshing = HashSet<String>()

    private fun info(g: AccountId): Info? = synchronized(infos) { infos[g.hexString] }

    fun isFresh(g: AccountId): Boolean = info(g)?.let { clock() - it.at <= FRESH_MS } == true
    fun policy(g: AccountId): String = info(g)?.policy ?: OFF
    fun vips(g: AccountId): Set<String> = info(g)?.vips.orEmpty()
    fun youVip(g: AccountId): Boolean = info(g)?.youVip == true

    /** null = not known right now (never fetched or stale): the caller must try again later. */
    fun accept(g: AccountId, peerHex: String): Boolean? {
        if (!isFresh(g)) return null
        return allowed(g, peerHex)
    }

    enum class Refusal { UNKNOWN, NOT_MEMBER, OFF, VIPS_ONLY }

    /** Why we may not DM [peerHex] in [g] (null = we may). */
    fun refusal(g: AccountId, peerHex: String): Refusal? = when {
        !isFresh(g) -> Refusal.UNKNOWN
        !isMember(g, peerHex) -> Refusal.NOT_MEMBER
        allowed(g, peerHex) -> null
        policy(g) == VIPS -> Refusal.VIPS_ONLY
        else -> Refusal.OFF
    }

    /** Outgoing side, same rule; false while unknown. */
    fun canMessage(g: AccountId, peerHex: String): Boolean = isFresh(g) && allowed(g, peerHex)

    private fun allowed(g: AccountId, peer: String): Boolean {
        if (!isMember(g, peer)) return false
        return when (policy(g)) {
            MEMBERS -> true
            VIPS -> peer in vips(g) || youVip(g)
            else -> false
        }
    }

    suspend fun refresh(g: AccountId): Boolean {
        val r = ginfo(g.hexString)?.takeIf { it.status == "ok" } ?: return false
        val p = r.dmPolicy.takeIf { it in POLICIES } ?: OFF
        store(g, p, r)
        return true
    }

    /**
     * Own ID group (2026-12-15): why we may not open a real-ID chat with [peerHex] from the members screen. A classic
     * group with the bot that the bot doesn't know (not linked, status bad_request) has no policy: null.
     */
    suspend fun ownIdRefusal(g: AccountId, peerHex: String): Refusal? {
        if (!isFresh(g)) {
            val r = ginfo(g.hexString) ?: return Refusal.UNKNOWN
            if (r.status == "bad_request") return null
            if (r.status != "ok") return Refusal.UNKNOWN
            val p = r.dmPolicy.takeIf { it in POLICIES } ?: OFF
            store(g, p, r)
        }
        return refusal(g, peerHex)
    }

    /** Fire-and-forget refresh (the reply arrives through the identity poll, so never wait for it inside a poll). */
    fun refreshLater(g: AccountId) {
        val s = scope ?: return
        if (!synchronized(refreshing) { refreshing.add(g.hexString) }) return
        s.launch {
            try { refresh(g) } finally { synchronized(refreshing) { refreshing.remove(g.hexString) } }
        }
    }

    /** Admin: change the policy, then read it back. */
    suspend fun set(g: AccountId, policy: String): Boolean {
        require(policy in POLICIES)
        if (gsettings(g.hexString, policy)?.status != "ok") return false
        return refresh(g)
    }

    /** An opened group chat: make sure we know its VIPs. */
    fun refreshIfStale(g: AccountId) {
        if (!isFresh(g)) refreshLater(g)
    }

    private fun store(g: AccountId, policy: String, r: GrouplairProtocol.Reply) {
        synchronized(infos) { infos[g.hexString] = Info(policy, r.vips.toSet(), r.youVip, clock()) }
        onVips(g.hexString, r.vips.toSet(), r.looks)
    }

    companion object {
        /** The app's instance, for places without DI. */
        @Volatile var current: GroupDmPolicy? = null

        const val OFF = "off"
        const val VIPS = "vips"
        const val MEMBERS = "members"
        val POLICIES = listOf(OFF, VIPS, MEMBERS)
        private const val FRESH_MS = 10 * 60_000L
    }
}
