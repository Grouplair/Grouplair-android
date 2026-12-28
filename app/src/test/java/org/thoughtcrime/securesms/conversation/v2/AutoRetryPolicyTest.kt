package org.thoughtcrime.securesms.conversation.v2

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoRetryPolicyTest {

    private var now = 0L
    private val policy = AutoRetryPolicy(clock = { now })

    @Test
    fun firstRetryAllowed() {
        assertTrue(policy.shouldAutoRetry(1L))
    }

    @Test
    fun secondWithin30sDenied() {
        now = 0L
        assertTrue(policy.shouldAutoRetry(1L))
        now = 29_999L
        assertFalse(policy.shouldAutoRetry(1L))
    }

    @Test
    fun allowedAfter30s() {
        now = 0L
        assertTrue(policy.shouldAutoRetry(1L))
        now = 30_000L
        assertTrue(policy.shouldAutoRetry(1L))
    }

    @Test
    fun maxFiveAutoRetries() {
        repeat(5) { i ->
            now = i * 30_000L
            assertTrue("retry ${i + 1} should be allowed", policy.shouldAutoRetry(1L))
        }
        now = 5 * 30_000L
        assertFalse(policy.shouldAutoRetry(1L))
    }

    @Test
    fun resetClearsHistory() {
        repeat(5) { i ->
            now = i * 30_000L
            policy.shouldAutoRetry(1L)
        }
        policy.reset(1L)
        now += 1
        assertTrue(policy.shouldAutoRetry(1L))
    }

    @Test
    fun independentPerAttachment() {
        assertTrue(policy.shouldAutoRetry(1L))
        assertTrue(policy.shouldAutoRetry(2L))
        assertFalse(policy.shouldAutoRetry(1L))
    }
}
