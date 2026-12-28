package org.thoughtcrime.securesms.repository

/**
 * Keeps the rows of the chat list, so a change only costs the chats it is about (2026-12-25). Every new message used to
 * rebuild all rows, about ten lookups each: with a thousand chats the phone was busy all the time.
 *
 * [A] = address, [R] = row. Changes may come in on any thread, also while [rows] is working: those count for the next time.
 */
class ChangedThreads<A : Any, R : Any>(
    private val addressOf: (R) -> A,
    private val threadIdOf: (R) -> Long,
    private val isGroup: (A) -> Boolean,
    private val load: (Collection<A>) -> List<R>,
) {
    private val rows = HashMap<A, R>()
    private val addresses = HashSet<A>()
    private val threads = HashSet<Long>()
    private var groups = false
    private var everything = true

    @Synchronized fun all() { everything = true }
    @Synchronized fun address(a: A) { addresses += a }
    @Synchronized fun thread(id: Long) { threads += id }

    /** Somebody's name or picture: their own chat, and the groups that may show them. */
    @Synchronized fun person(a: A) { addresses += a; groups = true }

    /** One caller at a time (a flow's map). */
    fun rows(wanted: Collection<A>): List<R> {
        val reload: Collection<A> = synchronized(this) {
            val byThread = if (threads.isEmpty()) emptyList() else rows.entries.filter { threadIdOf(it.value) in threads }.map { it.key }
            // A message in a chat we have no row for: only a full reload tells which one that is
            val all = everything || byThread.size < threads.size
            val changed = if (all) wanted else wanted.filter { it in addresses || it !in rows || (groups && isGroup(it)) } union byThread
            addresses.clear(); threads.clear(); groups = false; everything = false
            changed
        }
        try {
            if (reload.isNotEmpty()) {
                val loaded = load(reload).associateBy(addressOf)
                synchronized(this) {
                    reload.forEach { a -> loaded[a]?.let { rows[a] = it } ?: rows.remove(a) }
                }
            }
        } catch (e: Throwable) {
            all() // half done or cancelled: start clean next time
            throw e
        }
        return synchronized(this) {
            rows.keys.retainAll(if (wanted is Set) wanted else wanted.toSet())
            wanted.mapNotNull { rows[it] }
        }
    }
}
