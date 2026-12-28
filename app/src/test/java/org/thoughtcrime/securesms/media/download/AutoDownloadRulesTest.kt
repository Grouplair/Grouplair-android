package org.thoughtcrime.securesms.media.download

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoDownloadRulesTest {

    private fun decide(
        chatOverride: Boolean? = null,
        legacyOptIn: Boolean = false,
        globalOn: Boolean = true,
        groupsOn: Boolean = true,
        isGroup: Boolean = false,
        approved: Boolean = true,
        requestsOn: Boolean = false,
    ) = AutoDownloadRules.shouldAutoDownload(chatOverride, legacyOptIn, globalOn, groupsOn, isGroup, approved, requestsOn)

    @Test fun approvedContactDownloadsWhenGlobalOn() = assertTrue(decide())
    @Test fun nothingWhenGlobalOff() = assertFalse(decide(globalOn = false))
    @Test fun groupFollowsGroupsSwitch() {
        assertTrue(decide(isGroup = true, groupsOn = true))
        assertFalse(decide(isGroup = true, groupsOn = false))
    }
    @Test fun messageRequestNeverAutomatic() = assertFalse(decide(approved = false))
    @Test fun chatOffBeatsEverything() = assertFalse(decide(chatOverride = false, legacyOptIn = true))
    @Test fun chatOnBeatsGlobalOffAndGroupsOff() = assertTrue(decide(chatOverride = true, globalOn = false, isGroup = true, groupsOn = false))
    @Test fun legacyTapOptInStillWorksWhenGlobalOff() = assertTrue(decide(legacyOptIn = true, globalOn = false))
    @Test fun messageRequestDownloadsWhenRequestsSwitchOn() = assertTrue(decide(approved = false, requestsOn = true))
    @Test fun requestsSwitchNeedsGlobalOn() = assertFalse(decide(approved = false, requestsOn = true, globalOn = false))
}
