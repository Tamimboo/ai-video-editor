package com.aivideoeditor.timeline

/**
 * Step 3 contracts. These types are the agreement between the timeline
 * engine (step 4), preview/export (step 6), the UI (step 7+) and the
 * AI agent (step 11). Change them only after telling Tamim first.
 *
 * All times are milliseconds on the project timeline unless a name
 * says otherwise (sourceInMs/sourceOutMs are inside the source file).
 */

const val PROJECT_FORMAT_VERSION: Int = 1

enum class TrackType { VIDEO, OVERLAY, VOICE, MUSIC, SUBTITLE, EFFECT }

enum class CreatedBy { USER, AI, IMPORT }

data class Project(
    val id: String,
    val name: String,
    val version: Int = PROJECT_FORMAT_VERSION,
    val widthPx: Int = 1920,
    val heightPx: Int = 1080,
    val frameRate: Double = 30.0,
    val tracks: List<Track> = emptyList(),
    /** Step 13 additive: chosen Style Pack id (e.g. youtube-v1). */
    val stylePackId: String? = null,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
) {
    val durationMs: Long
        get() = tracks.flatMap { it.clips }.maxOfOrNull { it.endMs } ?: 0L

    fun clipById(clipId: String): Clip? =
        tracks.asSequence().flatMap { it.clips.asSequence() }.firstOrNull { it.id == clipId }

    fun trackOf(clipId: String): Track? =
        tracks.firstOrNull { track -> track.clips.any { it.id == clipId } }
}

data class Track(
    val id: String,
    val type: TrackType,
    val name: String = "",
    val clips: List<Clip> = emptyList(),
    val muted: Boolean = false,
    val hidden: Boolean = false,
    val locked: Boolean = false,
)

data class Clip(
    val id: String,
    /** Media source id (a file the user imported); never a raw path in JSON. */
    val sourceId: String,
    val sourceInMs: Long,
    val sourceOutMs: Long,
    /** Position on the project timeline. */
    val startMs: Long,
    val speed: Double = 1.0,
    val createdBy: CreatedBy = CreatedBy.USER,
    /** User-edited clips stay locked: AI must not change them without permission. */
    val locked: Boolean = false,
    val transform: Transform = Transform(),
    val audio: AudioSettings = AudioSettings(),
    val color: ColorSettings = ColorSettings(),
    val effects: List<Effect> = emptyList(),
    val transitionIn: Transition? = null,
    val text: String? = null,
    val captionWords: List<CaptionWord> = emptyList(),
    val motionGraphicsSceneId: String? = null,
    /** Step 13 additive: MG1 scene JSON (MgSceneJson) on overlay clips. */
    val mgSceneJson: String? = null,
) {
    init {
        require(sourceOutMs > sourceInMs) { "clip $id: sourceOutMs must be after sourceInMs" }
        require(startMs >= 0L) { "clip $id: startMs must not be negative" }
        require(speed > 0.0) { "clip $id: speed must be positive" }
    }

    val sourceDurationMs: Long get() = sourceOutMs - sourceInMs
    val durationMs: Long get() = (sourceDurationMs / speed).toLong()
    val endMs: Long get() = startMs + durationMs
}

data class Transform(
    val scale: Double = 1.0,
    val offsetXFraction: Double = 0.0,
    val offsetYFraction: Double = 0.0,
    val rotationDegrees: Double = 0.0,
    val opacity: Double = 1.0,
    val cropLeftFraction: Double = 0.0,
    val cropTopFraction: Double = 0.0,
    val cropRightFraction: Double = 0.0,
    val cropBottomFraction: Double = 0.0,
)

data class AudioSettings(
    val volume: Double = 1.0,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val duckUnderVoice: Boolean = false,
)

data class ColorSettings(
    val lookId: String? = null,
    val exposure: Double = 0.0,
    val contrast: Double = 0.0,
    val saturation: Double = 0.0,
    val temperature: Double = 0.0,
)

data class Effect(
    val id: String,
    val type: String,
    val params: Map<String, String> = emptyMap(),
)

data class Transition(
    val type: String,
    val durationMs: Long,
    val params: Map<String, String> = emptyMap(),
)

data class CaptionWord(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val confidence: Double? = null,
)
