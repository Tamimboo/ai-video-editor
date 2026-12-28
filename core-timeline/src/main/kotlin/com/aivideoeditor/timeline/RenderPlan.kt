package com.aivideoeditor.timeline

/**
 * The timeline engine produces an engine-neutral RenderPlan.
 * Preview and export consume the same plan, so what the user sees
 * is what gets exported. Neither engine reads Project directly.
 */
data class RenderPlan(
    val projectId: String,
    val projectVersion: Int,
    val widthPx: Int,
    val heightPx: Int,
    val frameRate: Double,
    val durationMs: Long,
    val layers: List<RenderLayer>,
    /** Step 13 additive. */
    val stylePackId: String? = null,
)

data class RenderLayer(
    val trackId: String,
    val type: TrackType,
    /** Lower zIndex draws first (video), higher draws on top (subtitle). */
    val zIndex: Int,
    val segments: List<RenderSegment>,
    val muted: Boolean = false,
    val hidden: Boolean = false,
)

data class RenderSegment(
    val clipId: String,
    val sourceId: String,
    val sourceInMs: Long,
    val sourceOutMs: Long,
    val startMs: Long,
    val endMs: Long,
    val speed: Double = 1.0,
    val transform: Transform = Transform(),
    val audio: AudioSettings = AudioSettings(),
    val color: ColorSettings = ColorSettings(),
    val effects: List<Effect> = emptyList(),
    val transitionIn: Transition? = null,
    val text: String? = null,
    val captionWords: List<CaptionWord> = emptyList(),
    val motionGraphicsSceneId: String? = null,
    /** Step 13 additive: MG1 scene JSON for preview/export overlay. */
    val mgSceneJson: String? = null,
)

data class EngineCapabilities(
    val maxVideoLayers: Int,
    val supportsTextOverlay: Boolean,
    val supportsSeparateMusic: Boolean,
    val supportsPartialPreRender: Boolean,
    val maxExportWidthPx: Int,
    val maxExportHeightPx: Int,
)

/**
 * The app knows only this interface. Step 2 phone test proved the
 * ExoPlayer playlist path (B) and Transformer pre-render path (C)
 * on the Oppo A95; CompositionPlayer (A) stays behind a flag later.
 */
interface PreviewEngine {
    val capabilities: EngineCapabilities
    fun load(plan: RenderPlan)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun update(plan: RenderPlan)
    fun release()
}

data class ExportSettings(
    val widthPx: Int = 1920,
    val heightPx: Int = 1080,
    val frameRate: Double = 30.0,
    val videoBitrateBps: Int? = null,
    val audioBitrateBps: Int = 192_000,
)

data class ExportProgress(
    val fraction: Double,
    val stage: String,
)

sealed interface ExportResult {
    data class Success(val outputId: String, val durationMs: Long) : ExportResult
    data class Failure(val message: String) : ExportResult
    data object Cancelled : ExportResult
}

/** Main export path is Media3 Transformer (proved 720p/1080p in step 2). */
interface ExportEngine {
    val capabilities: EngineCapabilities
    suspend fun export(
        plan: RenderPlan,
        settings: ExportSettings,
        outputId: String,
        onProgress: (ExportProgress) -> Unit,
    ): ExportResult

    fun cancel()
}
