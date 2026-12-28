package org.session.libsession.messaging.sending_receiving

import org.thoughtcrime.securesms.grouplair.firstToFinish
import androidx.annotation.VisibleForTesting
import com.google.protobuf.ByteString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.launch
import network.loki.messenger.libsession_util.Namespace
import network.loki.messenger.libsession_util.PRIORITY_HIDDEN
import network.loki.messenger.libsession_util.PRIORITY_VISIBLE
import network.loki.messenger.libsession_util.protocol.SessionProtocol
import network.loki.messenger.libsession_util.util.ExpiryMode
import org.session.libsession.database.MessageDataProvider
import org.session.libsession.database.StorageProtocol
import org.session.libsession.messaging.jobs.JobQueue
import org.session.libsession.messaging.jobs.MessageSendJob
import org.session.libsession.messaging.messages.Destination
import org.session.libsession.messaging.messages.Message
import org.session.libsession.messaging.messages.applyExpiryMode
import org.session.libsession.messaging.messages.control.DataExtractionNotification
import org.session.libsession.messaging.messages.control.ExpirationTimerUpdate
import org.session.libsession.messaging.messages.control.GroupUpdated
import org.session.libsession.messaging.messages.control.UnsendRequest
import org.session.libsession.messaging.messages.visible.LinkPreview
import org.session.libsession.messaging.messages.visible.Quote
import org.session.libsession.messaging.messages.visible.VisibleMessage
import org.session.libsession.messaging.open_groups.OpenGroupApi.Capability
import org.session.libsession.messaging.open_groups.OpenGroupMessage
import org.session.libsession.messaging.open_groups.api.CommunityApiExecutor
import org.session.libsession.messaging.open_groups.api.CommunityApiRequest
import org.session.libsession.messaging.open_groups.api.SendDirectMessageApi
import org.session.libsession.messaging.open_groups.api.SendMessageApi
import org.session.libsession.messaging.open_groups.api.execute
import org.session.libsession.network.SnodeClock
import org.session.libsession.snode.SnodeMessage
import org.session.libsession.utilities.Address
import org.session.libsession.utilities.Address.Companion.toAddress
import org.session.libsession.utilities.ConfigFactoryProtocol
import org.session.libsession.utilities.withGroupConfigs
import org.session.libsession.utilities.withMutableUserConfigs
import org.session.libsession.utilities.withUserConfigs
import org.session.libsignal.utilities.AccountId
import org.session.libsignal.utilities.Base64
import org.session.libsignal.utilities.Hex
import org.session.libsignal.utilities.IdPrefix
import org.session.libsignal.utilities.Log
import org.session.protos.SessionProtos
import org.thoughtcrime.securesms.api.snode.StoreMessageApi
import org.thoughtcrime.securesms.api.swarm.SwarmApiExecutor
import org.thoughtcrime.securesms.api.swarm.SwarmApiRequest
import org.thoughtcrime.securesms.api.swarm.execute
import org.thoughtcrime.securesms.auth.LoginStateRepository
import org.thoughtcrime.securesms.database.RecipientRepository
import org.thoughtcrime.securesms.dependencies.ManagerScope
import org.thoughtcrime.securesms.pro.ProStatusManager
import org.thoughtcrime.securesms.pro.copyFromLibSession
import org.thoughtcrime.securesms.service.ExpiringMessageManager
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import org.session.libsession.messaging.sending_receiving.link_preview.LinkPreview as SignalLinkPreview
import org.session.libsession.messaging.sending_receiving.quotes.QuoteModel as SignalQuote

@Singleton
class MessageSender @Inject constructor(
    private val storage: StorageProtocol,
    private val configFactory: ConfigFactoryProtocol,
    private val recipientRepository: RecipientRepository,
    private val messageDataProvider: MessageDataProvider,
    private val messageSendJobFactory: MessageSendJob.Factory,
    private val messageExpirationManager: ExpiringMessageManager,
    private val snodeClock: SnodeClock,
    private val communityApiExecutor: CommunityApiExecutor,
    private val sendCommunityMessageApiFactory: SendMessageApi.Factory,
    private val sendCommunityDirectMessageApiFactory: SendDirectMessageApi.Factory,
    private val swarmApiExecutor: SwarmApiExecutor,
    private val storeSnodeMessageApiFactory: StoreMessageApi.Factory,
    @param:ManagerScope private val scope: CoroutineScope,
    private val loginStateRepository: LoginStateRepository,
    private val jobQueue: Provider<JobQueue>,
    private val proStatusManager: Provider<ProStatusManager>,
    private val sendIdentity: Provider<org.thoughtcrime.securesms.grouplair.SendIdentity>,
    private val groupProfiles: Provider<org.thoughtcrime.securesms.grouplair.GroupProfiles>,
) {

    // Error
    sealed class Error(val description: String, cause: Throwable? = null) : Exception(description, cause) {
        class InvalidMessage : Error("Invalid message.")
        class ProtoConversionFailed(cause: Throwable) : Error("Couldn't convert message to proto.", cause)
        class NoUserED25519KeyPair : Error("Couldn't find user ED25519 key pair.")
        class SigningFailed : Error("Couldn't sign message.")
        class EncryptionFailed : Error("Couldn't encrypt message.")

        // Closed groups
        class InvalidClosedGroupUpdate : Error("Invalid group update.")

        internal val isRetryable: Boolean = when (this) {
            is InvalidMessage, is ProtoConversionFailed, is InvalidClosedGroupUpdate -> false
            else -> true
        }
    }


    private fun SessionProtos.DataMessage.Builder.copyProfileFromConfig() {
        configFactory.withUserConfigs {
            val pic = it.userProfile.getPic()

            profileBuilder.setDisplayName(it.userProfile.getName().orEmpty())
                .setProfilePicture(pic.url)
                .setLastUpdateSeconds(it.userProfile.getProfileUpdatedSeconds())

            setProfileKey(ByteString.copyFrom(pic.keyAsByteArray))
        }
    }

    private fun SessionProtos.MessageRequestResponse.Builder.copyProfileFromConfig() {
        configFactory.withUserConfigs {
            val pic = it.userProfile.getPic()

            profileBuilder.setDisplayName(it.userProfile.getName().orEmpty())
                .setProfilePicture(pic.url)
                .setLastUpdateSeconds(it.userProfile.getProfileUpdatedSeconds())

            setProfileKey(ByteString.copyFrom(pic.keyAsByteArray))
        }
    }

    /**
     * @param isSyncOfSentMessage [message] has already reached its recipient and this sends a copy to
     * our own swarm, as opposed to a first send there such as Note to Self.
     */
    suspend fun sendNonDurably(
        message: Message,
        destination: Destination,
        isSyncMessage: Boolean,
        isSyncOfSentMessage: Boolean = false,
        asGroup: AccountId? = null,
        dontWaitForOneNode: Boolean = false,
    ) {
        return if (destination is Destination.OpenGroup || destination is Destination.OpenGroupInbox) {
            sendToOpenGroupDestination(destination, message)
        } else {
            sendToSnodeDestination(destination, message, isSyncMessage, isSyncOfSentMessage, asGroup, dontWaitForOneNode)
        }
    }

    // Pre-launch no proof is ever attached, so a rotating-key signature would vouch for nothing
    private fun proRotatingEd25519PrivKey(): ByteArray? {
        if (!proStatusManager.get().isPostPro()) return null

        return configFactory.withUserConfigs { configs ->
            configs.userProfile.getProConfig()
        }?.rotatingPrivateKey?.data
    }

    private fun SessionProtos.DataMessage.Builder.copyProfileFrom(p: org.thoughtcrime.securesms.grouplair.GroupProfile) {
        profileBuilder.setDisplayName(p.name).setLastUpdateSeconds(p.updatedSeconds)
        if (p.picUrl != null && p.picKey != null) {
            profileBuilder.setProfilePicture(p.picUrl)
            setProfileKey(ByteString.copyFrom(p.picKey))
        }
    }

    private fun SessionProtos.MessageRequestResponse.Builder.copyProfileFrom(p: org.thoughtcrime.securesms.grouplair.GroupProfile) {
        profileBuilder.setDisplayName(p.name).setLastUpdateSeconds(p.updatedSeconds)
        if (p.picUrl != null && p.picKey != null) {
            profileBuilder.setProfilePicture(p.picUrl)
            setProfileKey(ByteString.copyFrom(p.picKey))
        }
    }

    /** [groupIdentity] = protected group whose identity sends: its own profile, never the Pro proof (spec §8). */
    private fun buildProto(msg: Message, groupIdentity: AccountId? = null, community: Boolean = false): SessionProtos.Content {
        try {
            val builder = SessionProtos.Content.newBuilder()

            msg.toProto(builder, messageDataProvider)

            // Attach pro proof.
            //
            // Routed through the one ACCESS function rather than checking expiry here: what we attach
            // when sending IS an access decision, and it previously honoured expiry but NOT revocation,
            // so a revoked proof we already knew about still went out on the wire.
            val proProof = if (groupIdentity != null) null else proStatusManager.get().currentUserProProofForAccess()
            if (proProof != null) {
                builder.proMessageBuilder.proofBuilder.copyFromLibSession(proProof)
            } else {
                // If we don't have any valid pro proof, clear the pro message
                builder.clearProMessage()
            }

            // Attach the user's profile if needed (a group identity: its own per-group profile)
            val groupProfile = groupIdentity?.let { groupProfiles.get().get(it) }
            when {
                builder.hasDataMessage() && groupProfile != null -> {
                    builder.dataMessageBuilder.clearProfile().clearProfileKey().copyProfileFrom(groupProfile)
                }

                builder.hasMessageRequestResponse() && groupProfile != null -> {
                    builder.messageRequestResponseBuilder.clearProfile().clearProfileKey().copyProfileFrom(groupProfile)
                }

                builder.hasDataMessage() && !builder.dataMessageBuilder.hasProfile() -> {
                    builder.dataMessageBuilder.copyProfileFromConfig()
                }

                builder.hasMessageRequestResponse() && !builder.messageRequestResponseBuilder.hasProfile() -> {
                    builder.messageRequestResponseBuilder.copyProfileFromConfig()
                }
            }

            // Grouplair: invisible marker so other Grouplair apps show our Pro features.
            // A group identity never carries the status emoji: it would link the identity to the account.
            // The VIP pass never goes to communities either: it is a signature over our real ID, so others could test
            // which account is behind a blinded ID.
            val vipLooks = org.thoughtcrime.securesms.grouplair.VipLooks.current
            val vip = if (groupIdentity != null || community) null else vipLooks?.ownPayload()
            val status = if (groupIdentity != null) 0 else org.thoughtcrime.securesms.grouplair.StatusEmojis.current?.ownStatusId(vip != null) ?: 0
            if (builder.hasDataMessage()) vipLooks?.renewLater()
            // Styled message of the owner; without the owner signature nobody would accept it anyway
            val look = if (vip?.ownerSig == null || msg !is VisibleMessage) null else msg.sentTimestamp?.let {
                org.thoughtcrime.securesms.grouplair.MessageLooks.current?.of(storage.getUserPublicKey(), it)
            }
            return org.thoughtcrime.securesms.grouplair.GrouplairMarker.mark(builder.build(), status = status, vip = vip, look = look)
        } catch (e: Exception) {
            throw Error.ProtoConversionFailed(e)
        }
    }

    // One-on-One Chats & Closed Groups
    fun buildWrappedMessageToSnode(destination: Destination, message: Message, isSyncMessage: Boolean,
                                   asGroup: AccountId? = null): SnodeMessage {
        val userPublicKey = storage.getUserPublicKey()
        // Grouplair: the account, or our identity in a protected group (group messages, private chats, bot requests)
        val identity = try {
            sendIdentity.get().resolve(destination, asGroup)
        } catch (e: org.thoughtcrime.securesms.grouplair.SendIdentity.LeftGroup) {
            throw Error.InvalidMessage()
        }
        // Set the timestamp, sender and recipient
        val messageSendTime = snodeClock.currentTimeMillis()
        if (message.sentTimestamp == null) {
            message.sentTimestamp =
                messageSendTime // Visible messages will already have their sent timestamp set
        }

        // Group messages keep the account as local sender (part 2 maps it); 1:1 as a group identity uses that identity
        message.sender = if (destination is Destination.ClosedGroup) userPublicKey else identity.senderId
        // SHARED CONFIG
        when (destination) {
            is Destination.Contact -> message.recipient = destination.publicKey
            is Destination.ClosedGroup -> message.recipient = destination.publicKey
            is Destination.OpenGroup,
            is Destination.OpenGroupInbox -> error("Destination should not be an open group.")
        }

        val isSelfSend = (message.recipient == userPublicKey)
        // Validate the message
        if (!message.isValid()) {
            throw Error.InvalidMessage()
        }
        // Stop here if this is a self-send, unless it's:
        // • a configuration message
        // • a sync message
        // • a closed group control message of type `new`
        if (isSelfSend
            && !isSyncMessage
            && message !is UnsendRequest
        ) {
            throw Error.InvalidMessage()
        }

        val proRotatingEd25519PrivKey = proRotatingEd25519PrivKey()

        val messagePlaintext = buildProto(message, identity.groupId).toByteArray()


        val messageContent = when (destination) {
            is Destination.Contact -> {
                SessionProtocol.encodeFor1o1(
                    plaintext = messagePlaintext,
                    myEd25519PrivKey = identity.edSecret,
                    timestampMs = message.sentTimestamp!!,
                    recipientPubKey = Hex.fromStringCondensed(destination.publicKey),
                    proRotatingEd25519PrivKey = if (identity.attachPro) proRotatingEd25519PrivKey else null,
                )
            }

            is Destination.ClosedGroup -> {
                // Protected Grouplair groups sign with the derived group identity, no Pro key (it links groups)
                SessionProtocol.encodeForGroup(
                    plaintext = messagePlaintext,
                    myEd25519PrivKey = identity.edSecret,
                    timestampMs = message.sentTimestamp!!,
                    groupEd25519PublicKey = Hex.fromStringCondensed(destination.publicKey),
                    groupEd25519PrivateKey = configFactory.withGroupConfigs(AccountId(destination.publicKey)) {
                        it.groupKeys.groupEncKey()
                    },
                    proRotatingEd25519PrivKey = if (identity.attachPro) proRotatingEd25519PrivKey else null,
                )
            }

            is Destination.OpenGroup,
            is Destination.OpenGroupInbox -> error("Destination should not be an open group.")
        }

        // Send the result
        return SnodeMessage(
            message.recipient!!,
            data = Base64.encodeBytes(messageContent),
            ttl = getSpecifiedTtl(message, isSyncMessage) ?: message.ttl,
            messageSendTime
        )
    }

    // One-on-One Chats & Closed Groups
    private suspend fun sendToSnodeDestination(
        destination: Destination,
        message: Message,
        isSyncMessage: Boolean = false,
        isSyncOfSentMessage: Boolean = false,
        asGroup: AccountId? = null,
        dontWaitForOneNode: Boolean = false,
    ) {
        // Set the failure handler (need it here already for precondition failure handling)
        fun handleFailure(error: Exception) {
            handleFailedMessageSend(message, error, isSyncMessage)
        }

        try {
            val snodeMessage = buildWrappedMessageToSnode(destination, message, isSyncMessage, asGroup)
            val sendResult = runCatching {
                when (destination) {
                    is Destination.ClosedGroup -> {
                        val groupAuth = requireNotNull(configFactory.getGroupAuth(AccountId(destination.publicKey))) {
                            "Unable to authorize group message send"
                        }

                        swarmApiExecutor.execute(
                            SwarmApiRequest(
                                swarmPubKeyHex = destination.publicKey,
                                api = storeSnodeMessageApiFactory.create(
                                    message = snodeMessage,
                                    auth = groupAuth,
                                    namespace = Namespace.GROUP_MESSAGES(),
                                )
                            )
                        )
                    }
                    is Destination.Contact -> {
                        // Grouplair: the same encrypted message at a second node is the same message, so nobody gets it twice
                        firstToFinish(attempts = if (dontWaitForOneNode) 4 else 1, retryFailures = false) {
                            swarmApiExecutor.execute(
                                SwarmApiRequest(
                                    swarmPubKeyHex = destination.publicKey,
                                    api = storeSnodeMessageApiFactory.create(
                                        message = snodeMessage,
                                        auth = null,
                                        namespace = Namespace.DEFAULT()
                                    )
                                )
                            )
                        }
                    }
                    is Destination.OpenGroup,
                    is Destination.OpenGroupInbox -> throw IllegalStateException("Destination should not be an open group.")
                }
            }


            if (sendResult.isSuccess) {
                message.serverHash = sendResult.getOrThrow().hash
                handleSuccessfulMessageSend(message, destination, isSyncMessage, isSyncOfSentMessage = isSyncOfSentMessage,
                    asGroup = asGroup)
            } else {
                throw sendResult.exceptionOrNull()!!
            }
        } catch (exception: Exception) {
            if (exception !is CancellationException) {
                handleFailure(exception)
            }

            throw exception
        }
    }

    private fun getSpecifiedTtl(
        message: Message,
        isSyncMessage: Boolean
    ): Long? {
        // For ClosedGroupControlMessage or GroupUpdateMemberLeftMessage, the expiration timer doesn't apply
        if (message is GroupUpdated && (
                message.inner.hasMemberLeftMessage() ||
                message.inner.hasInviteMessage() ||
                message.inner.hasInviteResponse() ||
                message.inner.hasDeleteMemberContent() ||
                message.inner.hasPromoteMessage())) {
            return null
        }

        // Otherwise the expiration configuration applies
        return message.run {
            (if (isSyncMessage && this is VisibleMessage) syncTarget else recipient)
                ?.let(Address::fromSerialized)
                ?.let(recipientRepository::getRecipientSync)
                ?.expiryMode
                ?.takeIf { it is ExpiryMode.AfterSend || isSyncMessage }
                ?.expiryMillis
                ?.takeIf { it > 0 }
        }
    }

    // Open Groups
    private suspend fun sendToOpenGroupDestination(destination: Destination, message: Message) {
        if (message.sentTimestamp == null) {
            message.sentTimestamp = snodeClock.currentTimeMillis()
        }
        // Attach the blocks message requests info
        configFactory.withUserConfigs { configs ->
            if (message is VisibleMessage) {
                message.blocksMessageRequests = !configs.userProfile.getCommunityMessageRequests()
            }
        }
        var serverCapabilities: List<String>
        var blindedPublicKey: ByteArray? = null
        val loggedInState = loginStateRepository.requireLoggedInState()
        when (destination) {
            is Destination.OpenGroup -> {
                serverCapabilities = storage.getServerCapabilities(destination.server).orEmpty()
                storage.getOpenGroupPublicKey(destination.server)?.let {
                    blindedPublicKey = loggedInState
                        .getBlindedKeyPair(serverUrl = destination.server, serverPubKeyHex = it)
                        .pubKey.data
                }
            }
            is Destination.OpenGroupInbox -> {
                serverCapabilities = storage.getServerCapabilities(destination.server).orEmpty()
                blindedPublicKey = loggedInState
                    .getBlindedKeyPair(serverUrl = destination.server,
                        serverPubKeyHex = destination.serverPublicKey)
                    .pubKey.data
            }

            is Destination.ClosedGroup,
            is Destination.Contact -> error("Destination must be an open group.")
        }
        val messageSender = if (serverCapabilities.contains(Capability.BLIND.name.lowercase()) && blindedPublicKey != null) {
            AccountId(IdPrefix.BLINDED, blindedPublicKey).hexString
        } else {
            AccountId(IdPrefix.UN_BLINDED, loggedInState.accountEd25519KeyPair.pubKey.data).hexString
        }
        message.sender = messageSender

        try {
            val content = buildProto(message, community = true)

            when (destination) {
                is Destination.OpenGroup -> {
                    val whisperMods = if (destination.whisperTo.isEmpty() && destination.whisperMods) "mods" else null
                    message.recipient = "${destination.server}.${destination.roomToken}.${destination.whisperTo}.$whisperMods"
                    // Validate the message
                    if (message !is VisibleMessage || !message.isValid()) {
                        throw Error.InvalidMessage()
                    }
                    val plaintext = SessionProtocol.encodeForCommunity(
                        plaintext = content.toByteArray(),
                        proRotatingEd25519PrivKey = proRotatingEd25519PrivKey(),
                    )

                    val openGroupMessage = OpenGroupMessage(
                        sender = message.sender,
                        sentTimestamp = message.sentTimestamp!!,
                        base64EncodedData = Base64.encodeBytes(plaintext),
                    )

                    val response = communityApiExecutor.execute(
                        CommunityApiRequest(
                            serverBaseUrl = destination.server,
                            api = sendCommunityMessageApiFactory.create(
                                room = destination.roomToken,
                                message = openGroupMessage,
                                fileIds = destination.fileIds
                            )
                        ),
                    )

                    message.openGroupServerMessageID = response.id
                    handleSuccessfulMessageSend(message, destination, openGroupSentTimestamp = response.postedMills)
                    return
                }
                is Destination.OpenGroupInbox -> {
                    message.recipient = destination.blindedPublicKey
                    // Validate the message
                    if (message !is VisibleMessage || !message.isValid()) {
                        throw Error.InvalidMessage()
                    }
                    val ciphertext = SessionProtocol.encodeForCommunityInbox(
                        plaintext = content.toByteArray(),
                        myEd25519PrivKey = loggedInState.accountEd25519KeyPair.secretKey.data,
                        timestampMs = message.sentTimestamp!!,
                        recipientPubKey = Hex.fromStringCondensed(destination.blindedPublicKey),
                        communityServerPubKey = Hex.fromStringCondensed(destination.serverPublicKey),
                        proRotatingEd25519PrivKey = null,
                    )

                    val response = communityApiExecutor.execute(CommunityApiRequest(
                        serverBaseUrl = destination.server,
                        api = sendCommunityDirectMessageApiFactory.create(
                            recipient = destination.blindedPublicKey.toAddress() as Address.Blinded,
                            messageContent = Base64.encodeBytes(ciphertext)
                        )
                    ))

                    message.openGroupServerMessageID = response.id
                    handleSuccessfulMessageSend(message, destination,
                        openGroupSentTimestamp = response.postedAt?.toEpochMilli() ?: 0L)
                    return
                }
                else -> throw IllegalStateException("Invalid destination.")
            }
        } catch (exception: Exception) {
            if (exception !is CancellationException) handleFailedMessageSend(message, exception)
            throw exception
        }
    }

    // Result Handling
    @VisibleForTesting
    internal fun handleSuccessfulMessageSend(
        message: Message,
        destination: Destination,
        isSyncMessage: Boolean = false,
        openGroupSentTimestamp: Long = -1,
        isSyncOfSentMessage: Boolean = false,
        asGroup: AccountId? = null,
    ) {
        val userPublicKey = storage.getUserPublicKey()!!
        // Ignore future self-sends
        storage.addReceivedMessageTimestamp(message.sentTimestamp!!)
        message.id?.let { messageId ->
            if (openGroupSentTimestamp != -1L && message is VisibleMessage) {
                storage.addReceivedMessageTimestamp(openGroupSentTimestamp)
                message.sentTimestamp = openGroupSentTimestamp
            }

            // When the sync message is successfully sent, the hash value of this TSOutgoingMessage
            // will be replaced by the hash value of the sync message. Since the hash value of the
            // real message has no use when we delete a message. It is OK to let it be.
            message.serverHash?.let {
                storage.setMessageServerHash(messageId, it)
            }

            // in case any errors from previous sends
            storage.clearErrorMessage(messageId)

            // Track the open group server message ID
            val messageIsAddressedToCommunity = message.openGroupServerMessageID != null && (destination is Destination.OpenGroup)
            if (messageIsAddressedToCommunity) {
                val address = Address.Community(destination.server, destination.roomToken)
                val communityThreadID = storage.getThreadId(address)
                if (communityThreadID != null && communityThreadID >= 0) {
                    storage.setOpenGroupServerMessageID(
                        messageID = messageId,
                        serverID = message.openGroupServerMessageID!!,
                        threadID = communityThreadID
                    )
                }
            }

            // Mark the message as sent.
            storage.markAsSent(messageId)

            // Update the message sent timestamp
            storage.updateSentTimestamp(messageId, message.sentTimestamp!!)

            // Start the disappearing messages timer if needed
            if (isSyncOfSentMessage) {
                messageExpirationManager.onMessageSynced(message)
            } else {
                messageExpirationManager.onMessageSent(message)
            }
        } ?: run {
            storage.updateReactionIfNeeded(message, message.sender?:userPublicKey, openGroupSentTimestamp)
        }
        // Sync the message if:
        // • the destination was a contact
        // • we didn't sync it already
        // • the message is NOT a DataExtractionNotification
        // • it was NOT sent as a Grouplair group identity (that would put the private chat in our real account's swarm)
        if (destination is Destination.Contact && !isSyncMessage && message !is DataExtractionNotification &&
            sendIdentity.get().groupFor(destination, asGroup) == null) {
            if (message is VisibleMessage) message.syncTarget = destination.publicKey
            if (message is ExpirationTimerUpdate) message.syncTarget = destination.publicKey

            scheduleSyncToSelf(message, userPublicKey)
        }
    }

    /**
     * A stored message's sync must be a persisted job rather than a coroutine. The message has
     * already reached its recipient, so a failed sync leaves it showing "Failed to sync", and only a
     * job is retried and resumed after a restart. A message with no stored record has no status to get
     * stuck, and includes call signalling that must not be replayed late, so its sync stays best-effort.
     */
    @VisibleForTesting
    internal fun scheduleSyncToSelf(message: Message, userPublicKey: String) {
        val messageId = message.id
        if (messageId != null) {
            storage.markAsSyncing(messageId)
            jobQueue.get().add(
                messageSendJobFactory.create(
                    message = message,
                    destination = Destination.Contact(userPublicKey),
                    isSyncOfSentMessage = true,
                )
            )
        } else {
            scope.launch {
                try {
                    sendToSnodeDestination(
                        Destination.Contact(userPublicKey),
                        message,
                        isSyncMessage = true,
                        isSyncOfSentMessage = true,
                    )
                } catch (ec: Exception) {
                    Log.e("MessageSender", "Unable to send sync message", ec)
                }
            }
        }
    }

    fun handleFailedMessageSend(message: Message, error: Exception, isSyncMessage: Boolean = false) {
        val messageId = message.id ?: return

        // no need to handle if message is marked as deleted
        if (messageDataProvider.isDeletedMessage(messageId)){
            return
        }

        if (isSyncMessage) storage.markAsSyncFailed(messageId, error)
        else storage.markAsSentFailed(messageId, error)
    }

    // Convenience
    fun send(message: VisibleMessage, address: Address, quote: SignalQuote?, linkPreview: SignalLinkPreview?) {
        val messageId = message.id
        if (messageId?.mms == true) {
            message.attachmentIDs.addAll(messageDataProvider.getAttachmentIDsFor(messageId.id))
        }
        message.quote = Quote.from(quote)
        message.linkPreview = LinkPreview.from(linkPreview)
        message.linkPreview?.let { linkPreview ->
            if (linkPreview.attachmentID == null && messageId?.mms == true) {
                messageDataProvider.getLinkPreviewAttachmentIDFor(messageId.id)?.let { attachmentID ->
                    linkPreview.attachmentID = attachmentID
                    message.attachmentIDs.remove(attachmentID)
                }
            }
        }
        send(message, address)
    }

    @JvmOverloads
    fun send(message: Message, address: Address, statusCallback: SendChannel<Result<Unit>>? = null) {
        val threadID = storage.getThreadId(address)
        message.applyExpiryMode(address)
        message.threadID = threadID
        val destination = Destination.from(address, configFactory)
        val job = messageSendJobFactory.create(message, destination, statusCallback)
        jobQueue.get().add(job)

        // if we are sending a 'Note to Self' make sure it is not hidden
        if( message is VisibleMessage &&
            address.toString() == storage.getUserPublicKey() &&
            // only show the NTS if it is currently marked as hidden
            configFactory.withUserConfigs { it.userProfile.getNtsPriority() == PRIORITY_HIDDEN }
        ){
            // update config in case it was marked as hidden there
            configFactory.withMutableUserConfigs {
                it.userProfile.setNtsPriority(PRIORITY_VISIBLE)
            }
        }
    }

    suspend fun sendAndAwait(message: Message, address: Address) {
        val resultChannel = Channel<Result<Unit>>()
        send(message, address, resultChannel)
        resultChannel.receive().getOrThrow()
    }

    suspend fun sendNonDurably(message: Message, address: Address, isSyncMessage: Boolean, asGroup: AccountId? = null) {
        val threadID = storage.getThreadId(address)
        message.threadID = threadID
        val destination = Destination.from(address, configFactory)
        sendNonDurably(message, destination, isSyncMessage, asGroup = asGroup, dontWaitForOneNode = true)
    }
}