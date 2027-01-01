package org.thoughtcrime.securesms.grouplair

import java.util.concurrent.ConcurrentHashMap

/**
 * How far we have read the swarm of each group identity, so a poll only fetches what is new. A node gives about 1.5 MB at a
 * time, oldest first: always starting at the beginning, a full inbox would never show its newest messages.
 *
 * In memory only: after a restart everything is fetched once more (known hashes are skipped), so messages that wait here for
 * the DM policy can't get lost. Positions are per node, because nodes don't keep messages in the same order.
 */
class IdentityMailbox<M>(private val hashOf: (M) -> String?) {
    private val positions = ConcurrentHashMap<Pair<String, Any>, String>()
    private val waiting = ConcurrentHashMap<String, List<M>>()

    fun lastHash(identity: String, node: Any): String? = positions[identity to node]

    /** [process] gets what waited plus what is [fresh], and returns what has to wait (again). */
    fun handle(identity: String, node: Any, fresh: List<M>, process: (List<M>) -> List<M>) {
        waiting[identity] = process((waiting[identity].orEmpty() + fresh).distinctBy(hashOf))
        fresh.lastOrNull()?.let(hashOf)?.let { positions[identity to node] = it }
    }
}
