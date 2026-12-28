package org.thoughtcrime.securesms.conversation.v2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Upstream bug #283: a draft reply lost the message it was replying to after the app was closed. */
class QuoteDraftCodecTest {
    private val author = "05" + "ab".repeat(32)

    @Test fun roundTrip() {
        val encoded = QuoteDraftCodec.encode(1_700_000_000_123L, author)
        assertEquals(QuoteDraftCodec.QuoteRef(1_700_000_000_123L, author), QuoteDraftCodec.decode(encoded))
    }

    @Test fun garbageIsIgnored() {
        assertNull(QuoteDraftCodec.decode(null))
        assertNull(QuoteDraftCodec.decode(""))
        assertNull(QuoteDraftCodec.decode("abc"))
        assertNull(QuoteDraftCodec.decode("12|"))
    }
}
