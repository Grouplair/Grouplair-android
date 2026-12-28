package org.thoughtcrime.securesms.media.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeepMediaPeriodTest {

    private val now = 1_800_000_000_000L

    @Test
    fun threeDaysCutoff() {
        assertEquals(now - 259_200_000L, KeepMediaPeriod.DAYS_3.cutoffFor(now))
    }

    @Test
    fun oneWeekCutoff() {
        assertEquals(now - 604_800_000L, KeepMediaPeriod.WEEK_1.cutoffFor(now))
    }

    @Test
    fun oneMonthCutoff() {
        assertEquals(now - 2_592_000_000L, KeepMediaPeriod.MONTH_1.cutoffFor(now))
    }

    @Test
    fun foreverHasNoCutoff() {
        assertNull(KeepMediaPeriod.FOREVER.cutoffFor(now))
    }

    @Test
    fun defaultIsForever() {
        assertEquals(KeepMediaPeriod.FOREVER, KeepMediaPeriod.fromKey(null))
        assertEquals(KeepMediaPeriod.FOREVER, KeepMediaPeriod.fromKey("garbage"))
        assertEquals(KeepMediaPeriod.WEEK_1, KeepMediaPeriod.fromKey("WEEK_1"))
    }
}
