package org.thoughtcrime.securesms.webrtc.locks

/** When the proximity sensor may turn the screen off during a call (upstream #244: not on speakerphone). */
object ProximityRule {
    @JvmStatic
    fun useProximity(phoneHorizontal: Boolean, wifiLockOk: Boolean, inVideo: Boolean, audioOnEarpiece: Boolean): Boolean =
        !phoneHorizontal && wifiLockOk && !inVideo && audioOnEarpiece
}
