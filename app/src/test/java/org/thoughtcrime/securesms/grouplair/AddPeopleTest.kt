package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.thoughtcrime.securesms.groups.toggleAll

class AddPeopleTest {
    @Test fun `only admins of a live group can add people`() {
        assertTrue(AddPeople.canAdd(isAdmin = true, approved = true, gone = false))
        assertFalse(AddPeople.canAdd(isAdmin = false, approved = true, gone = false))
        assertFalse(AddPeople.canAdd(isAdmin = true, approved = true, gone = true))
    }

    @Test fun `bot does not count as a person`() {
        assertTrue(AddPeople.isEmpty(listOf("me", GrouplairProtocol.BOT_ID)))
        assertFalse(AddPeople.isEmpty(listOf("me", "alice", GrouplairProtocol.BOT_ID)))
    }

    @Test fun `select all adds the shown people and keeps earlier picks`() {
        assertEquals(setOf("a", "b", "z"), toggleAll(setOf("z"), listOf("a", "b")))
        assertEquals(setOf("a", "b"), toggleAll(setOf("a"), listOf("a", "b")))
    }

    @Test fun `second tap clears only the shown people`() {
        assertEquals(setOf("z"), toggleAll(setOf("a", "b", "z"), listOf("a", "b")))
        assertEquals(setOf("z"), toggleAll(setOf("z"), emptyList()))
    }

    @Test fun `description counter`() {
        assertEquals(7, CreateGroupForm.descriptionMissing(" xxx ", publish = true))
        assertEquals(0, CreateGroupForm.descriptionMissing("x".repeat(10), publish = true))
        assertEquals(0, CreateGroupForm.descriptionMissing("", publish = false))
    }

    @Test fun selectAllStopsWhenTheGroupIsFull() {
        val people = (1..400).toList()
        val first = toggleAll(emptySet(), people, room = 298)
        assertEquals((1..298).toSet(), first)
        assertEquals(emptySet<Int>(), toggleAll(first, people, room = 298))          // tapped again: all off
        assertEquals(setOf(399, 400) + (1..296), toggleAll(setOf(399, 400), people, room = 298))   // own choice stays
        assertEquals(setOf(1, 2), toggleAll(setOf(1, 2), listOf(3, 4), room = 2))    // nothing fits
        assertEquals(emptySet<Int>(), toggleAll(emptySet(), people, room = 0))
    }
}
