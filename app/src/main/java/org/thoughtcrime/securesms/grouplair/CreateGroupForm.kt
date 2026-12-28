package org.thoughtcrime.securesms.grouplair

/** Rules for the "New grouplair group" screen. */
object CreateGroupForm {
    const val MAX_NAME = 120
    const val MIN_DESCRIPTION = 10
    const val MAX_DESCRIPTION = 2000
    /** What fits in the group itself (libsession, in bytes): anything longer makes creating the group fail. */
    const val MAX_NAME_BYTES = 100
    const val MAX_GROUP_DESCRIPTION_BYTES = 600
    /** The bot's admin rights reach the server a few seconds after promotion: publish is retried meanwhile. */
    const val MAX_PUBLISH_ATTEMPTS = 12
    const val PUBLISH_RETRY_MS = 10_000L

    fun canCreate(name: String, description: String, publish: Boolean): Boolean =
        nameOk(name) && descriptionMissing(description, publish) == 0

    fun nameOk(name: String): Boolean = name.trim().length >= 3 && NameFilter.blocked(name) == null

    /** [text] cut to at most [max] bytes, never in the middle of a character. */
    fun fit(text: String, max: Int): String {
        var end = 0
        var bytes = 0
        while (end < text.length) {
            val cp = text.codePointAt(end)
            bytes += when { cp < 0x80 -> 1; cp < 0x800 -> 2; cp < 0x10000 -> 3; else -> 4 }
            if (bytes > max) break
            end += Character.charCount(cp)
        }
        return text.substring(0, end)
    }

    /** How many characters the description still needs (public groups only). */
    fun descriptionMissing(description: String, publish: Boolean): Int =
        if (publish) (MIN_DESCRIPTION - description.trim().length).coerceAtLeast(0) else 0

    fun shouldRetryPublish(status: String?, attempt: Int): Boolean =
        attempt < MAX_PUBLISH_ATTEMPTS && (status == null || status == "not_admin" || status == "unknown_group")
}
