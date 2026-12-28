package org.thoughtcrime.securesms.grouplair

import network.loki.messenger.libsession_util.util.KeyPair
import org.session.libsession.database.StorageProtocol
import org.session.libsession.snode.OwnedSwarmAuth
import org.session.libsignal.utilities.AccountId
import org.session.libsignal.utilities.Hex
import javax.inject.Inject
import javax.inject.Singleton

/** Our identities in the protected groups we are still in: derived ID -> group, plus their own swarm auth (part 3). */
@Singleton
class GroupIdentities(
    private val accountSecret: () -> ByteArray?,
    private val groupsToPoll: () -> Set<AccountId>,
    private val derive: (ByteArray, AccountId) -> KeyPair,
    private val idOf: (KeyPair) -> AccountId,
) {
    @Inject constructor(storage: StorageProtocol, inbox: GroupIdentityInbox) : this(
        accountSecret = { storage.getUserED25519KeyPair()?.secretKey?.data },
        groupsToPoll = inbox::groupsToPoll,
        derive = GroupIdentity::derive,
        idOf = GroupIdentity::accountId,
    )

    fun active(): Map<AccountId, AccountId> {
        val secret = accountSecret() ?: return emptyMap()
        return groupsToPoll().associateBy { g -> idOf(derive(secret, g)) }
    }

    fun groupOf(identity: AccountId): AccountId? = active()[identity]

    fun authFor(identity: AccountId): OwnedSwarmAuth? {
        val secret = accountSecret() ?: return null
        val group = groupOf(identity) ?: return null
        val kp = derive(secret, group)
        return OwnedSwarmAuth(accountId = identity, ed25519PublicKeyHex = Hex.toStringCondensed(kp.pubKey.data),
            ed25519PrivateKey = kp.secretKey.data)
    }
}
