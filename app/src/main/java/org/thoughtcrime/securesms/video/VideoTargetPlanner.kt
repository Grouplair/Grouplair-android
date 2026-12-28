package org.thoughtcrime.securesms.video

/**
 * Picks the bitrate and resolution that make a video fit the file-server limit (upstream #2065).
 * Returns null when the video is too long to fit at an acceptable quality.
 */
object VideoTargetPlanner {
    const val AUDIO_BITRATE = 128_000 // Transformer default AAC bitrate (upper bound)
    private const val MIN_VIDEO_BITRATE = 150_000
    private const val SAFETY = 0.92 // room for container overhead and encoder overshoot

    data class Plan(val videoBitrate: Int, val height: Int)

    fun plan(durationMs: Long, sourceHeight: Int, maxBytes: Long): Plan? {
        if (durationMs <= 0) return null
        val seconds = durationMs / 1000.0
        val totalBitrate = (maxBytes * SAFETY * 8 / seconds).toLong()
        val videoBitrate = totalBitrate - AUDIO_BITRATE
        if (videoBitrate < MIN_VIDEO_BITRATE) return null

        val wanted = when {
            videoBitrate >= 2_000_000 -> 720
            videoBitrate >= 800_000 -> 540
            videoBitrate >= 400_000 -> 480
            else -> 360
        }
        val height = if (sourceHeight in 1 until wanted) sourceHeight else wanted
        return Plan(videoBitrate.coerceAtMost(4_000_000).toInt(), height)
    }
}
