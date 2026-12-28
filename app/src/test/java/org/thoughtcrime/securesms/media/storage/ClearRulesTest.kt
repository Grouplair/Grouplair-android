package org.thoughtcrime.securesms.media.storage

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.session.libsession.messaging.sending_receiving.attachments.AttachmentState

class ClearRulesTest {

    private val url = "http://filev2.getsession.org/file/123"

    @Test
    fun doneWithUrlCanBeCleared() {
        assertTrue(ClearRules.canClear(AttachmentState.DONE.value, url, hasPendingUpload = false))
    }

    @Test
    fun downloadingIsNeverCleared() {
        assertFalse(ClearRules.canClear(AttachmentState.DOWNLOADING.value, url, hasPendingUpload = false))
    }

    @Test
    fun doneWithoutUrlIsKept() {
        assertFalse(ClearRules.canClear(AttachmentState.DONE.value, "", hasPendingUpload = false))
        assertFalse(ClearRules.canClear(AttachmentState.DONE.value, null, hasPendingUpload = false))
    }

    @Test
    fun pendingUploadIsKept() {
        assertFalse(ClearRules.canClear(AttachmentState.DONE.value, url, hasPendingUpload = true))
    }

    @Test
    fun alreadyClearedIsSkipped() {
        assertFalse(ClearRules.canClear(AttachmentState.CLEARED.value, url, hasPendingUpload = false))
    }
}
