package org.thoughtcrime.securesms.grouplair

import androidx.annotation.StringRes
import network.loki.messenger.R

/** Text shown for each join status from the grouplair bot (null = no answer in time). */
object JoinResultText {
    @StringRes
    fun messageFor(status: String?): Int = when (status) {
        null -> R.string.sucsession_join_timeout
        "invited" -> R.string.sucsession_join_invited
        "pending" -> R.string.sucsession_join_pending
        "already" -> R.string.sucsession_join_already
        "full" -> R.string.sucsession_join_full
        "unknown" -> R.string.sucsession_join_unknown
        "not_admin" -> R.string.sucsession_join_not_admin
        "busy", "ratelimited" -> R.string.sucsession_join_try_later
        else -> R.string.sucsession_join_error
    }

    /** "2 h 15 min", rounded up to whole minutes. */
    fun duration(context: android.content.Context, seconds: Long): String {
        val minutes = ((seconds + 59) / 60).coerceAtLeast(1)
        val h = (minutes / 60).toInt()
        val m = (minutes % 60).toInt()
        return when {
            h == 0 -> context.getString(R.string.grouplair_duration_m, m)
            m == 0 -> context.getString(R.string.grouplair_duration_h, h)
            else -> context.getString(R.string.grouplair_duration_h_m, h, m)
        }
    }

    fun cooldown(context: android.content.Context, seconds: Long): String =
        context.getString(R.string.grouplair_join_cooldown, duration(context, seconds))

    /** Statuses after which there is nothing left to do on this screen. */
    fun isDone(status: String?): Boolean = status == "invited" || status == "already" || status == "pending"

    /** Statuses where trying the same group again right away makes sense (null = no answer in time). */
    fun canRetry(status: String?): Boolean =
        status == "busy" || messageFor(status) in setOf(R.string.sucsession_join_timeout, R.string.sucsession_join_error)

    /** Whether the text takes the group name as %1$s. */
    fun takesName(status: String?): Boolean = isDone(status)
}
