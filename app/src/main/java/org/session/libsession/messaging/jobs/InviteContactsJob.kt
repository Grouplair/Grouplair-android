package org.session.libsession.messaging.jobs

import android.app.Application
import android.widget.Toast
import com.google.protobuf.ByteString
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import network.loki.messenger.libsession_util.ED25519
import network.loki.messenger.libsession_util.util.GroupMember
import org.session.libsession.database.StorageProtocol
import org.session.libsession.messaging.groups.GroupInviteException
import org.session.libsession.messaging.messages.Destination
import org.session.libsession.messaging.messages.control.GroupUpdated
import org.session.libsession.messaging.sending_receiving.MessageSender
import org.session.libsession.messaging.utilities.Data
import org.session.libsession.messaging.utilities.MessageAuthentication.buildGroupInviteSignature
import org.session.libsession.network.SnodeClock
import org.session.libsession.utilities.ConfigFactoryProtocol
import org.session.libsession.utilities.getGroup
import org.session.libsession.utilities.withGroupConfigs
import org.session.libsession.utilities.withMutableGroupConfigs
import org.session.libsignal.utilities.AccountId
import org.session.libsignal.utilities.Log
import org.session.protos.SessionProtos.GroupUpdateInviteMessage
import org.session.protos.SessionProtos.GroupUpdateMessage
import org.thoughtcrime.securesms.database.RecipientRepository
import org.thoughtcrime.securesms.grouplair.InviteQueue

class InviteContactsJob @AssistedInject constructor(
    private val sendIdentity: org.thoughtcrime.securesms.grouplair.SendIdentity,
    @Assisted val groupSessionId: String,
    @Assisted val memberSessionIds: Array<String>,
    @Assisted val isReinvite: Boolean,
    private val configFactory: ConfigFactoryProtocol,
    private val messageSender: MessageSender,
    private val snodeClock: SnodeClock,
    private val application: Application,
    private val recipientRepository: RecipientRepository,
    private val storage: StorageProtocol,
    private val inviteProgress: org.thoughtcrime.securesms.grouplair.InviteProgress,
    private val network: org.thoughtcrime.securesms.util.NetworkConnectivity,
) : Job {

    companion object {
        const val KEY = "InviteContactJob"
        private const val GROUP = "group"
        private const val MEMBER = "member"
        private const val REINVITE = "reinvite"
        private const val SAVE_AGAIN_AFTER_MS = 5_000L

    }

    override var delegate: JobDelegate? = null
    override var id: String? = null
    override var failureCount: Int = 0
    override val maxFailureCount: Int = 1

    /** Who still has to be sent an invite; this is what gets stored. */
    @Volatile private var remaining: List<String> = memberSessionIds.toList()

    private fun handleSuccess(dispatcherName: String) {
        delegate?.handleJobSucceeded(this, dispatcherName)
    }

    override suspend fun execute(dispatcherName: String) {
        val group = requireNotNull(configFactory.getGroup(AccountId(groupSessionId))) {
            "Group must exist to invite"
        }

        val adminKey = requireNotNull(group.adminKey) {
            "User must be admin of group to invite"
        }

        val sessionId = AccountId(groupSessionId)

        val failures = mutableListOf<Pair<String, Throwable>>()
        val everything = LinkedHashMap<String, Result<Unit>>()

        // Grouplair: a few at a time, see InviteQueue
        inviteProgress.begin(groupSessionId, remaining.distinct().size)
        var complete = false
        try {
            complete = InviteQueue().run(
                ids = remaining,
                stillWanted = {
                    configFactory.getGroup(sessionId)?.let { !it.kicked && !it.destroyed && it.hasAdminKey() } == true
                },
                send = { memberSessionId -> sendInvite(sessionId, memberSessionId, adminKey.data) },
                online = { network.networkAvailable.first { it } },
                progress = { people -> inviteProgress.advance(groupSessionId, people) },
            ) { results, left ->
                saveResults(sessionId, results)
                everything += results
                results.forEach { (id, result) -> result.exceptionOrNull()?.let { failures += id to it } }

                // After a restart of the app the job goes on with the people it had not reached yet
                remaining = left
                if (left.isNotEmpty() && id != null) storage.persistJob(this)
            }
            // While people join and leave, the bot changes the same member list; statuses can get lost in that. Once more at the end
            // (only what differs is changed, and nobody who accepted).
            if (complete && everything.size > InviteQueue.AT_ONCE) {
                kotlinx.coroutines.delay(SAVE_AGAIN_AFTER_MS)
                saveResults(sessionId, everything)
            }
        } finally {
            inviteProgress.failed(groupSessionId, failures.map { it.first })
            inviteProgress.end(groupSessionId, complete)
        }

        val groupName = configFactory.withGroupConfigs(sessionId) { it.groupInfo.getName() }
            ?: configFactory.getGroup(sessionId)?.name

        // assume job "success" even if we fail, the state of invites is tracked outside of this job
        handleSuccess(dispatcherName)

        // if there are failed invites, display a message
        if (failures.isNotEmpty()) {
            // show the failure toast
            val (_, firstError) = failures.first()

            // Add the rest of the exceptions as suppressed
            for ((_, suppressed) in failures.asSequence().drop(1)) {
                if (suppressed !== firstError) firstError.addSuppressed(suppressed)
            }

            Log.w("InviteContactsJob", "Failed to invite contacts", firstError)

            GroupInviteException(
                isPromotion = false,
                inviteeAccountIds = failures.map { it.first },
                groupName = groupName.orEmpty(),
                underlying = firstError,
                isReinvite = isReinvite
            ).format(application, recipientRepository
            ).let {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        application,
                        it,
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private suspend fun sendInvite(sessionId: AccountId, memberSessionId: String, adminKey: ByteArray) {
        val memberId = AccountId(memberSessionId)
        val (groupName, subAccount) = configFactory.withMutableGroupConfigs(sessionId) { configs ->
            configs.groupInfo.getName() to configs.groupKeys.makeSubAccount(memberSessionId)
        }

        val timestamp = snodeClock.currentTimeMillis()
        val signature = ED25519.sign(
            ed25519PrivateKey = adminKey,
            message = buildGroupInviteSignature(memberId, timestamp),
        )

        val groupInvite = GroupUpdateInviteMessage.newBuilder()
            .setGroupSessionId(groupSessionId)
            .setMemberAuthData(ByteString.copyFrom(subAccount))
            .setAdminSignature(ByteString.copyFrom(signature))
            .setName(groupName)
        val message = GroupUpdateMessage.newBuilder()
            .setInviteMessage(groupInvite)
            .build()
        val update = GroupUpdated(message).apply {
            sentTimestamp = timestamp
        }

        // Grouplair: in a protected group the invitation comes from our group identity
        messageSender.sendNonDurably(update, Destination.Contact(memberSessionId), false,
            asGroup = sendIdentity.forGroupControl(sessionId),
            // One server in the network that doesn't answer held up the counter for minutes (2026-12-28)
            dontWaitForOneNode = true)
    }

    private fun saveResults(sessionId: AccountId, results: Map<String, Result<Unit>>) {
        configFactory.withMutableGroupConfigs(sessionId) { configs ->
            results.forEach { (memberSessionId, result) ->
                configs.groupMembers.get(memberSessionId)?.let { member ->
                    // A re-invite reaches members who already accepted, and the outcome of
                    // sending them another invitation says nothing about a membership they
                    // already have - recording it would drag them back to "invite sent" for
                    // everyone in the group. isAdminOrBeingPromoted covers the admin flag and a
                    // promotion still in flight, which is the same membership seen later on.
                    val status = configs.groupMembers.status(member)
                    if (status == GroupMember.Status.INVITE_ACCEPTED ||
                        member.isAdminOrBeingPromoted(status)) {
                        return@let
                    }

                    if (result.isFailure) {
                        member.setInviteFailed()
                    } else {
                        member.setInviteSent()
                    }
                    configs.groupMembers.set(member)
                }
            }
        }
    }

    override fun serialize(): Data =
        Data.Builder()
            .putString(GROUP, groupSessionId)
            .putStringArray(MEMBER, remaining.toTypedArray())
            .putBoolean(REINVITE, isReinvite)
            .build()

    override fun getFactoryKey(): String = KEY

    @AssistedFactory
    abstract class Factory : Job.DeserializeFactory<InviteContactsJob> {
        abstract fun create(
            groupSessionId: String,
            memberSessionIds: Array<String>,
            isReinvite: Boolean
        ): InviteContactsJob

        override fun create(data: Data): InviteContactsJob? {
            val groupSessionId = data.getString(GROUP) ?: return null
            val memberSessionIds = data.getStringArray(MEMBER) ?: return null
            val reinvite = data.getBooleanOrDefault(REINVITE, false)
            return create(
                groupSessionId = groupSessionId,
                memberSessionIds = memberSessionIds,
                isReinvite = reinvite
            )
        }
    }
}