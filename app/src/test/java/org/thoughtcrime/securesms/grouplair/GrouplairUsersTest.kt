package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.thoughtcrime.securesms.preferences.PreferenceKey
import org.thoughtcrime.securesms.preferences.PreferenceStorage

class GrouplairUsersTest {
    private val alice = "05" + "a".repeat(64)
    private val bob = "05" + "b".repeat(64)

    @Test
    fun `marked message records sender`() {
        val users = GrouplairUsers(InMemoryPreferences())
        users.onVisibleMessage(alice, isSelf = false, marked = true)
        assertTrue(users.contains(alice))
        assertFalse(users.contains(bob))
        assertEquals(setOf(alice), users.users.value)
    }

    @Test
    fun `unmarked message clears flag`() {
        val users = GrouplairUsers(InMemoryPreferences())
        users.onVisibleMessage(alice, isSelf = false, marked = true)
        users.onVisibleMessage(alice, isSelf = false, marked = false)
        assertFalse(users.contains(alice))
    }

    @Test
    fun `self send not recorded`() {
        val users = GrouplairUsers(InMemoryPreferences())
        users.onVisibleMessage(alice, isSelf = true, marked = true)
        assertFalse(users.contains(alice))
    }

    @Test
    fun `survives reload`() {
        val prefs = InMemoryPreferences()
        GrouplairUsers(prefs).onVisibleMessage(alice, isSelf = false, marked = true)
        assertTrue(GrouplairUsers(prefs).contains(alice))
    }

    private class InMemoryPreferences : PreferenceStorage {
        private val values = mutableMapOf<String, Any?>()
        override fun <T> set(key: PreferenceKey<T>, value: T) { values[key.name] = value }
        override fun remove(key: PreferenceKey<*>) { values.remove(key.name) }
        @Suppress("UNCHECKED_CAST")
        override fun <T> get(key: PreferenceKey<T>): T = values[key.name] as T
        override fun changes(): Flow<PreferenceKey<*>> = emptyFlow()
        override fun <T> watch(scope: CoroutineScope, key: PreferenceKey<T>): StateFlow<T> =
            throw UnsupportedOperationException()
    }
}
