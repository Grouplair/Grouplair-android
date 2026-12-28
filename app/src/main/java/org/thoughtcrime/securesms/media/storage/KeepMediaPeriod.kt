package org.thoughtcrime.securesms.media.storage

/** How long downloaded media is kept before the daily cleanup removes the local copy. */
enum class KeepMediaPeriod(val millis: Long?) {
    DAYS_3(3 * DAY),
    WEEK_1(7 * DAY),
    MONTH_1(30 * DAY),
    FOREVER(null);

    /** Messages sent before the returned time get their media cleared; null = keep everything. */
    fun cutoffFor(nowMillis: Long): Long? = millis?.let { nowMillis - it }

    companion object {
        const val PREF_KEY = "sucsession.keep_media"
        val DEFAULT = FOREVER

        fun fromKey(key: String?): KeepMediaPeriod = entries.firstOrNull { it.name == key } ?: DEFAULT
    }
}

private const val DAY = 24L * 60 * 60 * 1000
