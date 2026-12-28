package org.thoughtcrime.securesms.grouplair

import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Caches, per group, which moderation actions the grouplair bot allows the current user. */
@Singleton
class GrouplairModeration @Inject constructor(private val channel: GrouplairBotChannel) {
    private data class Entry(val at: Long, val actions: List<String>)
    private val cache = ConcurrentHashMap<String, Entry>()

    fun cached(groupId: String): List<String> = cache[groupId]?.actions.orEmpty()

    /** Asks the bot again when the cached answer is older than 10 minutes (or [force]). */
    suspend fun refresh(groupId: String, force: Boolean = false): List<String> {
        val now = System.currentTimeMillis()
        cache[groupId]?.let { if (!force && now - it.at < 10 * 60_000) return it.actions }
        val reply = channel.capabilities(groupId) ?: return cached(groupId)
        val actions = if (reply.status == "ok") reply.actions else emptyList()
        cache[groupId] = Entry(now, actions)
        return actions
    }
}
