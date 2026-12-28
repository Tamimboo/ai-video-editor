package com.aivideoeditor.app.engine

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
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
import java.nio.ByteBuffer

/** Music level while speech is present (step 9 ducking). */
const val DUCK_FACTOR: Double = 0.25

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
    private val voicePlayer: ExoPlayer = ExoPlayer.Builder(context).build()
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

        loadAudioPlayer(musicPlayer, plan, TrackType.MUSIC)
        loadAudioPlayer(voicePlayer, plan, TrackType.VOICE)
        applyVolumes(0L)
    }

    private fun loadAudioPlayer(player: ExoPlayer, plan: RenderPlan, type: TrackType) {
        val segments = plan.layers
            .filter { it.type == type && !it.muted }
            .flatMap { it.segments }
            .sortedBy { it.startMs }
        val items = segments.mapNotNull { segment ->
            resolveUri(segment.sourceId)?.let { uri -> clippedItem(uri, segment) }
        }
        if (items.isNotEmpty()) {
            player.setMediaItems(items)
            player.prepare()
        } else {
            player.clearMediaItems()
        }
    }

    private fun segmentsOf(type: TrackType): List<RenderSegment> =
        plan?.layers
            ?.filter { it.type == type && !it.muted && !it.hidden }
            ?.flatMap { it.segments }
            ?.sortedBy { it.startMs }
            ?: emptyList()

    private fun segmentAt(type: TrackType, positionMs: Long): RenderSegment? =
        segmentsOf(type).firstOrNull { positionMs in it.startMs until it.endMs }

    /** Fade envelope 0..1 at a timeline position inside a segment. */
    private fun fadeFactor(segment: RenderSegment, positionMs: Long): Double {
        val intoMs = positionMs - segment.startMs
        val remainingMs = segment.endMs - positionMs
        var factor = 1.0
        if (segment.audio.fadeInMs > 0L && intoMs < segment.audio.fadeInMs) {
            factor = minOf(factor, intoMs.toDouble() / segment.audio.fadeInMs)
        }
        if (segment.audio.fadeOutMs > 0L && remainingMs < segment.audio.fadeOutMs) {
            factor = minOf(factor, remainingMs.toDouble() / segment.audio.fadeOutMs)
        }
        return factor.coerceIn(0.0, 1.0)
    }

    /**
     * Step 9 preview volumes: clip volume + fades for video/music/voice,
     * and music ducking (to 25%) while voice-over or video speech is
     * present, when the music clip has duckUnderVoice on. ExoPlayer
     * volume caps at 1.0, so >100% boost is export-only.
     */
    fun applyVolumes(positionMs: Long) {
        val video = segmentAt(TrackType.VIDEO, positionMs)
        videoPlayer.volume = if (video != null) {
            (video.audio.volume * fadeFactor(video, positionMs)).toFloat().coerceIn(0f, 1f)
        } else {
            1f
        }
        val voice = segmentAt(TrackType.VOICE, positionMs)
        voicePlayer.volume = if (voice != null) {
            (voice.audio.volume * fadeFactor(voice, positionMs)).toFloat().coerceIn(0f, 1f)
        } else {
            1f
        }
        val music = segmentAt(TrackType.MUSIC, positionMs)
        musicPlayer.volume = if (music != null) {
            val duck = if (music.audio.duckUnderVoice && (voice != null || video != null)) {
                DUCK_FACTOR
            } else {
                1.0
            }
            (music.audio.volume * fadeFactor(music, positionMs) * duck)
                .toFloat().coerceIn(0f, 1f)
        } else {
            1f
        }
    }

    override fun play() {
        applyVolumes(currentPositionMs())
        videoPlayer.play()
        musicPlayer.play()
        voicePlayer.play()
    }

    override fun pause() {
        videoPlayer.pause()
        musicPlayer.pause()
        voicePlayer.pause()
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
        seekAudioPlayer(musicPlayer, TrackType.MUSIC, positionMs)
        seekAudioPlayer(voicePlayer, TrackType.VOICE, positionMs)
        applyVolumes(positionMs)
    }

    private fun seekAudioPlayer(player: ExoPlayer, type: TrackType, positionMs: Long) {
        val segments = segmentsOf(type)
        for ((index, segment) in segments.withIndex()) {
            if (positionMs in segment.startMs until segment.endMs) {
                player.seekTo(index, positionMs - segment.startMs)
                return
            }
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
        voicePlayer.release()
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

    /** Step 9 export gain/fade/duck processor for one segment. */
    private fun audioProcessorFor(
        plan: RenderPlan,
        segment: RenderSegment,
        isMusic: Boolean,
    ): GainFadeAudioProcessor {
        val duckRanges = if (isMusic && segment.audio.duckUnderVoice) {
            plan.layers
                .filter { (it.type == TrackType.VOICE || it.type == TrackType.VIDEO) && !it.muted }
                .flatMap { it.segments }
                .mapNotNull { other ->
                    val from = maxOf(other.startMs, segment.startMs) - segment.startMs
                    val to = minOf(other.endMs, segment.endMs) - segment.startMs
                    if (to > from) from to to else null
                }
        } else {
            emptyList()
        }
        return GainFadeAudioProcessor(
            volume = segment.audio.volume,
            fadeInMs = segment.audio.fadeInMs,
            fadeOutMs = segment.audio.fadeOutMs,
            durationMs = segment.endMs - segment.startMs,
            duckRangesMs = duckRanges,
        )
    }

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
                .setEffects(Effects(listOf(audioProcessorFor(plan, segment, isMusic = false)), videoEffects))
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

        // Music and voice as separate sequences so each keeps its own
        // volume/fade/ducking processor (step 9).
        for (type in listOf(TrackType.MUSIC, TrackType.VOICE)) {
            val segments = plan.layers
                .filter { it.type == type && !it.muted }
                .flatMap { it.segments }
                .sortedBy { it.startMs }
            if (segments.isEmpty()) continue
            val items = segments.mapNotNull { segment ->
                val uri = resolveUri(segment.sourceId) ?: return@mapNotNull null
                EditedMediaItem.Builder(clippedItem(uri, segment))
                    .setEffects(
                        Effects(
                            listOf(
                                audioProcessorFor(
                                    plan,
                                    segment,
                                    isMusic = type == TrackType.MUSIC,
                                ),
                            ),
                            emptyList(),
                        ),
                    )
                    .setRemoveVideo(true)
                    .build()
            }
            if (items.isNotEmpty()) {
                sequences += EditedMediaItemSequence.Builder(items).build()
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

/**
 * Step 9 export audio processor: per-clip volume (0-150%), fade in/out
 * envelope and music ducking windows, applied to decoded PCM.
 * Handles 16-bit and float PCM; other encodings are declined
 * (NOT_SET) so Media3 bypasses this processor for them.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class GainFadeAudioProcessor(
    private val volume: Double,
    private val fadeInMs: Long,
    private val fadeOutMs: Long,
    private val durationMs: Long,
    private val duckRangesMs: List<Pair<Long, Long>> = emptyList(),
) : BaseAudioProcessor() {

    private var sampleRate: Int = 0
    private var channelCount: Int = 0
    private var encoding: Int = C.ENCODING_PCM_16BIT
    private var framesProcessed: Long = 0L

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat,
    ): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        encoding = inputAudioFormat.encoding
        framesProcessed = 0L
        return inputAudioFormat
    }

    override fun onFlush() {
        framesProcessed = 0L
    }

    private fun gainAt(timeMs: Long): Double {
        var gain = volume
        if (fadeInMs > 0L && timeMs < fadeInMs) {
            gain *= timeMs.toDouble() / fadeInMs
        }
        val remainingMs = durationMs - timeMs
        if (fadeOutMs > 0L && remainingMs < fadeOutMs) {
            gain *= (remainingMs.toDouble() / fadeOutMs).coerceAtLeast(0.0)
        }
        if (duckRangesMs.any { timeMs in it.first until it.second }) {
            gain *= DUCK_FACTOR
        }
        return gain
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val output = replaceOutputBuffer(remaining)
        val bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frameSize = channelCount.coerceAtLeast(1) * bytesPerSample
        while (inputBuffer.remaining() >= frameSize) {
            val timeMs = if (sampleRate > 0) framesProcessed * 1000L / sampleRate else 0L
            val gain = gainAt(timeMs)
            repeat(channelCount.coerceAtLeast(1)) {
                if (encoding == C.ENCODING_PCM_FLOAT) {
                    val sample = inputBuffer.float
                    output.putFloat((sample * gain).toFloat().coerceIn(-1f, 1f))
                } else {
                    val sample = inputBuffer.short
                    val scaled = (sample * gain).toInt().coerceIn(-32768, 32767)
                    output.putShort(scaled.toShort())
                }
            }
            framesProcessed++
        }
        while (inputBuffer.hasRemaining()) {
            output.put(inputBuffer.get())
        }
        output.flip()
    }
}
