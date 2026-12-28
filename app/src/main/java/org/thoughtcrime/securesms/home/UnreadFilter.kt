package org.thoughtcrime.securesms.home

/** Sucsession: which chats stay visible when the home list shows "unread only". */
object UnreadFilter {
    const val PREF_KEY = "sucsession.home_unread_only"

    fun isUnread(unreadCount: Int, unreadMentions: Int, markedUnread: Boolean): Boolean =
        unreadCount > 0 || unreadMentions > 0 || markedUnread
}
