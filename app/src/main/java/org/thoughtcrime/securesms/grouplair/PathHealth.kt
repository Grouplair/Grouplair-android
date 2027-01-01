package org.thoughtcrime.securesms.grouplair

import java.util.concurrent.ConcurrentHashMap

/**
 * A path through the network that hangs gives no error. Whoever gave up waiting only cancelled the request, so the path was not
 * blamed and got used again and again (2026-12-28: eight times "Try again"). Here we remember when a path last answered.
 */
class PathHealth(private val clock: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private val answered = ConcurrentHashMap<Any, Long>()

    fun now(): Long = clock()

    fun answered(path: Any) {
        if (answered.size > 50) answered.clear() // paths are replaced every ten minutes
        answered[path] = clock()
    }

    /**
     * A request over [path], sent at [startedAt], still has no answer. True when the path is to blame: it was given enough time, and
     * nothing else came back over it since then either (otherwise it is the other end that hangs).
     */
    fun hangs(path: Any, startedAt: Long): Boolean =
        clock() - startedAt >= PATIENCE_MS && (answered[path] ?: Long.MIN_VALUE) < startedAt

    /**
     * Still nothing after [ABORT_MS] more, while other paths do answer: the request is lost. Stopping it makes room for others. Not
     * when everything is silent: on a very slow connection the answer may still be coming in.
     */
    fun lost(path: Any, startedAt: Long): Boolean = hangs(path, startedAt) && answered.any { (p, at) -> p != path && at >= startedAt }

    companion object {
        const val ABORT_MS = 8_000L
        const val PATIENCE_MS = 6_000L
        /** Bytes. Sending a photo takes a while on a slow connection, that says nothing about the path. */
        const val BIG_REQUEST = 50_000
        val shared = PathHealth()
    }
}
