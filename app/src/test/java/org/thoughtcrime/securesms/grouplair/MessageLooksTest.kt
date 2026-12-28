package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MessageLooksTest {
    private val owner = "05" + "a".repeat(64)
    private val other = "05" + "b".repeat(64)
    private val look = MessageLook(BubbleStyle.GOLD.id)
    private val prefs = StatusEmojisTest.Prefs()
    private val vip = VipPayload(1, ByteArray(64), 0, 0, ByteArray(64))
    private fun looks() = MessageLooks(prefs) { sender, p -> sender == owner && p != null }

    @Test fun `only the proven owner and the official bot can style`() {
        val l = looks()
        l.onMessage(owner, 1, look, vip)
        l.onMessage(owner, 2, look, null)
        l.onMessage(other, 3, look, vip)
        l.onMessage(GrouplairProtocol.BOT_ID, 4, look, null)
        assertEquals(look, l.of(owner, 1))
        assertNull(l.of(owner, 2))
        assertNull(l.of(other, 3))
        assertEquals(look, l.of(GrouplairProtocol.BOT_ID, 4))
        assertEquals("survives restart", look, looks().of(owner, 1))
    }

    @Test fun `keeps the newest looks only`() {
        val l = looks()
        for (i in 1L..510L) l.put(owner, i, look)
        assertNull(l.of(owner, 10))
        assertEquals(look, l.of(owner, 11))
        assertEquals(look, l.of(owner, 510))
    }

    @Test fun `garbage and plain looks are nothing`() {
        for (bad in listOf("", "x", "[]", "{}", """{"b":99}""", """{"s":[{"e":1,"f":5,"t":5}]}""", "x".repeat(5000)))
            assertNull(bad.take(20), MessageLook.parse(bad.toByteArray()))
        assertNull(MessageLook.parse(null))
        assertEquals(MessageLook(8), MessageLook.parse("""{"b":8,"new":1}""".toByteArray()))
    }

    @Test fun `tapping an effect again removes it, another colour replaces it`() {
        val red = MessageLook().toggled(TextEffect.COLOUR, 0, 4, 1)
        assertEquals(listOf(LookSpan(1, 0, 4, 2)), red.toggled(TextEffect.COLOUR, 0, 4, 2).spans)
        assertEquals(emptyList<LookSpan>(), red.toggled(TextEffect.COLOUR, 0, 4, 1).spans)
        assertEquals(2, red.toggled(TextEffect.COLOUR, 1, 4, 1).spans.size)
    }

    @Test fun `ids are fixed`() {
        assertEquals((0..8).toList(), BubbleStyle.entries.map { it.id })
        assertEquals((1..13).toList(), TextEffect.entries.map { it.id })
    }
}
