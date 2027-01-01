package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.thoughtcrime.securesms.preferences.PreferenceKey
import org.thoughtcrime.securesms.preferences.PreferenceStorage

class StatusEmojisTest {
    private val me = "05" + "c".repeat(64)
    private val alice = "05" + "a".repeat(64)
    private val prefs = Prefs()
    private fun store() = StatusEmojis(prefs) { me }

    @Test fun `newest message decides, also when an old one arrives late`() {
        val s = store()
        s.onVisibleMessage(alice, false, 3, 200)
        s.onVisibleMessage(alice, false, 1, 100)
        assertEquals(StatusEmoji.FLAME, s.statusOf(alice))
        s.onVisibleMessage(alice, false, 0, 300)
        assertNull(s.statusOf(alice))
        s.onVisibleMessage(alice, false, 3, 250)
        assertNull(s.statusOf(alice))
    }

    @Test fun `unknown id shows nothing`() {
        val s = store()
        s.onVisibleMessage(alice, false, 999, 1)
        assertNull(s.statusOf(alice))
    }

    @Test fun `own status is ours only and can be cleared`() {
        val s = store()
        s.setOwn(StatusEmoji.PEACH)
        s.onVisibleMessage(me, true, 3, 1)
        assertEquals(StatusEmoji.PEACH, s.statusOf(me))
        assertNull(s.statusOf(alice))
        s.setOwn(null)
        assertNull(s.statusOf(me))
    }

    @Test fun `survives reload`() {
        store().apply { setOwn(StatusEmoji.DEVIL); onVisibleMessage(alice, false, 6, 5) }
        assertEquals(StatusEmoji.DEVIL, store().statusOf(me))
        assertEquals(StatusEmoji.RAINBOW, store().statusOf(alice))
    }

    @Test fun `people without an emoji are not kept`() {
        val s = store()
        s.onVisibleMessage(alice, false, 6, 5)
        s.onVisibleMessage(alice, false, 0, 6)
        assertEquals(emptyMap<String, StatusEmojis.Entry>(), store().state.value.others)
    }

    @Test fun `wire ids are unique and fixed`() {
        assertEquals((1..21).toList(), StatusEmoji.entries.map { it.id })
        assertEquals((8..21).toList(), StatusEmoji.entries.filter { it.vip }.map { it.id })
        assertEquals((12..21).toList(), StatusEmoji.entries.filter { it.owner }.map { it.id })
    }

    @Test fun `VIP emoji shows only for a VIP`() {
        val vips = mutableSetOf<String>()
        val s = StatusEmojis(prefs, isVip = { it in vips }) { me }
        s.onVisibleMessage(alice, false, 8, 1)
        s.setOwn(StatusEmoji.ROCKET)
        assertNull(s.statusOf(alice))
        assertNull(s.statusOf(me))
        assertEquals(0, s.ownStatusId(withPass = false))
        vips += listOf(alice, me)
        assertEquals(StatusEmoji.DIAMOND, s.statusOf(alice))
        assertEquals(StatusEmoji.ROCKET, s.statusOf(me))
        assertEquals(11, s.ownStatusId(withPass = true))
    }

    @Test fun `owner emoji shows only for the owner, not for other VIPs`() {
        val s = StatusEmojis(prefs, isVip = { true }, isOwner = { it == me }) { me }
        s.onVisibleMessage(alice, false, 12, 1)
        s.setOwn(StatusEmoji.CROWN)
        assertNull(s.statusOf(alice))
        assertEquals(StatusEmoji.CROWN, s.statusOf(me))
    }

    @Test fun `VIP emoji in a protected group comes from the bot`() {
        val s = StatusEmojis(prefs, isVip = { it == alice }, groupEmoji = { if (it == alice) 9 else 0 }) { me }
        assertEquals(StatusEmoji.STAR, s.statusOf(alice))
        assertNull(s.statusOf(me))
    }

    class Prefs : PreferenceStorage {
        private val values = mutableMapOf<String, Any?>()
        override fun <T> set(key: PreferenceKey<T>, value: T) { values[key.name] = value }
        override fun remove(key: PreferenceKey<*>) { values.remove(key.name) }
        @Suppress("UNCHECKED_CAST")
        override fun <T> get(key: PreferenceKey<T>): T =
            (values[key.name] ?: (key.strategy as? PreferenceKey.Strategy.PrimitiveInt)?.defaultValue
                ?: (key.strategy as? PreferenceKey.Strategy.PrimitiveBoolean)?.defaultValue) as T
        override fun changes(): Flow<PreferenceKey<*>> = emptyFlow()
        override fun <T> watch(scope: CoroutineScope, key: PreferenceKey<T>): StateFlow<T> = throw UnsupportedOperationException()
    }
}
