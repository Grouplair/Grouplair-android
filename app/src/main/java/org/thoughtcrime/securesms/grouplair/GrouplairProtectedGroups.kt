package org.thoughtcrime.securesms.grouplair

import android.content.Context
import org.session.libsignal.utilities.AccountId

/**
 * Which groups are protected Grouplair groups (local, per account slot). Must be set BEFORE the group's configs are
 * created, otherwise the account key would be used. Part 2 replaces this with an encrypted list in the own swarm.
 */
class GrouplairProtectedGroups(private val load: () -> Set<String>, private val save: (Set<String>) -> Unit) {
    @Volatile private var cache: Set<String>? = null

    fun isProtected(groupId: AccountId): Boolean = groupId.hexString in all()

    @Synchronized fun add(groupId: AccountId) {
        val next = all() + groupId.hexString
        save(next)
        cache = next
    }

    private fun all(): Set<String> = cache ?: load().also { cache = it }

    companion object {
        private const val PREFS = "grouplair_protected_groups"
        @Volatile private var instance: GrouplairProtectedGroups? = null

        /** Called from ApplicationContext.onCreate (per process = per account slot). */
        fun init(context: Context) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            instance = GrouplairProtectedGroups(
                load = { prefs.getStringSet("ids", emptySet())!!.toSet() },
                save = { prefs.edit().putStringSet("ids", it).commit() },
            )
        }

        fun get(): GrouplairProtectedGroups = checkNotNull(instance) { "GrouplairProtectedGroups.init not called" }
    }
}
