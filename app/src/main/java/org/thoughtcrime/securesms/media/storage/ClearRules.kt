package org.thoughtcrime.securesms.media.storage

import org.session.libsession.messaging.sending_receiving.attachments.AttachmentState

object ClearRules {
    /**
     * Media may only be cleared when it is fully downloaded/sent, can be fetched again (has a URL),
     * is not part of an upload that is still running, and was not saved by the user.
     */
    fun canClear(state: Int, url: String?, hasPendingUpload: Boolean, saved: Boolean = false): Boolean =
        state == AttachmentState.DONE.value && !url.isNullOrEmpty() && !hasPendingUpload && !saved
}
