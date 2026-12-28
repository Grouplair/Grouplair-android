package org.thoughtcrime.securesms.video

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.session.libsignal.utilities.Log
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Sucsession (upstream #2065): re-encodes a video (H.264/AAC MP4) so it fits under [maxBytes].
 * Returns the compressed file (caller deletes it) or null when the video cannot be made to fit.
 */
object VideoCompressor {
    private const val TAG = "VideoCompressor"

    suspend fun compress(context: Context, source: Uri, maxBytes: Long): File? {
        val (durationMs, height) = withContext(Dispatchers.IO) { probe(context, source) } ?: return null
        var plan = VideoTargetPlanner.plan(durationMs, height, maxBytes) ?: return null

        repeat(2) { attempt ->
            val out = File(context.cacheDir, "compressed-${System.nanoTime()}.mp4")
            try {
                export(context, source, plan, out)
                if (out.length() in 1..maxBytes) return out
                Log.w(TAG, "Attempt ${attempt + 1} too big (${out.length()} bytes), lowering bitrate")
            } catch (e: Exception) {
                Log.w(TAG, "Video compression failed", e)
            }
            out.delete()
            plan = plan.copy(videoBitrate = (plan.videoBitrate * 0.7).toInt())
        }
        return null
    }

    private fun probe(context: Context, uri: Uri): Pair<Long, Int>? = runCatching {
        MediaMetadataRetriever().use { r ->
            r.setDataSource(context, uri)
            val duration = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return null
            val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            // use the shorter side as "height" so portrait videos are treated the same as landscape
            duration to (if (rotation % 180 == 0) minOf(w, h).takeIf { it > 0 } ?: h else minOf(w, h))
        }
    }.getOrNull()

    @OptIn(UnstableApi::class)
    private suspend fun export(context: Context, source: Uri, plan: VideoTargetPlanner.Plan, out: File) =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(
                        DefaultEncoderFactory.Builder(context)
                            .setRequestedVideoEncoderSettings(
                                VideoEncoderSettings.Builder().setBitrate(plan.videoBitrate).build()
                            )
                            .build()
                    )
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (cont.isActive) cont.resume(Unit)
                        }

                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            if (cont.isActive) cont.resumeWithException(exportException)
                        }
                    })
                    .build()

                val item = EditedMediaItem.Builder(MediaItem.fromUri(source))
                    .setEffects(Effects(emptyList(), listOf(Presentation.createForShortSide(plan.height))))
                    .build()

                transformer.start(item, out.absolutePath)
                cont.invokeOnCancellation { transformer.cancel() }
            }
        }
}
