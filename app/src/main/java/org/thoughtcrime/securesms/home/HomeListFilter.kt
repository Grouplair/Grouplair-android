package org.thoughtcrime.securesms.home

/** Grouplair: which chats stay visible with the unread-only and favourites-only filters. */
object HomeListFilter {
    const val PREF_FAVOURITES_ONLY = "grouplair.home_favourites_only"

    fun keep(isUnread: Boolean, isFavourite: Boolean, unreadOnly: Boolean, favouritesOnly: Boolean): Boolean =
        (!unreadOnly || isUnread) && (!favouritesOnly || isFavourite)
}
