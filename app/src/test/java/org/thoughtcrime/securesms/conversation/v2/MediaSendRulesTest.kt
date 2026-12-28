package org.thoughtcrime.securesms.conversation.v2

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSendRulesTest {
    @Test fun approvedContactCanReceiveMedia() =
        assertTrue(MediaSendRules.allowedFor1on1(approvedMe = true, sendBeforeAccepted = false))

    @Test fun notYetAcceptedBlockedByDefaultSessionRule() =
        assertFalse(MediaSendRules.allowedFor1on1(approvedMe = false, sendBeforeAccepted = false))

    @Test fun notYetAcceptedAllowedWhenSwitchOn() =
        assertTrue(MediaSendRules.allowedFor1on1(approvedMe = false, sendBeforeAccepted = true))
}
