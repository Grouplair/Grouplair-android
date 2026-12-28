package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.delay
import org.session.libsession.database.StorageProtocol
import org.session.libsession.messaging.groups.GroupManagerV2
import org.session.libsession.utilities.Address
import org.session.libsignal.utilities.AccountId

/**
 * Creating groups with the bot from "Create group" (spec 2026-11-29 §1, §3; without the bot: CreateGroupViewModel):
 * - Grouplair group: protected (derived identities), bot admin, registered with the bot (join code), Public = listed.
 * - Own ID group (2026-12-15, default): classic group with the bot as admin, real IDs; join code via oregister
 *   (private) or publish (public). Session users join by sending the code to the bot.
 */
class GrouplairGroupCreator(
    private val createGroup: suspend (name: String, description: String, members: Set<AccountId>, protectedGroup: Boolean,
                                      selfName: String?) -> AccountId,
    private val promote: suspend (groupId: AccountId, member: AccountId) -> Unit,
    private val proofFor: (groupId: AccountId) -> GroupIdentityProof,
    private val gregister: suspend (groupId: AccountId, proof: GroupIdentityProof) -> GrouplairProtocol.Reply?,
    /** Publishes on grouplair.com, as group identity [member] in a protected group (null = own ID group). */
    private val publish: suspend (groupId: AccountId, member: String?) -> GrouplairProtocol.Reply?,
    /** Own ID group: the bot issues the join code of a private group. */
    private val oregister: suspend (groupId: AccountId) -> GrouplairProtocol.Reply?,
    private val retryDelayMs: Long = CreateGroupForm.PUBLISH_RETRY_MS,
) {
    constructor(groupManager: GroupManagerV2, channel: GrouplairBotChannel, storage: StorageProtocol,
                publish: suspend (groupId: AccountId, member: String?) -> GrouplairProtocol.Reply?) : this(
        createGroup = { name, description, members, protectedGroup, selfName ->
            (groupManager.createGroup(name, description, members, protectedGroup = protectedGroup,
                protectedSelfName = selfName).address as Address.Group).accountId
        },
        promote = { gid, member -> groupManager.promoteMember(gid, listOf(member), isRepromote = false) },
        proofFor = { gid ->
            GroupIdentity.proof(requireNotNull(storage.getUserED25519KeyPair()).secretKey.data, gid, requireNotNull(storage.getUserPublicKey()))
        },
        // Asking for the code twice gives the same code, so don't wait long for a request that got lost
        gregister = { gid, proof -> firstToFinish(everyMs = ASK_AGAIN_MS) { channel.gregister(gid.hexString, proof) } },
        publish = publish,
        oregister = { gid -> firstToFinish(everyMs = ASK_AGAIN_MS) { channel.oregister(gid.hexString) } },
    )

    enum class Stage { CREATING, ADDING_BOT, PUBLISHING }

    data class Outcome(val groupId: AccountId, val joinCode: String, val publishReply: GrouplairProtocol.Reply?)

    suspend fun createGrouplairGroup(
        name: String, description: String, public: Boolean,
        selfName: String? = null,
        onStage: (Stage, AccountId?) -> Unit,
    ): Outcome {
        val bot = AccountId(GrouplairProtocol.BOT_ID)
        onStage(Stage.CREATING, null)
        val groupId = createGroup(name, description, setOf(bot), true, selfName)
        onStage(Stage.ADDING_BOT, groupId)
        promote(groupId, bot)

        // Retried until the bot's admin rights (and our admin status) reach the gateway
        val proof = proofFor(groupId)
        var tries = 0
        var r = gregister(groupId, proof)
        while (r?.status != "ok" && (CreateGroupForm.shouldRetryPublish(r?.status, tries) ||
                    (r?.status == "denied" && tries < CreateGroupForm.MAX_PUBLISH_ATTEMPTS))) {
            tries++
            delay(retryDelayMs)
            r = gregister(groupId, proof)
        }
        check(r?.status == "ok") { "gregister: ${r?.status}" }
        if (!public) return Outcome(groupId, r!!.joinCode, null)

        onStage(Stage.PUBLISHING, groupId)
        val reply = publishWithRetry(groupId, proof.member)
        return Outcome(groupId, reply?.joinCode?.ifEmpty { null } ?: r!!.joinCode, reply)
    }

    /** Own ID group: not protected, bot as admin, real IDs. Private -> join code from oregister; public -> publish. */
    suspend fun createOwnIdGroup(
        name: String, description: String, public: Boolean,
        onStage: (Stage, AccountId?) -> Unit,
    ): Outcome {
        val bot = AccountId(GrouplairProtocol.BOT_ID)
        onStage(Stage.CREATING, null)
        val groupId = createGroup(name, description, setOf(bot), false, null)
        onStage(Stage.ADDING_BOT, groupId)
        promote(groupId, bot)
        if (!public) {
            var tries = 0
            var r = oregister(groupId)
            while (r?.status != "ok" && (CreateGroupForm.shouldRetryPublish(r?.status, tries) ||
                        (r?.status == "denied" && tries < CreateGroupForm.MAX_PUBLISH_ATTEMPTS))) {
                tries++
                delay(retryDelayMs)
                r = oregister(groupId)
            }
            check(r?.status == "ok") { "oregister: ${r?.status}" }
            return Outcome(groupId, r!!.joinCode, null)
        }
        onStage(Stage.PUBLISHING, groupId)
        val reply = publishWithRetry(groupId, null)
        return Outcome(groupId, reply?.joinCode.orEmpty(), reply)
    }

    private suspend fun publishWithRetry(groupId: AccountId, member: String?): GrouplairProtocol.Reply? {
        var attempt = 0
        while (true) {
            val reply = publish(groupId, member)
            if (!CreateGroupForm.shouldRetryPublish(reply?.status, attempt)) return reply
            attempt++
            delay(retryDelayMs)
        }
    }

    companion object { private const val ASK_AGAIN_MS = 12_000L }
}
