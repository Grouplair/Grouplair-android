package org.thoughtcrime.securesms.groups

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.thoughtcrime.securesms.util.MockLoggingRule

@OptIn(ExperimentalCoroutinesApi::class)
class GroupKeyRepairTest {
    @get:Rule val logging = MockLoggingRule()

    private var conflict = true
    private var rekeys = 0

    private fun repair() = GroupKeyRepair.Repairer(
        needsRekey = { conflict }, rekey = { rekeys++; conflict = false }, waitMs = { 60_000 })

    @Test fun makesANewKeyWhenNobodyElseDid() = runTest {
        val r = repair()
        r.check(this, "g"); r.check(this, "g")
        advanceTimeBy(59_000); runCurrent()
        assertEquals("the bot or another admin gets the chance first", 0, rekeys)
        advanceTimeBy(2_000); runCurrent()
        assertEquals("once, however many updates came in", 1, rekeys)
    }

    @Test fun nothingToDoWhenAnotherAdminSettledIt() = runTest {
        repair().check(this, "g")
        advanceTimeBy(30_000)
        conflict = false
        advanceTimeBy(60_000); runCurrent()
        assertEquals(0, rekeys)
    }

    @Test fun quietGroupsAreLeftAlone() = runTest {
        conflict = false
        repair().check(this, "g")
        advanceTimeBy(120_000); runCurrent()
        assertEquals(0, rekeys)
    }
}
