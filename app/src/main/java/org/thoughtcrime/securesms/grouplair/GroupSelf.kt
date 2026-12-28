package org.thoughtcrime.securesms.grouplair

import org.session.libsession.database.StorageProtocol
import org.session.libsession.utilities.ConfigFactoryProtocol
import org.session.libsignal.utilities.AccountId
import javax.inject.Inject
import javax.inject.Singleton

/** "What is my ID in this group": the derived group identity in protected Grouplair groups, the account ID elsewhere. */
@Singleton
class GroupSelf(
    private val accountId: () -> AccountId?,
    private val derivedId: (AccountId) -> AccountId?,
    private val isProtected: (AccountId) -> Boolean,
) {
    @Inject constructor(storage: StorageProtocol, configFactory: ConfigFactoryProtocol) : this(
        accountId = { storage.getUserPublicKey()?.let(::AccountId) },
        derivedId = { gid -> storage.getUserED25519KeyPair()?.let { GroupIdentity.selfId(it.secretKey.data, gid) } },
        isProtected = { configFactory.isGrouplairProtected(it) },
    )

    fun selfId(groupId: AccountId): AccountId? {
        val me = accountId() ?: return null
        return if (isProtected(groupId)) derivedId(groupId) else me
    }

    /** Our derived ID when [groupId] is protected, else null. */
    fun protectedSelfId(groupId: AccountId): AccountId? =
        if (accountId() != null && isProtected(groupId)) derivedId(groupId) else null

    fun isSelf(groupId: AccountId, sender: String): Boolean = selfId(groupId)?.hexString == sender

    /** Whether [sender] is us in [thread]: our account ID, or our derived identity inside a protected group. */
    fun isSelfSender(thread: org.session.libsession.utilities.Address, sender: String): Boolean =
        sender == accountId()?.hexString || (thread is org.session.libsession.utilities.Address.Group && isSelf(thread.accountId, sender))
}
