package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupSizeTest {
    private fun people(range: IntRange) = range.map { "p$it" }

    @Test fun upTo300Fits() {
        assertTrue(GroupSize.fits(people(1..1), people(2..300)))
        assertFalse(GroupSize.fits(people(1..1), people(2..301)))
        assertTrue(GroupSize.fits(people(1..299), listOf("new")))
        assertFalse(GroupSize.fits(people(1..300), listOf("new")))
    }

    @Test fun peopleAlreadyInTheGroupDoNotCountTwice() {
        assertTrue(GroupSize.fits(people(1..300), people(1..50)))
        assertTrue(GroupSize.fits(people(1..1000), people(1..5)))
    }

    @Test fun theBotAlwaysFits() {
        assertTrue(GroupSize.fits(people(1..300), listOf(GrouplairProtocol.BOT_ID)))
    }
}
