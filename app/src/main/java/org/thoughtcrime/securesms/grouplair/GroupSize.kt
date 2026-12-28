package org.thoughtcrime.securesms.grouplair

import network.loki.messenger.libsession_util.allWithStatus
import org.session.libsession.utilities.ConfigFactoryProtocol
import org.session.libsession.utilities.withGroupConfigs
import org.session.libsignal.utilities.AccountId

/** The most people a group can have. The group bot has the same limit (SESSIONBOT_MAX_MEMBERS in session-bot.service). */
object GroupSize {
    const val MAX = 300

    /**
     * Open invites are in [inGroup] too: they can all still be accepted, and nothing stops them at that point.
     * The bot always fits, a full group must still be able to get moderation.
     */
    fun fits(inGroup: Collection<String>, added: Collection<String>): Boolean {
        val new = added.toSet() - inGroup.toSet() - GrouplairProtocol.BOT_ID
        return new.isEmpty() || inGroup.toSet().size + new.size <= MAX
    }

    /** Everybody in the member list who is not being removed. */
    fun membersOf(configFactory: ConfigFactoryProtocol, group: AccountId): List<String> =
        configFactory.withGroupConfigs(group) { c ->
            c.groupMembers.allWithStatus().filter { (m, status) -> !m.isRemoved(status) }.map { it.first.accountId() }.toList()
        }
}
