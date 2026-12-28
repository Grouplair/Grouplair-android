package org.thoughtcrime.securesms.notifications

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PushWithoutDataTest {
    @Test fun aChangedMemberListIsNeverANewMessage() {
        for (fetched in listOf(true, false)) assertFalse(genericNotificationFor(isMessage = false, fetched))
    }

    @Test fun aLongMessageOnlyWhenItCouldNotBeFetched() {
        assertFalse(genericNotificationFor(isMessage = true, fetched = true))
        assertTrue(genericNotificationFor(isMessage = true, fetched = false))
    }
}
