package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Test

class AppUpdatesTest {
    @Test fun modeFromPriority() {
        assertEquals(UpdateMode.IMMEDIATE, updateMode(available = true, priority = 5, flexibleAllowed = true, immediateAllowed = true))
        assertEquals(UpdateMode.IMMEDIATE, updateMode(available = true, priority = 4, flexibleAllowed = true, immediateAllowed = true))
        assertEquals(UpdateMode.FLEXIBLE, updateMode(available = true, priority = 3, flexibleAllowed = true, immediateAllowed = true))
        assertEquals(UpdateMode.NONE, updateMode(available = false, priority = 5, flexibleAllowed = true, immediateAllowed = true))
        assertEquals(UpdateMode.FLEXIBLE, updateMode(available = true, priority = 5, flexibleAllowed = true, immediateAllowed = false))
        assertEquals(UpdateMode.NONE, updateMode(available = true, priority = 0, flexibleAllowed = false, immediateAllowed = true))
    }

    @Test fun flexibleOfferDownloadAndRestart() {
        val flow = AppUpdateFlow()
        assertEquals(UpdateMode.FLEXIBLE, flow.onInfo(available = true, priority = 1, flexibleAllowed = true, immediateAllowed = true))
        assertEquals(AppUpdateFlow.Banner.OFFER, flow.banner)
        flow.onDownloading()
        assertEquals(AppUpdateFlow.Banner.HIDDEN, flow.banner)
        flow.onDownloaded()
        assertEquals(AppUpdateFlow.Banner.RESTART, flow.banner)
    }

    @Test fun laterHidesTheOfferUntilTheNextStartButNotTheRestart() {
        val flow = AppUpdateFlow()
        flow.onInfo(available = true, priority = 1, flexibleAllowed = true, immediateAllowed = true)
        flow.dismiss()
        assertEquals(AppUpdateFlow.Banner.HIDDEN, flow.banner)
        flow.onInfo(available = true, priority = 1, flexibleAllowed = true, immediateAllowed = true)
        assertEquals(AppUpdateFlow.Banner.HIDDEN, flow.banner)
        flow.onDownloaded()
        assertEquals(AppUpdateFlow.Banner.RESTART, flow.banner)
    }

    @Test fun immediateShowsNoBanner() {
        val flow = AppUpdateFlow()
        assertEquals(UpdateMode.IMMEDIATE, flow.onInfo(available = true, priority = 5, flexibleAllowed = true, immediateAllowed = true))
        assertEquals(AppUpdateFlow.Banner.HIDDEN, flow.banner)
    }
}
