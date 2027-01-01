package org.session.libsession.database

import org.thoughtcrime.securesms.database.model.MessageId

data class ServerHashToMessageId(
    val serverHash: String,
    /**
     * This will only be the "sender" when the message is incoming, when the message is outgoing,
     * the value here could be the receiver of the message, it's better not to rely on opposite
     * meaning of this field.
     */
    val sender: String,
    val messageId: MessageId,
    val isOutgoing: Boolean,
)

/** The hashes of messages that were sent by [sender] ([senderIsMe]: by us, see [ServerHashToMessageId.sender]). */
fun hashesSentBy(known: List<ServerHashToMessageId>, sender: String, senderIsMe: Boolean): Set<String> =
    known.filter { if (senderIsMe) it.isOutgoing else !it.isOutgoing && it.sender == sender }.mapTo(hashSetOf()) { it.serverHash }
