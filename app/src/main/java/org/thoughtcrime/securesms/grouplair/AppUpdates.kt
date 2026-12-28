package org.thoughtcrime.securesms.grouplair

import android.app.Activity

/** In-app updates via Google Play (2026-11-29): normally optional, forced when a release has priority >= 4. */
enum class UpdateMode { NONE, FLEXIBLE, IMMEDIATE }

const val FORCED_UPDATE_PRIORITY = 4

fun updateMode(available: Boolean, priority: Int, flexibleAllowed: Boolean, immediateAllowed: Boolean): UpdateMode = when {
    !available -> UpdateMode.NONE
    priority >= FORCED_UPDATE_PRIORITY && immediateAllowed -> UpdateMode.IMMEDIATE
    flexibleAllowed -> UpdateMode.FLEXIBLE
    else -> UpdateMode.NONE
}

/** What the home screen banner shows. "Later" hides the offer until the next app start (this object lives per process). */
class AppUpdateFlow {
    enum class Banner { HIDDEN, OFFER, RESTART }

    var banner: Banner = Banner.HIDDEN
        private set
    private var dismissed = false

    fun onInfo(available: Boolean, priority: Int, flexibleAllowed: Boolean, immediateAllowed: Boolean): UpdateMode {
        val mode = updateMode(available, priority, flexibleAllowed, immediateAllowed)
        if (mode == UpdateMode.FLEXIBLE && !dismissed && banner == Banner.HIDDEN) banner = Banner.OFFER
        return mode
    }

    fun onDownloading() { if (banner == Banner.OFFER) banner = Banner.HIDDEN }
    fun onDownloaded() { banner = Banner.RESTART }
    fun dismiss() { if (banner == Banner.OFFER) { dismissed = true; banner = Banner.HIDDEN } }
}

/** Play flavor: Google Play in-app updates; other flavors: nothing. Failures (no Play, sideloaded APK) are silent. */
interface AppUpdater {
    /** Called from the home screen's onResume; [show] gets the banner to display. */
    fun onResume(activity: Activity, show: (AppUpdateFlow.Banner) -> Unit)
    fun startFlexible(activity: Activity)
    fun completeUpdate()
    fun dismiss()
}
