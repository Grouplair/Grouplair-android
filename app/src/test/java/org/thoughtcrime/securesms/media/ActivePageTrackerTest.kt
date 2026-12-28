package org.thoughtcrime.securesms.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ActivePageTrackerTest {

    private class V(val name: String)

    @Test
    fun rebindMovesView() {
        val t = ActivePageTracker<V>()
        val a = V("a")
        t.bind(1, a)
        t.bind(200, a)
        assertNull(t.viewAt(1))
        assertSame(a, t.viewAt(200))
    }

    @Test
    fun othersThanExcludesCurrent() {
        val t = ActivePageTracker<V>()
        val a = V("a"); val b = V("b"); val c = V("c")
        t.bind(0, a); t.bind(1, b); t.bind(2, c)
        assertEquals(setOf(a, c), t.othersThan(1).toSet())
    }

    @Test
    fun unbindRemoves() {
        val t = ActivePageTracker<V>()
        val a = V("a")
        t.bind(5, a)
        t.unbind(a)
        assertNull(t.viewAt(5))
        assertEquals(emptyList<V>(), t.othersThan(0))
    }

    @Test
    fun largePositionsKept() {
        val t = ActivePageTracker<V>()
        val views = (0 until 500).map { V("v$it") }
        views.forEachIndexed { i, v -> t.bind(i, v) }
        System.gc()
        views.forEachIndexed { i, v -> assertSame(v, t.viewAt(i)) }
    }

    @Test
    fun newViewAtSamePositionReplacesOld() {
        val t = ActivePageTracker<V>()
        val a = V("a"); val b = V("b")
        t.bind(3, a)
        t.bind(3, b)
        assertSame(b, t.viewAt(3))
        assertEquals(listOf(b), t.othersThan(99))
    }
}
