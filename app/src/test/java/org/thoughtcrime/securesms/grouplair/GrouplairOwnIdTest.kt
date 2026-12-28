package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2026-12-15: an own ID group = not protected and the Grouplair bot is an admin member. */
class GrouplairOwnIdTest {
    @Test fun botAdminInClassicGroupIsOwnId() = assertTrue(GrouplairOwnId.isOwnId(protected = false, botAdmin = true))
    @Test fun protectedGroupIsNotOwnId() = assertFalse(GrouplairOwnId.isOwnId(protected = true, botAdmin = true))
    @Test fun botMemberButNotAdminIsNotOwnId() = assertFalse(GrouplairOwnId.isOwnId(protected = false, botAdmin = false))
    @Test fun noBotIsNotOwnId() = assertFalse(GrouplairOwnId.isOwnId(protected = false, botAdmin = null))
}
