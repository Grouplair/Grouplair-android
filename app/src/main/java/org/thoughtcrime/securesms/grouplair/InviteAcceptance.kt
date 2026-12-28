package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import network.loki.messenger.libsession_util.util.GroupMember
import org.session.libsession.messaging.messages.Destination
import org.session.libsession.messaging.messages.control.GroupUpdated
import org.session.libsession.messaging.sending_receiving.MessageSender
import org.session.libsession.utilities.ConfigFactoryProtocol
import org.session.libsession.utilities.withGroupConfigs
import org.session.libsignal.utilities.AccountId
import org.session.libsignal.utilities.Log
import org.session.protos.SessionProtos
import org.thoughtcrime.securesms.dependencies.ManagerScope
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Tells a group that we accepted its invite, and keeps trying: Session sends this once and ignores a failure, after
 * which everybody sees "Invite sent" under our name forever.
 */
@Singleton
class InviteAcceptance(
    private val send: suspend (AccountId) -> Unit,
    private val stillInvited: (AccountId) -> Boolean,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) {
    @Inject constructor(sender: Provider<MessageSender>, configFactory: ConfigFactoryProtocol, groupSelf: GroupSelf,
                        @ManagerScope scope: CoroutineScope) : this(
        send = { gid ->
            val response = SessionProtos.GroupUpdateMessage.newBuilder()
                .setInviteResponse(SessionProtos.GroupUpdateInviteResponseMessage.newBuilder().setIsApproved(true))
            sender.get().sendNonDurably(GroupUpdated(response.build()), Destination.ClosedGroup(gid.hexString), isSyncMessage = false)
        },
        stillInvited = { gid ->
            configFactory.withGroupConfigs(gid) { c ->
                groupSelf.selfId(gid)?.let { c.groupMembers.get(it.hexString) }?.let { c.groupMembers.status(it) } in PENDING
            }
        },
        scope = scope,
    ) {
        current = this
    }

    private val lastTry = HashMap<String, Long>()

    /** Up to five attempts, about a minute in total. */
    suspend fun announce(group: AccountId): Boolean {
        for (wait in WAITS_MS) {
            delay(wait)
            try {
                send(group)
                return true
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w("InviteAcceptance", "not sent, trying again", e)
            }
        }
        return false
    }

    fun announceLater(group: AccountId) { scope.launch { announce(group) } }

    /** An opened group that still has us as invited: say it again (at most every ten minutes). */
    fun repairLater(group: AccountId) {
        scope.launch {
            if (!runCatching { stillInvited(group) }.getOrDefault(false)) return@launch
            synchronized(lastTry) {
                lastTry[group.hexString]?.let { if (now() - it < REPEAT_MS) return@launch }
                lastTry[group.hexString] = now()
            }
            announce(group)
        }
    }

    companion object {
        /** The app's instance, for places without DI. */
        @Volatile var current: InviteAcceptance? = null
        private val WAITS_MS = longArrayOf(0, 3_000, 8_000, 15_000, 30_000)
        private const val REPEAT_MS = 10 * 60_000L
        private val PENDING = setOf(GroupMember.Status.INVITE_SENT, GroupMember.Status.INVITE_SENDING,
            GroupMember.Status.INVITE_FAILED, GroupMember.Status.INVITE_NOT_SENT)
    }
}
