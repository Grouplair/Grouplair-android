package org.thoughtcrime.securesms.grouplair

import org.thoughtcrime.securesms.preferences.PreferenceKey

/** 18+ groups and categories stay hidden unless the user switches them on (2026-11-27, needed for Google Play). */
object AdultFilter {
    val SHOW_ADULT: PreferenceKey<Boolean> = PreferenceKey.boolean("grouplair.show_adult", false)

    fun groups(items: List<GrouplairGroup>, showAdult: Boolean): List<GrouplairGroup> =
        if (showAdult) items else items.filterNot { it.isAdult }

    fun categories(items: List<GrouplairCategory>, showAdult: Boolean): List<GrouplairCategory> =
        if (showAdult) items else items.filter { it.nsfw == 0 }
}
