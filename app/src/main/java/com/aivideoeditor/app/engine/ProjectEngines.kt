package com.aivideoeditor.app.engine

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.Presentation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.aivideoeditor.timeline.EngineCapabilities
import com.aivideoeditor.timeline.ExportProgress
import com.aivideoeditor.timeline.ExportSettings
import com.aivideoeditor.timeline.PreviewEngine
import com.aivideoeditor.timeline.RenderPlan
import com.aivideoeditor.timeline.RenderSegment
import com.aivideoeditor.timeline.TrackType
import java.io.File

/**
 * Step 6: real preview/export engines consuming the same RenderPlan.
 * Preview path B (ExoPlayer playlist + separate music player),
 * proved on the Oppo A95 in step 2. Export via Media3 Transformer.
 * Media source ids are resolved to content Uris by the caller;
 * engines never read Project or Room directly.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class ExoPlayerPreviewEngine(
    context: Context,
    private val resolveUri: (String) -> Uri?,
) : PreviewEngine {

    val videoPlayer: ExoPlayer = ExoPlayer.Builder(context).build()
    private val musicPlayer: ExoPlayer = ExoPlayer.Builder(context).build()
    private var plan: RenderPlan? = null

    override val capabilities = EngineCapabilities(
        maxVideoLayers = 1,
        supportsTextOverlay = false,
        supportsSeparateMusic = true,
        supportsPartialPreRender = false,
        maxExportWidthPx = 1920,
        maxExportHeightPx = 1080,
    )

    override fun load(plan: RenderPlan) {
        this.plan = plan
        val videoSegments = plan.layers
            .filter { it.type == TrackType.VIDEO && !it.hidden }
            .flatMap { it.segments }
            .sortedBy { it.startMs }
        val items = videoSegments.mapNotNull { segment ->
            resolveUri(segment.sourceId)?.let { uri -> clippedItem(uri, segment) }
        }
        videoPlayer.setMediaItems(items)
        videoPlayer.prepare()

        val musicSegments = plan.layers
            .filter { (it.type == TrackType.MUSIC || it.type == TrackType.VOICE) && !it.muted }
            .flatMap { it.segments }
            .sortedBy { it.startMs }
        val musicItems = musicSegments.mapNotNull { segment ->
            resolveUri(segment.sourceId)?.let { uri -> clippedItem(uri, segment) }
        }
        if (musicItems.isNotEmpty()) {
            musicPlayer.setMediaItems(musicItems)
            musicPlayer.prepare()
        } else {
            musicPlayer.clearMediaItems()
        }
    }

    override fun play() {
        videoPlayer.play()
        musicPlayer.play()
    }

    override fun pause() {
        videoPlayer.pause()
        musicPlayer.pause()
    }

    override fun seekTo(positionMs: Long) {
        // Playlist position is the sum of segment durations; seek inside
        // the segment that contains the timeline position.
        val segments = plan?.layers
            ?.filter { it.type == TrackType.VIDEO }
            ?.flatMap { it.segments }
            ?.sortedBy { it.startMs }
            ?: return
        var accumulated = 0L
        for ((index, segment) in segments.withIndex()) {
            val duration = segment.endMs - segment.startMs
            if (positionMs < accumulated + duration) {
                videoPlayer.seekTo(index, positionMs - accumulated)
                return
            }
            accumulated += duration
        }
        if (segments.isNotEmpty()) {
            videoPlayer.seekTo(segments.lastIndex, segments.last().endMs - segments.last().startMs)
        }
    }

    override fun update(plan: RenderPlan) {
        val wasPlaying = videoPlayer.isPlaying
        val position = currentPositionMs()
        load(plan)
        seekTo(position)
        if (wasPlaying) play()
    }

    override fun release() {
        videoPlayer.release()
        musicPlayer.release()
    }

    fun currentPositionMs(): Long {
        val segments = plan?.layers
            ?.filter { it.type == TrackType.VIDEO }
            ?.flatMap { it.segments }
            ?.sortedBy { it.startMs }
            ?: return videoPlayer.currentPosition.coerceAtLeast(0L)
        val index = videoPlayer.currentMediaItemIndex
        var accumulated = 0L
        for (i in 0 until minOf(index, segments.size)) {
            accumulated += segments[i].endMs - segments[i].startMs
        }
        return accumulated + videoPlayer.currentPosition.coerceAtLeast(0L)
    }

    fun isPlaying(): Boolean = videoPlayer.isPlaying

    private fun clippedItem(uri: Uri, segment: RenderSegment): MediaItem {
        return MediaItem.Builder()
            .setUri(uri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(segment.sourceInMs)
                    .setEndPositionMs(segment.sourceOutMs)
                    .build(),
            )
            .build()
    }

    fun applySpeed(speed: Float) {
        videoPlayer.playbackParameters = PlaybackParameters(speed)
    }

    /** Video segment under the playhead (step 8: speed/rotate/filter). */
    fun currentVideoSegment(positionMs: Long): RenderSegment? =
        plan?.layers
            ?.filter { it.type == TrackType.VIDEO && !it.hidden }
            ?.flatMap { it.segments }
            ?.firstOrNull { positionMs in it.startMs until it.endMs }

    /** Text/sticker segments visible at this position (step 8). */
    fun activeTexts(positionMs: Long): List<RenderSegment> =
        plan?.layers
            ?.filter {
                (it.type == TrackType.OVERLAY || it.type == TrackType.SUBTITLE) && !it.hidden
            }
            ?.flatMap { it.segments }
            ?.filter { it.text != null && positionMs in it.startMs until it.endMs }
            ?: emptyList()
}

@androidx.annotation.OptIn(UnstableApi::class)
class TransformerExportEngine(
    private val context: Context,
    private val resolveUri: (String) -> Uri?,
) {
    val capabilities = EngineCapabilities(
        maxVideoLayers = 1,
        supportsTextOverlay = false,
        supportsSeparateMusic = true,
        supportsPartialPreRender = true,
        maxExportWidthPx = 1920,
        maxExportHeightPx = 1080,
    )

    private var transformer: Transformer? = null
    private val progressHolder = ProgressHolder()

    fun start(
        plan: RenderPlan,
        settings: ExportSettings,
        outputFile: File,
        onCompleted: (File) -> Unit,
        onError: (String) -> Unit,
    ) {
        val sequences = mutableListOf<EditedMediaItemSequence>()

        val videoSegments = plan.layers
            .filter { it.type == TrackType.VIDEO && !it.hidden }
            .flatMap { it.segments }
            .sortedBy { it.startMs }
        if (videoSegments.isEmpty()) {
            onError("Project-এ কোনো video clip নেই")
            return
        }
        val videoItems = videoSegments.mapNotNull { segment ->
            val uri = resolveUri(segment.sourceId) ?: return@mapNotNull null
            val videoEffects = mutableListOf<androidx.media3.common.Effect>(
                Presentation.createForHeight(settings.heightPx),
            )
            if (segment.color.saturation != 0.0) {
                videoEffects += HslAdjustment.Builder()
                    .adjustSaturation((segment.color.saturation * 100.0).toFloat())
                    .build()
            }
            EditedMediaItem.Builder(clippedItem(uri, segment))
                .setEffects(Effects(emptyList(), videoEffects))
                .setSpeed(
                    object : SpeedProvider {
                        override fun getSpeed(timeUs: Long): Float =
                            segment.speed.toFloat()

                        override fun getNextSpeedChangeTimeUs(timeUs: Long): Long =
                            C.TIME_UNSET
                    },
                )
                .setRemoveAudio(false)
                .build()
        }
        if (videoItems.isEmpty()) {
            onError("Video ফাইল পাওয়া যাচ্ছে না")
            return
        }
        sequences += EditedMediaItemSequence.Builder(videoItems).build()

        val audioSegments = plan.layers
            .filter { (it.type == TrackType.MUSIC || it.type == TrackType.VOICE) && !it.muted }
            .flatMap { it.segments }
            .sortedBy { it.startMs }
        if (audioSegments.isNotEmpty()) {
            val audioItems = audioSegments.mapNotNull { segment ->
                val uri = resolveUri(segment.sourceId) ?: return@mapNotNull null
                EditedMediaItem.Builder(clippedItem(uri, segment))
                    .setRemoveVideo(true)
                    .build()
            }
            if (audioItems.isNotEmpty()) {
                sequences += EditedMediaItemSequence.Builder(audioItems).build()
            }
        }

        if (outputFile.exists()) outputFile.delete()
        val composition = Composition.Builder(sequences).build()
        transformer = Transformer.Builder(context)
            .addListener(
                object : Transformer.Listener {
                    override fun onCompleted(
                        composition: Composition,
                        exportResult: androidx.media3.transformer.ExportResult,
                    ) {
                        onCompleted(outputFile)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: androidx.media3.transformer.ExportResult,
                        exportException: ExportException,
                    ) {
                        onError(exportException.message ?: "Export ব্যর্থ হয়েছে")
                    }
                },
            )
            .build()
        transformer?.start(composition, outputFile.absolutePath)
    }

    fun progress(): ExportProgress? {
        val current = transformer ?: return null
        val state = current.getProgress(progressHolder)
        return if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
            ExportProgress(fraction = progressHolder.progress / 100.0, stage = "export")
        } else {
            null
        }
    }

    fun cancel() {
        transformer?.cancel()
        transformer = null
    }

    private fun clippedItem(uri: Uri, segment: RenderSegment): MediaItem {
        return MediaItem.Builder()
            .setUri(uri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(segment.sourceInMs)
                    .setEndPositionMs(segment.sourceOutMs)
                    .build(),
            )
            .build()
    }
}
