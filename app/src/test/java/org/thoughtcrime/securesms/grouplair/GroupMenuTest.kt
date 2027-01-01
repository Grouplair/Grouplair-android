package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.thoughtcrime.securesms.grouplair.GroupMenu.Item.*
import org.thoughtcrime.securesms.grouplair.GroupMenu.Section

class GroupMenuTest {
    private fun menu(isAdmin: Boolean, canAdd: Boolean = isAdmin, bot: Boolean = isAdmin, dms: Boolean = true, joinCode: Boolean = isAdmin) =
        GroupMenu.sections(isAdmin, canAdd, bot, dms, joinCode)

    @Test fun adminSeesEverythingOnceInFourBlocks() {
        val m = menu(isAdmin = true)
        assertEquals(listOf(
            Section.GROUP to listOf(ADD_PEOPLE, MEMBERS, SEARCH, ATTACHMENTS),
            Section.ME to listOf(NOTIFICATIONS, PIN, DOWNLOAD, DMS_PROFILE),
            Section.ADMIN to listOf(BOT, MANAGE_MEMBERS, MANAGE_ADMINS, JOIN_CODE, PUBLISH, DISAPPEARING),
            Section.DANGER to listOf(CLEAR, LEAVE, DELETE),
        ), m)
        assertEquals(GroupMenu.Item.entries.toSet(), m.flatMap { it.second }.toSet())
        assertEquals(GroupMenu.Item.entries.size, m.flatMap { it.second }.size)
    }

    @Test fun memberHasNoAdminItems() {
        val m = menu(isAdmin = false)
        assertFalse(m.any { it.first == Section.ADMIN })
        assertEquals(listOf(MEMBERS, SEARCH, ATTACHMENTS, DISAPPEARING), m.first().second)
        assertEquals(listOf(CLEAR, LEAVE), m.last().second)
    }

    @Test fun moderatorWithoutAdminKeepsTheBot() {
        assertTrue(BOT in menu(isAdmin = false, bot = true).first { it.first == Section.GROUP }.second)
    }

    @Test fun plainGroupHasNoGrouplairItems() {
        val all = menu(isAdmin = true, bot = false, dms = false, joinCode = false).flatMap { it.second }
        assertTrue(all.none { it in listOf(BOT, DMS_PROFILE, JOIN_CODE) })
        assertTrue(PUBLISH in all)
    }
}
