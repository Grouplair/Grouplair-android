package org.thoughtcrime.securesms.accounts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountSlotsTest {

    @Test
    fun `job id ranges do not overlap`() {
        val ranges = (listOf<String?>(null) + AccountSlots.SLOTS).map { AccountSlots.jobIdRange(it) }
        for (i in ranges.indices) for (j in ranges.indices) if (i != j) {
            assertTrue("$i/$j overlap", ranges[i].last < ranges[j].first || ranges[j].last < ranges[i].first)
        }
        assertEquals(0, ranges[0].first)
    }

    @Test
    fun `serviceClass maps slots`() {
        assertEquals(SlotService1::class.java, SlotService.serviceClass("s1"))
        assertEquals(SlotService4::class.java, SlotService.serviceClass("s4"))
    }

    @Test
    fun `movable folders`() {
        assertTrue(AccountSlots.isMovable("databases"))
        assertTrue(AccountSlots.isMovable("app_parts"))
        assertTrue(!AccountSlots.isMovable("code_cache"))
        assertTrue(!AccountSlots.isMovable("accounts"))
        assertTrue(!AccountSlots.isMovable("lib"))
    }
}
