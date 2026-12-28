package org.thoughtcrime.securesms.conversation.v2

/** Sucsession (upstream #283): stores which message a draft reply quotes, as "timestamp|author". */
object QuoteDraftCodec {
    data class QuoteRef(val timestamp: Long, val author: String)

    fun encode(timestamp: Long, author: String): String = "$timestamp|$author"

    fun decode(value: String?): QuoteRef? {
        val parts = value?.split('|', limit = 2) ?: return null
        if (parts.size != 2 || parts[1].isBlank()) return null
        val ts = parts[0].toLongOrNull() ?: return null
        return QuoteRef(ts, parts[1])
    }
}
