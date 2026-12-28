package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.thoughtcrime.securesms.grouplair.InviteProgress.Finished
import org.thoughtcrime.securesms.grouplair.InviteProgress.Sending

class InviteProgressTest {
    private val p = InviteProgress()
    private val now get() = p.states.value["g"]

    @Test fun countsUpAndReportsFailures() {
        p.begin("g", 300)
        assertEquals(Sending(0, 300), now)
        p.advance("g", 20)
        assertEquals(Sending(20, 300), now)
        p.failed("g", listOf("a", "b"))
        p.advance("g", 280)
        p.end("g", true)
        assertEquals(Finished(298, listOf("a", "b")), now)
        p.dismiss("g")
        assertNull(now)
    }

    @Test fun aFewInvitesShowNothing() {
        p.begin("g", 20); assertNull(now)
        p.advance("g", 20); p.end("g", true); assertNull(now)
    }

    @Test fun twoJobsInOneGroupCountTogether() {
        p.begin("g", 100); p.begin("g", 50)
        p.advance("g", 100); p.end("g", true)
        assertEquals(Sending(100, 150), now)
        p.advance("g", 50); p.end("g", true)
        assertEquals(Finished(150, emptyList()), now)
    }

    @Test fun retryShowsAlsoForAFewPeople() {
        p.retrying("g", 2)
        assertEquals(Sending(0, 2), now)
        p.dismiss("g")
        assertEquals(Sending(0, 2), now)
        p.begin("g", 2)
        assertEquals(Sending(0, 2), now)
        p.advance("g", 2); p.end("g", true)
        assertEquals(Finished(2, emptyList()), now)
    }

    @Test fun retryThatNeverStartedKeepsTheButton() {
        p.retrying("g", 2)
        p.retryFailed("g", listOf("a", "b"))
        assertEquals(Finished(0, listOf("a", "b")), now)
    }

    @Test fun nothingLeftWhenTheGroupIsGone() {
        p.begin("g", 100); p.advance("g", 40); p.end("g", false)
        assertNull(now)
    }
}
