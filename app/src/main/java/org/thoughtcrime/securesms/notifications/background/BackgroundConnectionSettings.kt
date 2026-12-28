package org.thoughtcrime.securesms.notifications.background

import org.thoughtcrime.securesms.preferences.PreferenceKey
import kotlin.time.Duration.Companion.seconds

object BackgroundConnectionSettings {
    /** Up to 485: per account. Now one choice for the phone, see [BackgroundSwitch]. */
    val ENABLED: PreferenceKey<Boolean> = PreferenceKey.boolean("sucsession.background_connection", true)

    val INTERVAL = 30.seconds
    val ROUND_TIMEOUT = 45.seconds
}
