package org.thoughtcrime.securesms.media.storage

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.session.libsession.messaging.sending_receiving.attachments.AttachmentId
import org.session.libsession.messaging.sending_receiving.attachments.AttachmentState

class SavedMediaTest {
    private var stored = emptySet<String>()
    private val saved = SavedMedia(load = { stored }, store = { stored = it })

    @Test fun `saved media is remembered by row and unique id`() {
        saved.add(AttachmentId(7, 100))
        assertTrue(SavedMedia.key(AttachmentId(7, 100)) in saved.all())
        assertFalse("a reused row is another file", SavedMedia.key(AttachmentId(7, 101)) in saved.all())
    }

    @Test fun `saved media is never cleared`() {
        assertFalse(ClearRules.canClear(AttachmentState.DONE.value, "https://x/1", hasPendingUpload = false, saved = true))
        assertTrue(ClearRules.canClear(AttachmentState.DONE.value, "https://x/1", hasPendingUpload = false, saved = false))
    }
}
