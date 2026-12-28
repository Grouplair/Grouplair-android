package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.thoughtcrime.securesms.util.MockLoggingRule
import org.session.libsignal.utilities.AccountId
import org.thoughtcrime.securesms.util.AvatarUtils

@OptIn(ExperimentalCoroutinesApi::class)
class InviteAcceptanceTest {
    @get:Rule val logging = MockLoggingRule()

    private val group = AccountId("03" + "a".repeat(64))

    @Test fun triesAgainUntilItIsSent() = runTest {
        var sends = 0
        val a = InviteAcceptance(send = { if (++sends < 3) error("offline") }, stillInvited = { true }, scope = this)
        assertTrue(a.announce(group))
        assertEquals(3, sends)
        sends = -100
        assertFalse(a.announce(group))
    }

    @Test fun repairsOnlyWhenStillInvitedAndNotTooOften() = runTest {
        var sends = 0
        var invited = false
        var now = 1_000L
        val a = InviteAcceptance(send = { sends++ }, stillInvited = { invited }, scope = this, now = { now })
        a.repairLater(group); advanceUntilIdle()
        assertEquals(0, sends)
        invited = true
        a.repairLater(group); a.repairLater(group); advanceUntilIdle()
        assertEquals(1, sends)
        now += 11 * 60_000
        a.repairLater(group); advanceUntilIdle()
        assertEquals(2, sends)
    }

    @Test fun onlyIdsGetTheNeutralPerson() {
        for (id in listOf("0526…8b6a", "0526...8b6a", "05" + "a1".repeat(32))) assertTrue(id, AvatarUtils.isJustAnId(id))
        for (name in listOf("Zero", "05", "0512 Mike", "2Pac", "")) assertFalse(name, AvatarUtils.isJustAnId(name))
    }
}
