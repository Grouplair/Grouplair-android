package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Test
import org.session.libsession.utilities.Address
import org.session.libsignal.utilities.AccountId
import org.thoughtcrime.securesms.grouplair.CreateGrouplairGroupViewModel.Step
import org.thoughtcrime.securesms.grouplair.CreateGrouplairGroupViewModel.UiState

class CreateGroupFailedTest {
    private val group = Address.Group(AccountId("03" + "ab".repeat(32)))

    @Test fun `a group that exists is not reported as failed`() {
        val s = UiState(step = Step.ADDING_BOT, groupAddress = group).failed()
        assertEquals(Step.DONE, s.step)
        assertEquals(CreateGrouplairGroupViewModel.NO_CODE, s.publishStatus)
        assertEquals(group, s.groupAddress)
    }

    @Test fun `no group, or publishing an existing one, is a failure`() {
        assertEquals(Step.FAILED, UiState(step = Step.CREATING).failed().step)
        assertEquals(Step.FAILED, UiState(existingGroup = "03", step = Step.ADDING_BOT, groupAddress = group).failed().step)
    }
}
