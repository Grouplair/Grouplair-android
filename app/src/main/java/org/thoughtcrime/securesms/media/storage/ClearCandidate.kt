package org.thoughtcrime.securesms.media.storage

import org.session.libsession.messaging.sending_receiving.attachments.AttachmentId

/** An attachment row that holds a local file, with what is needed to decide whether it may be cleared. */
data class ClearCandidate(val id: AttachmentId, val transferState: Int, val url: String?)
