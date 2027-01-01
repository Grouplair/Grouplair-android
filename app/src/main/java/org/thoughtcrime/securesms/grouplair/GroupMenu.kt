package org.thoughtcrime.securesms.grouplair

/** Which options the menu of a group shows, in which block and order. */
object GroupMenu {
    enum class Section { GROUP, ME, ADMIN, DANGER }

    enum class Item {
        ADD_PEOPLE, MEMBERS, SEARCH, ATTACHMENTS, DISAPPEARING, BOT,
        NOTIFICATIONS, PIN, DOWNLOAD, DMS_PROFILE,
        MANAGE_MEMBERS, MANAGE_ADMINS, JOIN_CODE, PUBLISH,
        CLEAR, LEAVE, DELETE
    }

    /** [bot]: this person may manage the moderation bot, which moderators can do without being admin. */
    fun sections(isAdmin: Boolean, canAdd: Boolean, bot: Boolean, dms: Boolean, joinCode: Boolean): List<Pair<Section, List<Item>>> =
        listOf(
            Section.GROUP to listOfNotNull(
                Item.ADD_PEOPLE.takeIf { canAdd }, Item.MEMBERS, Item.SEARCH, Item.ATTACHMENTS,
                Item.DISAPPEARING.takeIf { !isAdmin }, Item.BOT.takeIf { bot && !isAdmin },
            ),
            Section.ME to listOfNotNull(Item.NOTIFICATIONS, Item.PIN, Item.DOWNLOAD, Item.DMS_PROFILE.takeIf { dms }),
            Section.ADMIN to if (!isAdmin) emptyList() else listOfNotNull(
                Item.BOT.takeIf { bot }, Item.MANAGE_MEMBERS, Item.MANAGE_ADMINS,
                Item.JOIN_CODE.takeIf { joinCode }, Item.PUBLISH, Item.DISAPPEARING,
            ),
            Section.DANGER to listOfNotNull(Item.CLEAR, Item.LEAVE, Item.DELETE.takeIf { isAdmin }),
        ).filter { it.second.isNotEmpty() }
}
