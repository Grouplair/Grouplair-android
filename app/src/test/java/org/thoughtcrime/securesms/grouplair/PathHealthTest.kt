package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PathHealthTest {
    private var time = 100_000L
    private val health = PathHealth { time }

    @Test fun aPathThatNeverAnswersIsBlamed() {
        val sent = health.now(); time += 12_000
        assertTrue(health.hangs("a", sent))
    }

    @Test fun givingUpQuicklySaysNothingAboutThePath() {
        val sent = health.now(); time += 2_000
        assertFalse(health.hangs("a", sent))
    }

    @Test fun whenOtherAnswersCameBackTheOtherEndHangs() {
        val sent = health.now(); time += 6_000
        health.answered("a"); time += 6_000
        assertFalse(health.hangs("a", sent))
        assertTrue(health.hangs("b", sent))
    }

    @Test fun anOldAnswerDoesNotProtectAPathForever() {
        health.answered("a"); time += 60_000
        val sent = health.now(); time += 12_000
        assertTrue(health.hangs("a", sent))
    }

    @Test fun aRequestIsOnlyLostWhenOtherPathsDoAnswer() {
        val sent = health.now(); time += 14_000
        assertFalse(health.lost("a", sent)) // a very slow connection: everything is silent
        health.answered("b")
        assertTrue(health.lost("a", sent))
        health.answered("a")
        assertFalse(health.lost("a", sent))
    }
}
