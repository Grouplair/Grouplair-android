package org.thoughtcrime.securesms.media

import java.util.IdentityHashMap

/**
 * Keeps track of which view currently shows which pager position (strong references, unlike the old
 * WeakHashMap<Int, …> whose boxed keys got garbage-collected). A view rebound to a new position loses
 * its old mapping, so recycled pages are never paused/played under a stale position.
 */
class ActivePageTracker<V : Any> {
    private val byPosition = HashMap<Int, V>()
    private val byView = IdentityHashMap<V, Int>()

    fun bind(position: Int, view: V) {
        byView.remove(view)?.let { old -> if (byPosition[old] === view) byPosition.remove(old) }
        byPosition.put(position, view)?.let { previous -> if (previous !== view) byView.remove(previous) }
        byView[view] = position
    }

    fun unbind(view: V) {
        byView.remove(view)?.let { pos -> if (byPosition[pos] === view) byPosition.remove(pos) }
    }

    fun viewAt(position: Int): V? = byPosition[position]

    fun othersThan(position: Int): List<V> = byPosition.filterKeys { it != position }.values.toList()

    fun all(): List<V> = byPosition.values.toList()
}
