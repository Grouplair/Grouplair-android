package org.thoughtcrime.securesms.media.download

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AutoDownloadGateTest {
    private fun open(mode: NetworkMode, group: Boolean, metered: Boolean, low: Boolean = false) =
        AutoDownloadGate.isOpen(mode, group, metered, low)

    @Test fun `wifi always allows`() = NetworkMode.entries.forEach { assertTrue(open(it, group = true, metered = false)) }

    @Test fun `mobile data follows the choice`() {
        assertTrue(open(NetworkMode.ALWAYS, group = true, metered = true))
        assertFalse(open(NetworkMode.GROUPS_ON_WIFI, group = true, metered = true))
        assertTrue(open(NetworkMode.GROUPS_ON_WIFI, group = false, metered = true))
        assertFalse(open(NetworkMode.WIFI_ONLY, group = false, metered = true))
    }

    @Test fun `low space stops everything`() =
        NetworkMode.entries.forEach { assertFalse(open(it, group = false, metered = false, low = true)) }

    @Test fun `at most ten at a time, newest first`() = runTest {
        val started = mutableListOf<Int>()
        val gates = List(500) { CompletableDeferred<Unit>() }
        var running = 0
        var peak = 0
        val pool = NewestFirstPool<Int>(backgroundScope, 10) { n ->
            started += n; running++; peak = maxOf(peak, running)
            gates[n].await()
            running--
        }
        repeat(500) { pool.submit(it) }
        runCurrent()
        assertEquals(10, started.size)
        assertEquals((490..499).toSet(), started.toSet())
        gates.forEach { it.complete(Unit) }
        runCurrent()
        assertEquals(500, started.toSet().size)
        assertEquals(10, peak)
        pool.submit(3); runCurrent()
        assertEquals("works again after it ran empty", 501, started.size)
    }
}
