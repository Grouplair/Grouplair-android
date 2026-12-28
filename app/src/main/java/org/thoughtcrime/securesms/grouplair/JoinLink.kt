package org.thoughtcrime.securesms.grouplair

/** Join links from grouplair.com (part 4): grouplair://join/<CODE> opens [JoinGroupActivity]. */
object JoinLink {
    private const val PREFIX = "grouplair://join/"

    fun codeFrom(uri: String?): String? {
        if (uri == null || !uri.startsWith(PREFIX, ignoreCase = true)) return null
        val raw = uri.substring(PREFIX.length).trimEnd('/').substringBefore('?').substringBefore('#')
        if (raw.isEmpty() || '/' in raw) return null
        return GrouplairProtocol.normalizeCode(java.net.URLDecoder.decode(raw, "UTF-8"))
    }
}
