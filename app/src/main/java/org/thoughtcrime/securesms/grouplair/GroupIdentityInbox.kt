package org.thoughtcrime.securesms.grouplair

import org.session.libsession.utilities.ConfigFactoryProtocol
import org.session.libsession.utilities.withUserConfigs
import org.session.libsignal.utilities.AccountId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gatekeeper for messages that arrive in our group identities' swarms (part 3): known peers of that group, new peers the
 * DM policy allows (remembered in [GroupDms]), and machine replies from the bot. Everything else is dropped unseen.
 */
@Singleton
class GroupIdentityInbox(
    private val groupDms: GroupDms,
    /** null = policy not known right now. */
    private val accept: (AccountId, String) -> Boolean?,
    private val activeProtectedGroups: () -> Set<AccountId>,
    private val refreshLater: (AccountId) -> Unit = {},
) {
    enum class Decision { ACCEPT, REJECT, LATER }

    @Inject constructor(groupDms: GroupDms, policy: GroupDmPolicy, configFactory: ConfigFactoryProtocol) : this(
        groupDms = groupDms,
        accept = policy::accept,
        refreshLater = policy::refreshLater,
        activeProtectedGroups = {
            configFactory.withUserConfigs { c -> c.userGroups.allClosedGroupInfo() }
                .filter { it.shouldPoll }
                .map { AccountId(it.groupAccountId) }
                .filter { configFactory.isGrouplairProtected(it) }
                .toSet()
        },
    )

    /** LATER: leave the message unseen in the swarm and look again once the policy is known. */
    fun admit(groupId: AccountId, senderHex: String, text: String?): Decision {
        if (senderHex.equals(GrouplairProtocol.BOT_ID, ignoreCase = true))
            return if (GrouplairProtocol.isMachine(text)) Decision.ACCEPT else Decision.REJECT
        val known = groupDms.groupFor(senderHex)
        if (known != null) return if (known == groupId) Decision.ACCEPT else Decision.REJECT
        return when (accept(groupId, senderHex)) {
            null -> { refreshLater(groupId); Decision.LATER }
            false -> Decision.REJECT
            true -> { groupDms.add(senderHex, groupId); Decision.ACCEPT }
        }
    }

    /** Protected groups we are still in; chats of groups we left are marked left (readable, no sending). */
    fun groupsToPoll(): Set<AccountId> {
        val active = activeProtectedGroups()
        groupDms.groups().filterNot { it in active }.forEach { if (!groupDms.isLeft(it)) groupDms.removeGroup(it) }
        return active
    }
}
