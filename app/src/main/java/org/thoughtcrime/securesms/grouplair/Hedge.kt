package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A request to one node can hang for two minutes without an error. So don't wait for it: start [block] again every
 * [everyMs], or at once when an attempt fails (not with [retryFailures] off: then the first failure counts), and take the
 * first success. Only for work that may safely happen twice.
 */
suspend fun <T> firstToFinish(attempts: Int = 4, everyMs: Long = 5_000, retryFailures: Boolean = true,
                              block: suspend (attempt: Int) -> T): T = coroutineScope {
    val results = Channel<Result<T>>(attempts)
    val failed = Channel<Unit>(attempts)
    val jobs = launch {
        repeat(attempts) { n ->
            if (n > 0) withTimeoutOrNull(everyMs) { failed.receive() }
            launch {
                val r = try { Result.success(block(n)) } catch (e: CancellationException) { throw e } catch (e: Throwable) { Result.failure(e) }
                if (r.isFailure && retryFailures) failed.trySend(Unit)
                results.send(r)
            }
        }
    }
    try {
        var error: Throwable? = null
        repeat(attempts) {
            val r = results.receive()
            if (r.isSuccess) return@coroutineScope r.getOrThrow()
            error = r.exceptionOrNull()
            if (!retryFailures) throw checkNotNull(error)
        }
        throw checkNotNull(error)
    } finally {
        jobs.cancel()
    }
}
