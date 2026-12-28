package org.thoughtcrime.securesms.grouplair

/**
 * Own ID group (2026-12-15): a classic Session group with the Grouplair bot as admin, everyone with their real ID.
 * Session users join it by sending the join code to the bot; the admin sets its DM policy like in protected groups.
 */
object GrouplairOwnId {
    /** [botAdmin]: the bot's admin flag in the group's member list, null when the bot is not a member. */
    fun isOwnId(protected: Boolean, botAdmin: Boolean?): Boolean = !protected && botAdmin == true
}
