package com.aivideoeditor.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.VideoEncoderSettings
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.aivideoeditor.app.ui.AppSettings
import com.aivideoeditor.timeline.EngineCapabilities
import com.aivideoeditor.timeline.ExportProgress
import com.aivideoeditor.timeline.ExportSettings
import com.aivideoeditor.timeline.PreviewEngine
import com.aivideoeditor.timeline.RenderPlan
import com.aivideoeditor.timeline.Mg2
import com.aivideoeditor.timeline.MgEvaluator
import com.aivideoeditor.timeline.MgLottieLayer
import com.aivideoeditor.timeline.starPoints
import com.aivideoeditor.timeline.MgSceneJson
import com.aivideoeditor.timeline.MgShapeLayer
import com.aivideoeditor.timeline.MgTextLayer
import com.aivideoeditor.timeline.RenderSegment
import com.aivideoeditor.timeline.EffectMath
import com.aivideoeditor.timeline.EffectPresets
import com.aivideoeditor.timeline.TrackType
import com.aivideoeditor.timeline.TransitionMath
import com.aivideoeditor.timeline.TransitionPresets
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

    // Step 16: preview resolution cap (proxy-style) from settings,
    // so low-RAM phones decode a smaller stream and stay smooth.
    val videoPlayer: ExoPlayer = run {
        val cap = AppSettings.previewCapPx(context)
        val selector = DefaultTrackSelector(context).apply {
            setParameters(
                buildUponParameters().setMaxVideoSize(cap * 16 / 9, cap).build(),
            )
        }
        ExoPlayer.Builder(context).setTrackSelector(selector).build()
    }
    private val musicPlayer: ExoPlayer = ExoPlayer.Builder(context).build()
    private val voicePlayer: ExoPlayer = ExoPlayer.Builder(context).build()
    private var plan: RenderPlan? = null

    override val capabilities = EngineCapabilities(
        maxVideoLayers = 1,
        supportsTextOverlay = true,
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
    /** MG1 graphics segments visible at this position (step 13). */
    fun activeMgSegments(positionMs: Long): List<RenderSegment> =
        plan?.layers
            ?.filter { it.type == TrackType.OVERLAY && !it.hidden }
            ?.flatMap { it.segments }
            ?.filter { it.mgSceneJson != null && positionMs in it.startMs until it.endMs }
            ?: emptyList()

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
        supportsTextOverlay = true,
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
        timeOffsetMs: Long = 0L,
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
            timeOffsetMs = timeOffsetMs,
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
        // Step 15: MG animation is burned in stepped every 100 ms
        // (video split at those points, scene evaluated per piece),
        // so fade/slide/keyframe/shape/chart match preview closely.
        // Very long overlays use a larger step to cap piece count.
        val overlaySegments = plan.layers
            .filter {
                (it.type == TrackType.OVERLAY || it.type == TrackType.SUBTITLE) && !it.hidden
            }
            .flatMap { it.segments }
            .filter { it.mgSceneJson != null || !it.text.isNullOrBlank() }
            .sortedBy { it.startMs }
        val videoItems = mutableListOf<EditedMediaItem>()
        for (segment in videoSegments) {
            val uri = resolveUri(segment.sourceId) ?: continue
            val boundaries = sortedSetOf(segment.startMs, segment.endMs)
            for (overlay in overlaySegments) {
                if (overlay.startMs in segment.startMs + 1 until segment.endMs) {
                    boundaries += overlay.startMs
                }
                if (overlay.endMs in segment.startMs + 1 until segment.endMs) {
                    boundaries += overlay.endMs
                }
                if (overlay.mgSceneJson != null) {
                    val overlayMs = overlay.endMs - overlay.startMs
                    val stepMs = maxOf(100L, overlayMs / 600L)
                    var at = overlay.startMs + stepMs
                    while (at < overlay.endMs) {
                        if (at in segment.startMs + 1 until segment.endMs) {
                            boundaries += at
                        }
                        at += stepMs
                    }
                }
            }
            // Effects round: fast animated effects step every
            // 100 ms in export; slow motion (zoom/pan) steps in
            // ~24 pieces. Piece count stays capped.
            val fastTypes = setOf(
                EffectPresets.SHAKE, EffectPresets.GRAIN,
                EffectPresets.BOUNCE, EffectPresets.SPIN_SLOW,
                EffectPresets.FLASH, EffectPresets.FADE_IN,
                EffectPresets.FADE_OUT,
            )
            val slowTypes = setOf(
                EffectPresets.KEN_BURNS, EffectPresets.ZOOM_OUT,
                EffectPresets.PAN_LEFT, EffectPresets.PAN_RIGHT,
            )
            if (segment.effects.any { it.type in fastTypes }) {
                val segMs = segment.endMs - segment.startMs
                val stepMs = maxOf(100L, segMs / 300L)
                var at = segment.startMs + stepMs
                while (at < segment.endMs) {
                    boundaries += at
                    at += stepMs
                }
            } else if (segment.effects.any { it.type in slowTypes }) {
                val segMs = segment.endMs - segment.startMs
                val stepMs = maxOf(200L, segMs / 24L)
                var at = segment.startMs + stepMs
                while (at < segment.endMs) {
                    boundaries += at
                    at += stepMs
                }
            }
            // Step 14: split at transition steps (4) and Ken Burns
            // quarters so stepped export effects can change over time.
            val transition = segment.transitionIn
            if (transition != null) {
                for (step in 1..3) {
                    val at = segment.startMs + transition.durationMs * step / 4
                    if (at in segment.startMs + 1 until segment.endMs) boundaries += at
                }
                val endAt = segment.startMs + transition.durationMs
                if (endAt in segment.startMs + 1 until segment.endMs) boundaries += endAt
            }
            val points = boundaries.toList()
            for (index in 0 until points.size - 1) {
                val pieceStart = points[index]
                val pieceEnd = points[index + 1]
                if (pieceEnd <= pieceStart) continue
                val offsetMs = pieceStart - segment.startMs
                val pieceSourceIn = segment.sourceInMs + (offsetMs * segment.speed).toLong()
                val pieceSourceOut = segment.sourceInMs +
                    ((pieceEnd - segment.startMs) * segment.speed).toLong()
                if (pieceSourceOut <= pieceSourceIn) continue
                val piece = segment.copy(
                    sourceInMs = pieceSourceIn,
                    sourceOutMs = pieceSourceOut,
                    startMs = pieceStart,
                    endMs = pieceEnd,
                )
                val videoEffects = mutableListOf<androidx.media3.common.Effect>(
                    Presentation.createForWidthAndHeight(
                        settings.widthPx,
                        settings.heightPx,
                        Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP,
                    ),
                )
                // Colour look + colour-FX effects merged (same
                // deltas preview uses). Invert has no Media3
                // equivalent here, so it stays preview-only
                // (labelled honestly in the Effects panel).
                val pieceMidMs = (pieceStart + pieceEnd) / 2
                val effectState = EffectMath.stateAt(
                    segment.effects,
                    pieceMidMs - segment.startMs,
                    segment.endMs - segment.startMs,
                )
                val color = segment.color
                val saturation = (color.saturation + effectState.saturationDelta)
                    .coerceIn(-1.0, 1.0)
                val exposure = (color.exposure + effectState.brightnessDelta)
                    .coerceIn(-1.0, 1.0)
                val contrastValue = (color.contrast + effectState.contrastDelta)
                    .coerceIn(-1.0, 1.0)
                val temperature = (color.temperature + effectState.temperatureDelta)
                    .coerceIn(-1.0, 1.0)
                if (saturation != 0.0) {
                    videoEffects += HslAdjustment.Builder()
                        .adjustSaturation((saturation * 100.0).toFloat())
                        .build()
                }
                if (exposure != 0.0) {
                    videoEffects += Brightness((exposure * 0.25).toFloat())
                }
                if (contrastValue != 0.0) {
                    videoEffects += Contrast(contrastValue.toFloat())
                }
                if (temperature != 0.0) {
                    videoEffects += RgbAdjustment.Builder()
                        .setRedScale((1.0 + temperature * 0.12).toFloat())
                        .setBlueScale((1.0 - temperature * 0.12).toFloat())
                        .build()
                }
                val transitionState = TransitionMath.stateAt(
                    segment.transitionIn, pieceMidMs - segment.startMs,
                )
                // Shake export approximation: stepped scale pulse
                // (true offset needs a translation effect).
                val shakePulse = if (segment.effects.any {
                        it.type == EffectPresets.SHAKE
                    }
                ) {
                    1.0 + kotlin.math.abs(effectState.offsetXFraction) * 1.5
                } else {
                    1.0
                }
                // Pan/bounce have no translation effect in this
                // pipeline; their scale bump still applies and the
                // offset is preview-only (honest note in panel).
                val totalScale = effectState.scale * transitionState.scale * shakePulse
                if (totalScale != 1.0 || effectState.rotationDeg != 0.0) {
                    videoEffects += ScaleAndRotateTransformation.Builder()
                        .setScale(totalScale.toFloat(), totalScale.toFloat())
                        .setRotationDegrees(effectState.rotationDeg.toFloat())
                        .build()
                }
                val activeOverlays = overlaySegments.filter {
                    pieceStart >= it.startMs && pieceStart < it.endMs
                }
                val needsStepOverlay = transitionState.blackAlpha > 0.01 ||
                    transitionState.coverLeftFraction > 0.01 ||
                    effectState.vignetteStrength > 0.01 ||
                    effectState.grainAmount > 0.01 ||
                    effectState.letterboxFraction > 0.005 ||
                    effectState.borderStrength > 0.01 ||
                    effectState.flashAlpha > 0.01 ||
                    effectState.blackAlpha > 0.01 ||
                    effectState.glowAmount > 0.01 ||
                    effectState.blurAmount > 0.01 ||
                    segment.transitionIn?.type == TransitionPresets.SLIDE &&
                    pieceStart < segment.startMs + (segment.transitionIn?.durationMs ?: 0L)
                if (activeOverlays.isNotEmpty() || needsStepOverlay) {
                    val bitmap = drawOverlayBitmap(
                        activeOverlays,
                        settings.widthPx.coerceAtLeast(2),
                        settings.heightPx.coerceAtLeast(2),
                        atMs = pieceMidMs,
                    )
                    if (needsStepOverlay) {
                        drawStepOverlay(bitmap, segment, pieceMidMs)
                    }
                    videoEffects += OverlayEffect(
                        listOf(BitmapOverlay.createStaticBitmapOverlay(bitmap)),
                    )
                }
                videoItems += EditedMediaItem.Builder(clippedItem(uri, piece))
                    .setEffects(
                        Effects(
                            listOf(
                                audioProcessorFor(
                                    plan, segment, isMusic = false,
                                    timeOffsetMs = offsetMs,
                                ),
                            ),
                            videoEffects,
                        ),
                    )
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
        val transformerBuilder = Transformer.Builder(context)
        // Step 16: export quality choice becomes a requested
        // video bitrate (verified Media3 API, 2026-12-28).
        settings.videoBitrateBps?.let { bitrate ->
            transformerBuilder.setEncoderFactory(
                DefaultEncoderFactory.Builder(context)
                    .setRequestedVideoEncoderSettings(
                        VideoEncoderSettings.Builder().setBitrate(bitrate).build(),
                    )
                    .build(),
            )
        }
        transformer = transformerBuilder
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

    /**
     * Step 14 stepped transition/vignette overlay for one export
     * piece: black fade/dip alpha, wipe/slide cover from the left,
     * vignette radial darkening. Shake/grain are preview-only.
     */
    private fun drawStepOverlay(bitmap: Bitmap, segment: RenderSegment, pieceMidMs: Long) {
        val canvas = Canvas(bitmap)
        val paint = Paint()
        val transitionState = TransitionMath.stateAt(
            segment.transitionIn, pieceMidMs - segment.startMs,
        )
        val effectState = EffectMath.stateAt(
            segment.effects,
            pieceMidMs - segment.startMs,
            segment.endMs - segment.startMs,
        )
        if (transitionState.blackAlpha > 0.01) {
            paint.color = android.graphics.Color.argb(
                (transitionState.blackAlpha * 255).toInt().coerceIn(0, 255), 0, 0, 0,
            )
            canvas.drawRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), paint)
        }
        val cover = when {
            transitionState.coverLeftFraction > 0.01 -> transitionState.coverLeftFraction
            segment.transitionIn?.type == TransitionPresets.SLIDE ->
                transitionState.offsetXFraction
            else -> 0.0
        }
        if (cover > 0.01) {
            paint.color = android.graphics.Color.BLACK
            canvas.drawRect(
                0f, 0f, (bitmap.width * cover).toFloat(), bitmap.height.toFloat(), paint,
            )
        }
        if (effectState.vignetteStrength > 0.01) {
            val radius = maxOf(bitmap.width, bitmap.height) * 0.75f
            paint.shader = android.graphics.RadialGradient(
                bitmap.width / 2f, bitmap.height / 2f, radius,
                intArrayOf(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.argb(
                        (effectState.vignetteStrength * 190).toInt().coerceIn(0, 255),
                        0, 0, 0,
                    ),
                ),
                floatArrayOf(0.55f, 1f),
                android.graphics.Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), paint)
            paint.shader = null
        }
        // Effects round overlays (same shapes as preview).
        if (effectState.blackAlpha > 0.01) {
            paint.shader = null
            paint.color = android.graphics.Color.argb(
                (effectState.blackAlpha * 255).toInt().coerceIn(0, 255), 0, 0, 0,
            )
            canvas.drawRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), paint)
        }
        if (effectState.glowAmount > 0.01) {
            val radius = maxOf(bitmap.width, bitmap.height) * 0.75f
            paint.shader = android.graphics.RadialGradient(
                bitmap.width / 2f, bitmap.height / 2f, radius,
                intArrayOf(
                    android.graphics.Color.argb(
                        (effectState.glowAmount * 90).toInt().coerceIn(0, 255),
                        255, 255, 255,
                    ),
                    android.graphics.Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 1f),
                android.graphics.Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), paint)
            paint.shader = null
        }
        if (effectState.blurAmount > 0.01) {
            // Honest approximation: soft white veil, not real blur.
            paint.color = android.graphics.Color.argb(
                (effectState.blurAmount * 41).toInt().coerceIn(0, 255), 255, 255, 255,
            )
            canvas.drawRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), paint)
        }
        if (effectState.letterboxFraction > 0.005) {
            paint.color = android.graphics.Color.BLACK
            val bar = (bitmap.height * effectState.letterboxFraction).toFloat()
            canvas.drawRect(0f, 0f, bitmap.width.toFloat(), bar, paint)
            canvas.drawRect(
                0f, bitmap.height - bar, bitmap.width.toFloat(),
                bitmap.height.toFloat(), paint,
            )
        }
        if (effectState.borderStrength > 0.01) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = (bitmap.height * 0.01f *
                (0.5f + effectState.borderStrength.toFloat())).coerceAtLeast(2f)
            paint.color = android.graphics.Color.argb(
                ((0.35 + effectState.borderStrength * 0.65) * 255).toInt()
                    .coerceIn(0, 255),
                255, 255, 255,
            )
            val inset = paint.strokeWidth / 2f
            canvas.drawRect(
                inset, inset, bitmap.width - inset, bitmap.height - inset, paint,
            )
            paint.style = Paint.Style.FILL
        }
        if (effectState.flashAlpha > 0.01) {
            paint.color = android.graphics.Color.argb(
                (effectState.flashAlpha * 255).toInt().coerceIn(0, 255), 255, 255, 255,
            )
            canvas.drawRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), paint)
        }
        if (effectState.grainAmount > 0.01) {
            // Deterministic stepped film grain (seeded by piece time).
            val random = kotlin.random.Random(pieceMidMs / 100L)
            val dots = (effectState.grainAmount * 900).toInt()
            repeat(dots) {
                val shade = random.nextInt(256)
                paint.color = android.graphics.Color.argb(
                    (effectState.grainAmount * 90).toInt().coerceIn(0, 255),
                    shade, shade, shade,
                )
                canvas.drawRect(
                    random.nextFloat() * bitmap.width,
                    random.nextFloat() * bitmap.height,
                    random.nextFloat() * bitmap.width + 2f,
                    random.nextFloat() * bitmap.height + 2f,
                    paint,
                )
            }
        }
    }

    /**
     * Draws active MG scenes evaluated at [atMs] (step 15 stepped
     * animation, 100 ms pieces) and plain text/sticker/subtitle
     * segments onto one transparent full-frame bitmap.
     */
    private fun drawOverlayBitmap(
        overlays: List<RenderSegment>,
        widthPx: Int,
        heightPx: Int,
        atMs: Long = 0L,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        for (segment in overlays) {
            val decoded = MgSceneJson.decode(segment.mgSceneJson)
            if (decoded == null) {
                // Plain text / sticker / subtitle: bottom-center pill.
                val text = segment.text ?: continue
                paint.textSize = heightPx * 0.045f
                paint.textAlign = Paint.Align.CENTER
                val textWidth = paint.measureText(text)
                val cx = widthPx / 2f
                val cy = heightPx * 0.88f
                paint.color = 0x8C000000.toInt()
                canvas.drawRoundRect(
                    RectF(
                        cx - textWidth / 2 - 24f, cy - paint.textSize,
                        cx + textWidth / 2 + 24f, cy + paint.textSize * 0.45f,
                    ),
                    18f, 18f, paint,
                )
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawText(text, cx, cy, paint)
                continue
            }
            val (scene, _) = decoded
            val localMs = (atMs - segment.startMs).coerceIn(0L, scene.durationMs)
            val states = MgEvaluator.evaluate(scene, localMs)
            val (camScale, camX, camY) = Mg2.cameraAt(scene, localMs)
            canvas.save()
            if (scene.maskKind == "circle") {
                val path = android.graphics.Path()
                path.addOval(
                    RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()),
                    android.graphics.Path.Direction.CW,
                )
                canvas.clipPath(path)
            } else if (scene.maskKind == "rect") {
                val path = android.graphics.Path()
                path.addRoundRect(
                    RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()),
                    48f, 48f, android.graphics.Path.Direction.CW,
                )
                canvas.clipPath(path)
            }
            canvas.translate((camX * widthPx).toFloat(), (camY * heightPx).toFloat())
            canvas.scale(
                camScale.toFloat(), camScale.toFloat(),
                widthPx / 2f, heightPx / 2f,
            )
            for (state in states) {
                if (state.opacity <= 0.01) continue
                when (val layer = state.layer) {
                    is MgShapeLayer -> {
                        paint.color = layer.colorArgb.toInt()
                        paint.alpha = (state.opacity * 255).toInt().coerceIn(0, 255)
                        val w = (layer.widthFraction * widthPx * state.scale).toFloat()
                        val h = (layer.heightFraction * heightPx * state.scale *
                            state.grow).toFloat()
                        val left = ((layer.xFraction + state.offsetXFraction) *
                            widthPx).toFloat()
                        val top = ((layer.yFraction + state.offsetYFraction) *
                            heightPx).toFloat() +
                            (layer.heightFraction * heightPx * (1.0 - state.grow)).toFloat()
                        canvas.save()
                        canvas.rotate(
                            state.rotationDegrees.toFloat(),
                            left + w / 2, top + h / 2,
                        )
                        when (layer.shape) {
                            "circle" -> canvas.drawOval(
                                RectF(left, top, left + w, top + h), paint,
                            )
                            "line" -> canvas.drawRect(
                                left, top + h * 0.4f, left + w, top + h * 0.6f, paint,
                            )
                            "triangle" -> {
                                val path = android.graphics.Path()
                                path.moveTo(left + w / 2, top)
                                path.lineTo(left + w, top + h)
                                path.lineTo(left, top + h)
                                path.close()
                                canvas.drawPath(path, paint)
                            }
                            "star" -> {
                                val path = android.graphics.Path()
                                starPoints().forEachIndexed { index, point ->
                                    val px = left + (point.first * w).toFloat()
                                    val py = top + (point.second * h).toFloat()
                                    if (index == 0) {
                                        path.moveTo(px, py)
                                    } else {
                                        path.lineTo(px, py)
                                    }
                                }
                                path.close()
                                canvas.drawPath(path, paint)
                            }
                            else -> canvas.drawRoundRect(
                                RectF(left, top, left + w, top + h),
                                (h * layer.cornerFraction).toFloat(),
                                (h * layer.cornerFraction).toFloat(),
                                paint,
                            )
                        }
                        canvas.restore()
                        paint.alpha = 255
                    }
                    is MgLottieLayer -> {
                        // Honest placeholder, same as preview.
                        paint.textSize = heightPx * 0.035f
                        paint.textAlign = Paint.Align.LEFT
                        paint.color = 0x73000000
                        paint.alpha = (state.opacity * 255).toInt().coerceIn(0, 255)
                        val left = (layer.xFraction * widthPx).toFloat()
                        val top = (layer.yFraction * heightPx).toFloat()
                        canvas.drawRoundRect(
                            RectF(
                                left, top,
                                left + (layer.widthFraction * widthPx).toFloat(),
                                top + (layer.heightFraction * heightPx).toFloat(),
                            ),
                            24f, 24f, paint,
                        )
                        paint.color = 0xFFFFFFFF.toInt()
                        canvas.drawText(
                            "Lottie: ${layer.sourceId} (render হয় না)",
                            left + 16f, top + paint.textSize + 16f, paint,
                        )
                        paint.alpha = 255
                    }
                    is MgTextLayer -> {
                        paint.textSize = (heightPx * layer.sizeFraction).toFloat()
                        val centered = layer.anchorXFraction > 0.3
                        paint.textAlign =
                            if (centered) Paint.Align.CENTER else Paint.Align.LEFT
                        val x = ((layer.anchorXFraction + state.offsetXFraction) * widthPx)
                            .toFloat()
                        val y = ((layer.anchorYFraction + state.offsetYFraction) * heightPx)
                            .toFloat() + paint.textSize / 3
                        val textWidth = paint.measureText(layer.text)
                        val left = if (centered) x - textWidth / 2 else x
                        paint.color = 0x59000000
                        paint.alpha = (state.opacity * 0.35 * 255).toInt().coerceIn(0, 255)
                        canvas.drawRoundRect(
                            RectF(
                                left - 20f, y - paint.textSize,
                                left + textWidth + 20f, y + paint.textSize * 0.45f,
                            ),
                            16f, 16f, paint,
                        )
                        paint.color = layer.colorArgb.toInt()
                        paint.alpha = (state.opacity * 255).toInt().coerceIn(0, 255)
                        canvas.save()
                        canvas.rotate(state.rotationDegrees.toFloat(), x, y)
                        canvas.scale(
                            state.scale.toFloat(), state.scale.toFloat(), x, y,
                        )
                        canvas.drawText(layer.text, x, y, paint)
                        canvas.restore()
                        paint.alpha = 255
                    }
                    else -> Unit
                }
            }
            canvas.restore()
        }
        return bitmap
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
    /** Step 13: piece offset inside the original segment (overlay splits). */
    private val timeOffsetMs: Long = 0L,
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
            val timeMs = timeOffsetMs +
                if (sampleRate > 0) framesProcessed * 1000L / sampleRate else 0L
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
