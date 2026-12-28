package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import org.session.libsession.messaging.messages.visible.VisibleMessage
import org.session.libsession.messaging.sending_receiving.MessageSender
import org.session.libsession.network.SnodeClock
import org.session.libsession.utilities.Address
import org.session.libsignal.utilities.AccountId
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Invisible request/response channel with the grouplair bot over normal Session DMs.
 * Requests are sent without being stored; replies are taken out of the message pipeline by
 * [onIncoming] before they are saved or notified, so no chat with the bot ever shows up.
 */
@Singleton
class GrouplairBotChannel(
    /** Sends [text] to the bot; [asGroup] = a protected group whose identity sends it (null = the account). */
    private val send: suspend (text: String, asGroup: String?) -> Unit,
    private val newId: () -> String,
    private val timeoutMs: Long,
    private val isProtected: (String) -> Boolean = { false },
    /** News from the bot that is not an answer, for example a new join request. */
    private val onEvent: (String) -> Unit = {},
) {
    @Inject constructor(messageSender: Provider<MessageSender>, clock: SnodeClock,
                        configFactory: org.session.libsession.utilities.ConfigFactoryProtocol,
                        events: Provider<org.thoughtcrime.securesms.grouplair.bot.BotEventNotifier>) : this(
        send = { text, asGroup ->
            val msg = VisibleMessage().apply {
                sentTimestamp = clock.currentTimeMillis()
                this.text = text
            }
            // Not via the durable job queue: MessageSendJob drops visible messages that have no database row
            // (they look "not outgoing"), and channel requests are never stored.
            messageSender.get().sendNonDurably(msg, Address.fromSerialized(GrouplairProtocol.BOT_ID), isSyncMessage = false,
                asGroup = asGroup?.let(::AccountId))
        },
        newId = { randomId() },
        timeoutMs = 90_000,
        isProtected = { kotlin.runCatching { configFactory.isGrouplairProtected(AccountId(it)) }.getOrDefault(false) },
        onEvent = { events.get().handle(it) },
    )

    private val waiting = HashMap<String, CompletableDeferred<GrouplairProtocol.Reply>>()

    /** Asks the bot to add us to the group with [code]; null when no answer arrived in time. */
    suspend fun join(code: String): GrouplairProtocol.Reply? = request { id -> GrouplairProtocol.joinRequest(id, code) }

    /** Lists the group on grouplair.com (sender must be group admin, bot must be admin). [member] = our group
     *  identity in a protected group. */
    suspend fun publish(groupId: String, name: String, description: String, nsfw: Boolean, captcha: String,
                        member: String? = null): GrouplairProtocol.Reply? =
        request { id -> GrouplairProtocol.publishRequest(id, groupId, name, description, nsfw, captcha, member) }

    suspend fun gregister(groupId: String, proof: GroupIdentityProof): GrouplairProtocol.Reply? =
        request { id -> GrouplairProtocol.gregisterRequest(id, groupId, proof) }

    /** Own ID group (2026-12-15): the bot issues the join code of our private group (we are admin, real ID). */
    suspend fun oregister(groupId: String): GrouplairProtocol.Reply? =
        request { id -> GrouplairProtocol.oregisterRequest(id, groupId) }

    suspend fun gjoin(code: String, proof: GroupIdentityProof): GrouplairProtocol.Reply? =
        request { id -> GrouplairProtocol.gjoinRequest(id, code, proof) }

    suspend fun report(listingId: Int, reason: String, details: String): GrouplairProtocol.Reply? =
        request { id -> GrouplairProtocol.reportRequest(id, listingId, reason, details) }

    /** What the current user may moderate in this group via the bot (null = no answer). */
    suspend fun capabilities(groupId: String): GrouplairProtocol.Reply? =
        request(asGroupFor(groupId)) { id -> GrouplairProtocol.capabilitiesRequest(id, groupId) }

    /** Part 3: DM policy + VIP group identities (sent as our identity in the protected group). */
    suspend fun ginfo(groupId: String): GrouplairProtocol.Reply? =
        request(asGroupFor(groupId)) { id -> GrouplairProtocol.ginfoRequest(id, groupId) }

    suspend fun gsettings(groupId: String, dmPolicy: String): GrouplairProtocol.Reply? =
        request(asGroupFor(groupId)) { id -> GrouplairProtocol.gsettingsRequest(id, groupId, dmPolicy) }

    /** Safety: report a message or the whole group (as our group identity). */
    suspend fun greport(groupId: String, reason: String, details: String,
                        hash: String? = null, author: String? = null, text: String? = null): GrouplairProtocol.Reply? =
        request(asGroupFor(groupId)) { id -> GrouplairProtocol.greportRequest(id, groupId, reason, details, hash, author, text) }

    /** Part 3: owner only since 2026-12-23, deliberately from the real account (the bot checks the real ID). */
    suspend fun viplookup(groupId: String): GrouplairProtocol.Reply? =
        request { id -> GrouplairProtocol.viplookupRequest(id, groupId) }

    /** VIP look: from the real account, the bot checks its VIP list. */
    suspend fun vippass(): GrouplairProtocol.Reply? = request { id -> GrouplairProtocol.vippassRequest(id) }

    suspend fun viplook(look: VipLook, inGroups: Boolean): GrouplairProtocol.Reply? =
        request { id -> GrouplairProtocol.viplookRequest(id, look, inGroups) }

    /** Owner only: post in the group as the official Grouplair account. */
    suspend fun gsay(groupId: String, text: String, look: MessageLook?): GrouplairProtocol.Reply? =
        request { id -> GrouplairProtocol.gsayRequest(id, groupId, text, look) }

    suspend fun moderate(
        groupId: String, action: String,
        target: String? = null, hash: String? = null, minutes: Int? = null, reason: String? = null,
    ): GrouplairProtocol.Reply? = request(asGroupFor(groupId)) { id -> GrouplairProtocol.modRequest(id, groupId, action, target, hash, minutes, reason) }

    private fun asGroupFor(groupId: String): String? = groupId.takeIf(isProtected)

    private suspend fun request(asGroup: String? = null, build: (String) -> String): GrouplairProtocol.Reply? {
        val id = newId()
        val deferred = CompletableDeferred<GrouplairProtocol.Reply>()
        synchronized(waiting) { waiting[id] = deferred }
        try {
            runCatching { send(build(id), asGroup) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; return null }
            return withTimeoutOrNull(timeoutMs) { deferred.await() }
        } finally {
            synchronized(waiting) { waiting.remove(id) }
        }
    }

    /**
     * Called for every incoming visible message. Returns true when it belongs to this channel and must
     * not be stored or notified: machine replies from the bot, and our own machine requests synced back
     * from another device.
     */
    fun onIncoming(senderId: String, isSenderSelf: Boolean, text: String?): Boolean {
        if (!GrouplairProtocol.isMachine(text)) return false
        if (isSenderSelf) return true
        if (!senderId.equals(GrouplairProtocol.BOT_ID, ignoreCase = true)) return false
        val reply = GrouplairProtocol.parseReply(text!!) ?: return true.also { runCatching { onEvent(text) } }
        synchronized(waiting) { waiting[reply.id] }?.complete(reply)
        return true
    }

    companion object {
        private val random = SecureRandom()
        private fun randomId(): String = ByteArray(8).also(random::nextBytes).joinToString("") { "%02x".format(it) }
    }
}
