package org.thoughtcrime.securesms.grouplair

/**
 * Leaving as the last human admin ends the group; the Grouplair bot is an admin too but does not count.
 * Someone invited as admin who has not accepted yet gets 24 hours: the bot keeps that time (bridge.py).
 */
object LastAdmin {
    enum class Outcome { OTHERS_REMAIN, PENDING_ONLY, LAST }

    fun outcome(selfId: String?, accepted: Collection<String>, pending: Collection<String>): Outcome {
        fun others(ids: Collection<String>) = ids.any { it != selfId && !isBot(it) }
        return when {
            others(accepted) -> Outcome.OTHERS_REMAIN
            others(pending) -> Outcome.PENDING_ONLY
            else -> Outcome.LAST
        }
    }

    fun isBot(id: String?): Boolean = id.equals(GrouplairProtocol.BOT_ID, ignoreCase = true)
}
