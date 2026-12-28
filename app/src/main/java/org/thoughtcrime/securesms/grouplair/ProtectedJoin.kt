package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.CancellationException
import org.session.libsession.messaging.groups.GroupManagerV2
import org.session.libsession.network.SnodeClock
import org.session.libsignal.utilities.AccountId
import org.session.libsignal.utilities.Hex
import org.session.libsignal.utilities.Log
import org.session.libsession.database.StorageProtocol
import javax.inject.Inject

/**
 * Join by code, also for protected Grouplair groups: when the bot answers "protected", the group is marked protected
 * (before anything creates its configs), we derive our group identity and ask the bot to invite THAT identity; the
 * member auth data comes back in the reply and is accepted like a normal invitation from the bot.
 */
class ProtectedJoin(
    private val join: suspend (code: String) -> GrouplairProtocol.Reply?,
    /** Asks the bot to invite our derived identity in [groupId] (the proof is built from the account key). */
    private val gjoin: suspend (code: String, groupId: AccountId) -> GrouplairProtocol.Reply?,
    private val markProtected: (AccountId) -> Unit,
    private val accept: suspend (groupId: AccountId, name: String, auth: ByteArray) -> Unit,
    /** Our own join: accept the invitation right away (no message request). */
    private val approve: suspend (groupId: AccountId) -> Unit,
    /** Our name inside the protected group (part 3); set before the long wait for the bot. */
    private val setSelfName: (groupId: AccountId, name: String) -> Unit,
) {
    @Inject constructor(channel: GrouplairBotChannel, groupManager: GroupManagerV2, storage: StorageProtocol, clock: SnodeClock,
                        avatars: GroupAvatarUploader) : this(
        join = { channel.join(it) },
        gjoin = { code, gid ->
            channel.gjoin(code, GroupIdentity.proof(requireNotNull(storage.getUserED25519KeyPair()).secretKey.data, gid,
                requireNotNull(storage.getUserPublicKey())))
        },
        markProtected = { GrouplairProtectedGroups.get().add(it) },
        accept = { gid, name, auth ->
            groupManager.handleInvitation(
                groupId = gid, groupName = name, authData = auth,
                inviter = AccountId(GrouplairProtocol.BOT_ID), inviterName = "grouplair.com",
                inviteMessageHash = "$OWN_HASH${gid.hexString.takeLast(16)}-${clock.currentTimeMillis()}",
                inviteMessageTimestamp = clock.currentTimeMillis(),
            )
        },
        approve = { gid -> groupManager.respondToInvitation(gid, approved = true) },
        setSelfName = avatars::setName,
    )

    /**
     * Same statuses as the bot's join reply; a successful protected join is reported as "invited". Never throws: a network
     * error counts as no answer (null). It crashed the app before (2026-12-28).
     */
    suspend fun join(code: String, selfName: String? = null): GrouplairProtocol.Reply? = try {
        joinOrThrow(code, selfName)
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Log.w(TAG, "join failed", e)
        null
    }

    private suspend fun joinOrThrow(code: String, selfName: String?): GrouplairProtocol.Reply? {
        val first = join.invoke(code) ?: return null
        if (first.status != "protected" || first.group.isEmpty()) return first
        val groupId = AccountId(first.group)
        markProtected(groupId)
        selfName?.trim()?.takeIf { it.isNotEmpty() }?.let { setSelfName(groupId, it) }
        val second = gjoin(code, groupId) ?: return null
        if (second.status != "ok" || second.auth.isEmpty()) return second
        accept(groupId, second.name.ifEmpty { first.name }, Hex.fromStringCondensed(second.auth))
        // We are a member from here on: the group is in the config, whatever still goes wrong while it is set up
        try {
            approve(groupId)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "joined, but setting up the group failed", e)
        }
        return second.copy(status = "invited", ok = true)
    }

    companion object {
        private const val TAG = "ProtectedJoin"
        private const val OWN_HASH = "grouplair-"

        /** Our own joins have no invite message; they carry a made-up hash. */
        fun isOwnHash(hash: String): Boolean = hash.startsWith(OWN_HASH)
    }
}
