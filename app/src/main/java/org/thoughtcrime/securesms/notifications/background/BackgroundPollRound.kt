package org.thoughtcrime.securesms.notifications.background

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration

/**
 * One background fetch round: runs every task in parallel, isolates failures (one failing
 * poller must not stop the others) and gives up on anything still running after [timeout].
 *
 * @return the names of the tasks that failed or timed out.
 */
suspend fun runPollRound(
    tasks: Map<String, suspend () -> Unit>,
    timeout: Duration,
    onError: (String, Throwable) -> Unit = { _, _ -> },
): Set<String> = supervisorScope {
    val finished = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    val failed = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    withTimeoutOrNull(timeout) {
        tasks.map { (name, task) ->
            async {
                try {
                    task()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    failed += name
                    onError(name, e)
                }
                finished += name
            }
        }.awaitAll()
    }

    tasks.keys.filterTo(mutableSetOf()) { it in failed || it !in finished }
}
