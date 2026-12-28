package org.thoughtcrime.securesms.mms

/**
 * Sucsession (upstream #1455): a photo chosen with the "document" picker must arrive untouched.
 * It is sent as a plain file, and only real image attachments are processed (scaled) before upload.
 */
object DocumentMime {
    const val PLAIN_FILE = "application/octet-stream"

    fun forDocument(resolvedMime: String): String =
        if (resolvedMime.startsWith("image/")) PLAIN_FILE else resolvedMime

    fun processBeforeUpload(contentType: String): Boolean = contentType.startsWith("image/")
}
