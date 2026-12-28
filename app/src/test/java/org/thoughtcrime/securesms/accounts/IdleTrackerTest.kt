package org.thoughtcrime.securesms.accounts

import org.junit.Assert.assertEquals
import org.junit.Test

/** An inactive account's process ends as soon as it has nothing to do (it used to stay loaded for ever). */
class IdleTrackerTest {
    private var now = 0L
    private val t = IdleTracker { now }

    @Test fun waitsForRunningWork() {
        t.begin(); t.begin(); t.end(lingerMs = 1_000)
        now = 60_000
        assertEquals(IdleTracker.BUSY, t.idleInMs())
        t.end(lingerMs = 1_000)
        assertEquals(1_000L, t.idleInMs())
        now += 1_000
        assertEquals(0L, t.idleInMs())
    }

    @Test fun longestLingerWins() {
        t.begin(); t.end(lingerMs = 90_000)       // a push for this account: a call may be ringing
        now = 10_000
        t.begin(); t.end(lingerMs = 1_000)        // a push for another account does not cut that short
        assertEquals(80_000L, t.idleInMs())
    }

    @Test fun nothingAskedYetIsNotIdleForever() = assertEquals(0L, t.idleInMs())
}
