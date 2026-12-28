package org.thoughtcrime.securesms.mms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Upstream bug #1455: a photo sent "as document" was still scaled down before upload. */
class DocumentMimeTest {
    @Test fun imageSentAsDocumentBecomesPlainFile() =
        assertEquals("application/octet-stream", DocumentMime.forDocument("image/jpeg"))

    @Test fun otherDocumentsKeepTheirType() {
        assertEquals("application/pdf", DocumentMime.forDocument("application/pdf"))
        assertEquals("video/mp4", DocumentMime.forDocument("video/mp4"))
    }

    @Test fun onlyImagesAreProcessedBeforeUpload() {
        assertTrue(DocumentMime.processBeforeUpload("image/png"))
        assertFalse(DocumentMime.processBeforeUpload("application/octet-stream"))
        assertFalse(DocumentMime.processBeforeUpload("application/pdf"))
    }
}
