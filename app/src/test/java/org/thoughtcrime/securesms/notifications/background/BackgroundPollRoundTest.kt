package org.thoughtcrime.securesms.notifications.background

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

class BackgroundPollRoundTest {

    @Test
    fun `all tasks run and none fail`() = runTest {
        val ran = mutableListOf<String>()
        val failed = runPollRound(
            mapOf("dm" to { ran += "dm" }, "groups" to { ran += "groups" }),
            timeout = 10.seconds,
        )
        assertEquals(emptySet<String>(), failed)
        assertEquals(setOf("dm", "groups"), ran.toSet())
    }

    @Test
    fun `one failing task does not stop the others`() = runTest {
        val ran = mutableListOf<String>()
        val errors = mutableListOf<String>()
        val failed = runPollRound(
            mapOf(
                "dm" to { error("boom") },
                "groups" to { ran += "groups" },
            ),
            timeout = 10.seconds,
            onError = { name, _ -> errors += name },
        )
        assertEquals(setOf("dm"), failed)
        assertEquals(listOf("groups"), ran)
        assertEquals(listOf("dm"), errors)
    }

    @Test
    fun `a hanging task is reported after the timeout`() = runTest {
        val failed = runPollRound(
            mapOf(
                "communities" to { awaitCancellation() },
                "dm" to { },
            ),
            timeout = 5.seconds,
        )
        assertEquals(setOf("communities"), failed)
    }
}
