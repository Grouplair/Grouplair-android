package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.session.libsignal.utilities.AccountId

class GroupDmsTest {
    private var stored: String? = null
    private fun dms() = GroupDms(load = { stored }, save = { stored = it })
    private val g1 = AccountId("03" + "01".repeat(32))
    private val g2 = AccountId("03" + "02".repeat(32))
    private val p1 = "05" + "a1".repeat(32)
    private val p2 = "05" + "a2".repeat(32)

    @Test fun peersMapToTheirGroupAndSurviveAReload() {
        dms().apply { add(p1, g1); add(p2, g2) }
        val again = dms()
        assertEquals(g1, again.groupFor(p1))
        assertEquals(g2, again.groupFor(p2))
        assertEquals(setOf(p1), again.peersOf(g1))
        assertNull(again.groupFor("05" + "ff".repeat(32)))
    }

    @Test fun removeGroupKeepsThePeerButMarksTheGroupLeft() {
        dms().apply { add(p1, g1); removeGroup(g1) }
        val again = dms()
        assertEquals(g1, again.groupFor(p1))
        assertTrue(again.isLeft(g1))
        assertFalse(again.isLeft(g2))
    }

    @Test fun corruptStorageStartsEmpty() {
        stored = "{not json"
        assertNull(dms().groupFor(p1))
    }

    @Test fun removingAChatForgetsThePeer() {
        dms().apply { add(p1, g1); add(p2, g1); remove(p1) }
        val again = dms()
        assertNull(again.groupFor(p1))
        assertEquals(setOf(p2), again.allPeers())
    }
}
