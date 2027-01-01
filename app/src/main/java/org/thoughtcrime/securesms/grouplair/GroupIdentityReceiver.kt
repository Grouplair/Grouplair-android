package org.thoughtcrime.securesms.grouplair

import network.loki.messenger.libsession_util.Namespace
import org.session.libsession.database.StorageProtocol
import org.session.libsession.messaging.messages.Message.Companion.senderOrSync
import org.session.libsession.messaging.messages.visible.VisibleMessage
import org.session.libsession.messaging.sending_receiving.MessageParser
import org.session.libsession.messaging.sending_receiving.ReceivedMessageProcessor
import org.session.libsession.utilities.Address
import org.session.libsession.utilities.Address.Companion.toAddress
import org.session.libsignal.utilities.AccountId
import org.session.libsignal.utilities.Log
import org.thoughtcrime.securesms.database.ReceivedMessageHashDatabase
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Processes messages that arrived for one of our group identities (from its swarm poll or a push): decrypt with the
 * derived key, let [GroupIdentityInbox] decide, then the normal pipeline (bot replies are taken out there).
 */
@Singleton
class GroupIdentityReceiver @Inject constructor(
    private val storage: StorageProtocol,
    private val messageParser: MessageParser,
    private val processor: ReceivedMessageProcessor,
    private val receivedMessageHashDatabase: ReceivedMessageHashDatabase,
    private val inbox: GroupIdentityInbox,
) {
    class Raw(val data: ByteArray, val hash: String?, val timestampMs: Long, val expiryMs: Long?)

    /** Returns the messages that must be offered again later, because the DM policy is not known yet. */
    fun process(groupId: AccountId, messages: List<Raw>): List<Raw> {
        if (messages.isEmpty()) return emptyList()
        val accountSecret = storage.getUserED25519KeyPair()?.secretKey?.data ?: return messages
        val later = mutableListOf<Raw>()
        val kp = GroupIdentity.derive(accountSecret, groupId)
        val identity = GroupIdentity.accountId(kp)
        val namespace = Namespace.DEFAULT()
        processor.startProcessing("GrouplairIdentity") { ctx ->
            for (message in messages) {
                // Already handled (the identity swarm is fetched in full after a restart): skip before decrypting
                if (message.hash != null && receivedMessageHashDatabase.isDuplicate(identity.hexString, namespace, message.hash)) continue
                try {
                    val result = messageParser.parse1o1Message(
                        data = message.data,
                        serverHash = message.hash,
                        currentUserEd25519PrivKey = kp.secretKey.data,
                        currentUserId = identity,
                        serverTimestampMs = message.timestampMs,
                        serverExpiryMs = message.expiryMs,
                    )
                    val text = (result.message as? VisibleMessage)?.text
                    val decision = inbox.admit(groupId, result.message.sender.orEmpty(), text)
                    Log.d("GroupIdentityReceiver", "${result.message.javaClass.simpleName} from ${result.message.sender.orEmpty().take(8)} " +
                        "in ${groupId.hexString.take(8)}: $decision")
                    // LATER (DM policy not known yet): leave it unseen, the next poll offers it again
                    if (decision == GroupIdentityInbox.Decision.LATER) {
                        // The parser remembered its timestamp for de-duplication; forget it, or the retry is "Duplicate"
                        result.message.sentTimestamp?.let {
                            storage.removeReceivedMessageTimestamps(setOf(MessageParser.duplicateKey(result.message.sender.orEmpty(), it, result.message.isSenderSelf)))
                        }
                        later += message
                        continue
                    }
                    if (message.hash != null && receivedMessageHashDatabase.checkOrUpdateDuplicateState(
                            swarmPublicKey = identity.hexString, namespace = namespace, hash = message.hash)) continue
                    if (decision == GroupIdentityInbox.Decision.REJECT) continue
                    processor.processSwarmMessage(
                        threadAddress = result.message.senderOrSync.toAddress() as Address.Conversable,
                        message = result.message,
                        proto = result.proto,
                        context = ctx,
                        pro = null, // group identities carry no Pro (spec §8)
                    )
                } catch (e: Exception) {
                    Log.e("GroupIdentityReceiver", "Error while processing a group identity message ${message.hash}", e)
                }
            }
        }
        return later
    }
}
