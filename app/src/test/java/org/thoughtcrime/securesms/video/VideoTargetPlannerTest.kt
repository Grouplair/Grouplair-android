package org.thoughtcrime.securesms.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Upstream #2065: videos over the 10 MB file-server limit are compressed to fit instead of refused. */
class VideoTargetPlannerTest {
    private val max = 10_000_000L

    @Test fun shortClipFitsAt720p() {
        val p = VideoTargetPlanner.plan(durationMs = 20_000, sourceHeight = 2160, maxBytes = max)!!
        assertEquals(720, p.height)
        // whole file (video + audio) must stay under the limit with margin
        assertTrue((p.videoBitrate + VideoTargetPlanner.AUDIO_BITRATE).toLong() * 20 / 8 <= (max * 0.92).toLong())
    }

    @Test fun longerClipGetsLowerResolution() {
        val p = VideoTargetPlanner.plan(durationMs = 120_000, sourceHeight = 1080, maxBytes = max)!!
        assertTrue(p.height < 720)
    }

    @Test fun neverUpscales() {
        val p = VideoTargetPlanner.plan(durationMs = 10_000, sourceHeight = 360, maxBytes = max)!!
        assertEquals(360, p.height)
    }

    @Test fun tooLongVideoIsRefused() {
        assertNull(VideoTargetPlanner.plan(durationMs = 20 * 60_000, sourceHeight = 1080, maxBytes = max))
    }

    @Test fun unknownSourceHeightStillPlans() {
        assertNotNull(VideoTargetPlanner.plan(durationMs = 30_000, sourceHeight = 0, maxBytes = max))
    }
}
