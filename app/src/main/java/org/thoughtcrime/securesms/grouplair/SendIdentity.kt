package org.thoughtcrime.securesms.grouplair

import network.loki.messenger.libsession_util.util.KeyPair
import org.session.libsession.database.StorageProtocol
import org.session.libsession.messaging.messages.Destination
import org.session.libsession.utilities.ConfigFactoryProtocol
import org.session.libsignal.utilities.AccountId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Who we are for one send (spec §4 "all group traffic is sent from the group identity"): the account, or our derived
 * identity in a protected group — for messages into that group, private chats with its members, and bot requests
 * about it. A group identity never attaches the Pro proof (it links identities) and never syncs to our own swarm.
 */
@Singleton
class SendIdentity(
    private val accountId: () -> String?,
    private val accountSecret: () -> ByteArray?,
    private val derive: (ByteArray, AccountId) -> KeyPair,
    private val idOf: (KeyPair) -> AccountId,
    private val isProtected: (AccountId) -> Boolean,
    private val groupDms: GroupDms,
) {
    @Inject constructor(storage: StorageProtocol, configFactory: ConfigFactoryProtocol, groupDms: GroupDms) : this(
        accountId = { storage.getUserPublicKey() },
        accountSecret = { storage.getUserED25519KeyPair()?.secretKey?.data },
        derive = GroupIdentity::derive,
        idOf = GroupIdentity::accountId,
        isProtected = { configFactory.isGrouplairProtected(it) },
        groupDms = groupDms,
    )

    class Identity(val groupId: AccountId?, val senderId: String, val edSecret: ByteArray) {
        val attachPro: Boolean get() = groupId == null
        val syncToSelf: Boolean get() = groupId == null
    }

    class LeftGroup : IllegalStateException("You left this group")

    /** The protected group whose identity sends to [destination], or null for the account. */
    fun groupFor(destination: Destination, asGroup: AccountId? = null): AccountId? = asGroup ?: when (destination) {
        is Destination.ClosedGroup -> AccountId(destination.publicKey).takeIf(isProtected)
        is Destination.Contact -> groupDms.groupFor(destination.publicKey)
        else -> null
    }

    /** Invites/promotions we send for a group (e.g. to the bot): as our identity when the group is protected. */
    fun forGroupControl(groupId: AccountId): AccountId? = groupId.takeIf(isProtected)

    fun resolve(destination: Destination, asGroup: AccountId?): Identity {
        val secret = requireNotNull(accountSecret()) { "Missing user key" }
        val group = groupFor(destination, asGroup)
            ?: return Identity(null, requireNotNull(accountId()), secret)
        if (destination is Destination.Contact && asGroup == null && groupDms.isLeft(group)) throw LeftGroup()
        val kp = derive(secret, group)
        return Identity(group, idOf(kp).hexString, kp.secretKey.data)
    }
}
