package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Test

class AdultFilterTest {
    private val safe = GrouplairGroup(id = 1, name = "Cats", joinCode = "AAAA1111", nsfw = 0)
    private val adult = GrouplairGroup(id = 2, name = "After dark", joinCode = "BBBB2222", nsfw = 1)

    @Test fun `adult groups are hidden by default`() {
        assertEquals(listOf(safe), AdultFilter.groups(listOf(safe, adult), showAdult = false))
    }

    @Test fun `adult groups show when switched on`() {
        assertEquals(listOf(safe, adult), AdultFilter.groups(listOf(safe, adult), showAdult = true))
    }

    @Test fun `adult categories are hidden by default`() {
        val cats = listOf(GrouplairCategory(1, "Pets"), GrouplairCategory(2, "Adult", nsfw = 1))
        assertEquals(listOf("Pets"), AdultFilter.categories(cats, showAdult = false).map { it.name })
        assertEquals(2, AdultFilter.categories(cats, showAdult = true).size)
    }
}
