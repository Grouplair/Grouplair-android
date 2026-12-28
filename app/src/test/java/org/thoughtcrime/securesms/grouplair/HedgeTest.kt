package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class HedgeTest {
    @Test fun aHangingAttemptIsOvertakenByTheNext() = runTest {
        assertEquals(1, firstToFinish { n -> if (n == 0) awaitCancellation() else n })
        assertEquals(5_000L, currentTime)
    }

    @Test fun aFastAnswerIsAskedOnce() = runTest {
        var calls = 0
        assertEquals("ok", firstToFinish { calls++; "ok" })
        assertEquals(1, calls); assertEquals(0L, currentTime)
    }

    @Test fun aFailureIsTriedAgainAtOnce() = runTest {
        assertEquals(2, firstToFinish { n -> if (n < 2) throw IOException("no") else n })
        assertEquals(0L, currentTime)
    }

    @Test fun whenEverythingFailsTheErrorComesOut() = runTest {
        val r = runCatching { firstToFinish<Int>(attempts = 3) { throw IOException("no $it") } }
        assertTrue(r.exceptionOrNull() is IOException)
    }

    @Test fun withoutRetryTheFirstFailureCounts() = runTest {
        var calls = 0
        assertTrue(runCatching { firstToFinish<Int>(retryFailures = false) { calls++; throw IOException("no") } }.isFailure)
        assertEquals(1, calls)
    }

    @Test fun aPollWaitsLongerAfterEveryTimeOutAndStartsOverAfterAnAnswer() = runTest {
        val p = PollPatience(startMs = 10, maxMs = 30)
        suspend fun hang(): Long { val t = currentTime; runCatching { p.orGiveUp<Int> { awaitCancellation() } }; return currentTime - t }
        assertEquals(listOf(10L, 20L, 30L, 30L), List(4) { hang() })
        p.answered()
        assertEquals(10L, hang())
        assertEquals(7, p.orGiveUp { 7 })
    }
}
