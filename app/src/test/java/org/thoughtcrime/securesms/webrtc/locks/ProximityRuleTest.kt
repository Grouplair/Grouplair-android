package org.thoughtcrime.securesms.webrtc.locks

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Upstream bug #244: the screen went black on speakerphone when a hand came near the sensor. */
class ProximityRuleTest {
    private fun use(horizontal: Boolean = false, wifiOk: Boolean = true, video: Boolean = false, earpiece: Boolean = true) =
        ProximityRule.useProximity(horizontal, wifiOk, video, earpiece)

    @Test fun earpieceCallUsesSensor() = assertTrue(use())
    @Test fun speakerphoneDoesNot() = assertFalse(use(earpiece = false))
    @Test fun videoCallDoesNot() = assertFalse(use(video = true))
    @Test fun phoneLyingFlatDoesNot() = assertFalse(use(horizontal = true))
}
