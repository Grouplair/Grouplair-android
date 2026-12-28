package org.thoughtcrime.securesms.grouplair

import network.loki.messenger.R

/** Safety (2026-11-30): report reasons (same keys as the bot) and the result text. */
object GroupReport {
    data class Reason(val key: String, val label: Int)

    val REASONS = listOf(
        Reason("illegal", R.string.grouplair_report_illegal),
        Reason("underage", R.string.grouplair_report_underage),
        Reason("scam", R.string.grouplair_report_scam),
        Reason("spam", R.string.grouplair_report_spam),
        Reason("harassment", R.string.grouplair_report_harassment),
        Reason("other", R.string.grouplair_report_other),
    )

    fun resultText(status: String?): Int = when (status) {
        "ok" -> R.string.grouplair_report_sent
        "ratelimited" -> R.string.grouplair_report_ratelimited
        else -> R.string.grouplair_report_failed
    }
}
