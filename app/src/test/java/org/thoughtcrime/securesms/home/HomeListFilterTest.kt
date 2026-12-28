package org.thoughtcrime.securesms.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeListFilterTest {
    @Test
    fun `no filter keeps everything`() {
        assertTrue(HomeListFilter.keep(isUnread = false, isFavourite = false, unreadOnly = false, favouritesOnly = false))
    }

    @Test
    fun `unread only keeps unread chats`() {
        assertTrue(HomeListFilter.keep(isUnread = true, isFavourite = false, unreadOnly = true, favouritesOnly = false))
        assertFalse(HomeListFilter.keep(isUnread = false, isFavourite = true, unreadOnly = true, favouritesOnly = false))
    }

    @Test
    fun `favourites only keeps favourites`() {
        assertTrue(HomeListFilter.keep(isUnread = false, isFavourite = true, unreadOnly = false, favouritesOnly = true))
        assertFalse(HomeListFilter.keep(isUnread = true, isFavourite = false, unreadOnly = false, favouritesOnly = true))
    }

    @Test
    fun `both filters keep only unread favourites`() {
        assertTrue(HomeListFilter.keep(isUnread = true, isFavourite = true, unreadOnly = true, favouritesOnly = true))
        assertFalse(HomeListFilter.keep(isUnread = false, isFavourite = true, unreadOnly = true, favouritesOnly = true))
        assertFalse(HomeListFilter.keep(isUnread = true, isFavourite = false, unreadOnly = true, favouritesOnly = true))
    }
}
