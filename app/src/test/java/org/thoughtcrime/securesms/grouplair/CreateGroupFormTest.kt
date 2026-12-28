package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CreateGroupFormTest {
    @Test fun nameNeedsThreeChars() {
        assertFalse(CreateGroupForm.canCreate("ab", "", publish = false))
        assertTrue(CreateGroupForm.canCreate("abc", "", publish = false))
    }

    @Test fun publishingNeedsADescription() {
        assertFalse(CreateGroupForm.canCreate("Cats", "short", publish = true))
        assertTrue(CreateGroupForm.canCreate("Cats", "About cats here", publish = true))
    }

    @Test fun publishRetriesOnlyWhileBotIsNotAdminYet() {
        assertTrue(CreateGroupForm.shouldRetryPublish("not_admin", attempt = 0))
        assertTrue(CreateGroupForm.shouldRetryPublish(null, attempt = 3))
        assertFalse(CreateGroupForm.shouldRetryPublish("not_admin", attempt = CreateGroupForm.MAX_PUBLISH_ATTEMPTS))
        assertFalse(CreateGroupForm.shouldRetryPublish("published", attempt = 0))
        assertFalse(CreateGroupForm.shouldRetryPublish("denied", attempt = 0))
    }

    @Test fun nameStepRefusesShortAndForbiddenNames() {
        assertFalse(CreateGroupForm.nameOk("  ab "))
        assertTrue(CreateGroupForm.nameOk("Weekend Hikers"))
    }

    @Test fun textIsCutOnBytesWithoutBreakingACharacter() {
        assertEquals("abc", CreateGroupForm.fit("abc", 3))
        assertEquals("ab", CreateGroupForm.fit("abc", 2))
        assertEquals("a", CreateGroupForm.fit("a\u00e9", 2))
        assertEquals("\uD83D\uDE00", CreateGroupForm.fit("\uD83D\uDE00\uD83D\uDE00", 7))
        assertEquals("", CreateGroupForm.fit("\uD83D\uDE00", 3))
    }

    @Test fun progressShowsOnlyTheStepsThatHappen() {
        val s = CreateGrouplairGroupViewModel.Step.entries.associateBy { it.name }
        assertEquals(listOf(s["CREATING"], s["ADDING_BOT"], s["PUBLISHING"]), createSteps(existing = false, publish = true))
        assertEquals(listOf(s["CREATING"], s["ADDING_BOT"]), createSteps(existing = false, publish = false))
        assertEquals(listOf(s["ADDING_BOT"], s["PUBLISHING"]), createSteps(existing = true, publish = false))
    }

    @Test fun limits() = assertEquals(120, CreateGroupForm.MAX_NAME)
}
