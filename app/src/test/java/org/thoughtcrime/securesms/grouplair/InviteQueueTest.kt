package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InviteQueueTest {
    private val people = (1..1200).map { "p$it" }

    @Test fun neverMoreThanTheLimitAtOnceAndEverybodyOnce() = runTest {
        val queue = InviteQueue(Semaphore(20))
        var busy = 0
        var peak = 0
        val sent = mutableListOf<String>()
        val saved = mutableListOf<String>()
        var checkpoints = 0
        val send: suspend (String) -> Unit = { busy++; peak = maxOf(peak, busy); delay(1_000); busy--; sent += it }
        val jobs = listOf(people.take(600), people.drop(600)).map { part ->
            launch { queue.run(part, { true }, send) { r, _ -> checkpoints++; saved += r.keys } }
        }
        jobs.forEach { it.join() }
        assertEquals(InviteQueue.AT_ONCE, peak)
        assertEquals(people.toSet(), sent.toSet())
        assertEquals(1200, sent.size)
        assertEquals(people.toSet(), saved.toSet())
        assertEquals(12, checkpoints)
    }

    @Test fun progressEndsAtEverybodyOnce() = runTest {
        var done = 0
        InviteQueue(Semaphore(20)).run(people.take(50), { true }, send = { if (it == "p2") error("offline") }, progress = { done += it }) { _, _ -> }
        assertEquals(50, done)
    }

    @Test fun oneSlowPersonDoesNotHoldUpTheOthers() = runTest {
        var done = 0
        val job = launch {
            InviteQueue(Semaphore(20)).run(people.take(200), { true }, send = { delay(if (it == "p1") 50_000 else 1_000) },
                progress = { done += it }) { _, _ -> }
        }
        delay(15_000)
        assertEquals(199, done)
        job.join()
    }

    @Test fun failuresAreTriedAgainAndOnlyReportedAtTheEnd() = runTest {
        val tries = HashMap<String, Int>()
        val results = HashMap<String, Boolean>()
        InviteQueue(Semaphore(20)).run(people.take(50), { true }, send = {
            val n = tries.merge(it, 1, Int::plus)!!
            if (it == "p1" && n < 3 || it == "p2") error("offline")
        }) { r, _ -> r.forEach { (id, x) -> assertEquals(null, results.put(id, x.isSuccess)) } }
        assertEquals(3, tries["p1"])
        assertEquals(3, tries["p2"])
        assertEquals(1, tries["p3"])
        assertEquals(true, results["p1"])
        assertEquals(setOf("p2"), results.filterValues { !it }.keys)
        assertEquals(50, results.size)
    }

    @Test fun remainingIsWhatARestartStillHasToDo() = runTest {
        val done = mutableSetOf<String>()
        InviteQueue(Semaphore(20)).run(people, { true }, send = { if (it == "p5") error("offline") }) { r, remaining ->
            done += r.keys
            assertEquals(people.toSet() - done, remaining.toSet())
        }
        assertEquals(people.toSet(), done)
    }

    @Test fun waitsForTheNetworkInsteadOfUsingUpAttempts() = runTest {
        val network = MutableStateFlow(true)
        val tries = HashMap<String, Int>()
        val ok = mutableSetOf<String>()
        val job = launch {
            InviteQueue(Semaphore(20)).run(people.take(100), { true }, online = { network.first { it } }, send = {
                tries.merge(it, 1, Int::plus)
                delay(1_000)
                if (!network.value) error("offline")
            }) { r, _ -> ok += r.filterValues { it.isSuccess }.keys }
        }
        delay(1_500)
        network.value = false
        delay(3_600_000)
        assertEquals(40, tries.size)
        network.value = true
        job.join()
        assertEquals(people.take(100).toSet(), ok)
        assertTrue(tries.values.max() <= 2)
    }

    @Test fun aHangingSendDoesNotBlockTheRest() = runTest {
        val ok = mutableSetOf<String>()
        InviteQueue(Semaphore(20)).run(people.take(60), { true }, send = { if (it == "p1") awaitCancellation() }) { r, _ ->
            ok += r.filterValues { it.isSuccess }.keys
        }
        assertEquals(people.take(60).toSet() - "p1", ok)
    }

    @Test fun stopsWhenTheGroupIsGone() = runTest {
        var sends = 0
        InviteQueue(Semaphore(20)).run(people, { sends < 40 }, send = { sends++ }) { _, _ -> }
        assertTrue(sends == 40)
    }
}
