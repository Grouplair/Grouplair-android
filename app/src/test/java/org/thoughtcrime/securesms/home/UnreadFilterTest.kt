package org.thoughtcrime.securesms.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnreadFilterTest {
    @Test fun unreadMessagesShow() = assertTrue(UnreadFilter.isUnread(unreadCount = 2, unreadMentions = 0, markedUnread = false))
    @Test fun mentionsShow() = assertTrue(UnreadFilter.isUnread(unreadCount = 0, unreadMentions = 1, markedUnread = false))
    @Test fun markedUnreadShows() = assertTrue(UnreadFilter.isUnread(unreadCount = 0, unreadMentions = 0, markedUnread = true))
    @Test fun readChatHidden() = assertFalse(UnreadFilter.isUnread(unreadCount = 0, unreadMentions = 0, markedUnread = false))
}
