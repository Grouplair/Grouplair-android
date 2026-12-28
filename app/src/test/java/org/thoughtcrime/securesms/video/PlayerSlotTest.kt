package org.thoughtcrime.securesms.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PlayerSlotTest {

    private class P(val name: String)

    private val released = mutableListOf<P>()
    private val slot = PlayerSlot<P> { released += it }

    @Test
    fun replaceReleasesPreviousPlayer() {
        val a = P("a"); val b = P("b")
        slot.replace(a)
        slot.replace(b)
        assertEquals(listOf(a), released)
        assertSame(b, slot.current)
    }

    @Test
    fun clearReleasesAndEmpties() {
        val a = P("a")
        slot.replace(a)
        slot.clear()
        assertEquals(listOf(a), released)
        assertNull(slot.current)
    }

    @Test
    fun clearTwiceReleasesOnce() {
        slot.replace(P("a"))
        slot.clear()
        slot.clear()
        assertEquals(1, released.size)
    }
}
