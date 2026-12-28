package com.aivideoeditor.timeline

/**
 * One command set shared by the user (manual mode) and the AI agent.
 * The AI never edits video files; it only proposes these commands.
 * Code validates every command before applying it (step 4 engine,
 * step 11 agent). An invalid command must never be applied.
 */
sealed interface TimelineCommand {
    val actor: CreatedBy
    val reason: String?
    val confidence: Double?
}

data class CutRange(
    val trackId: String,
    val fromMs: Long,
    val toMs: Long,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

data class SplitClip(
    val clipId: String,
    val atMs: Long,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

data class MoveClip(
    val clipId: String,
    val toTrackId: String,
    val toStartMs: Long,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

data class TrimClip(
    val clipId: String,
    val newSourceInMs: Long,
    val newSourceOutMs: Long,
    val newStartMs: Long,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

data class DeleteClip(
    val clipId: String,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

data class AddClip(
    val trackId: String,
    val clip: Clip,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

data class SetSpeed(
    val clipId: String,
    val speed: Double,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

data class AddTransition(
    val clipId: String,
    val transition: Transition,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

data class AddMusic(
    val trackId: String,
    val clip: Clip,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

data class AddCaptions(
    val trackId: String,
    val captionClips: List<Clip>,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

data class ApplyLook(
    val clipId: String?,
    val color: ColorSettings,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

/** Added in step 8 (additive contract change, noted in docs/PROGRESS.md):
 * crop/rotate/scale need a validated command; Transform fields already
 * existed in the step 3 model. */
data class SetTransform(
    val clipId: String,
    val transform: Transform,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

/** Added in step 9 (additive contract change, noted in docs/PROGRESS.md):
 * volume/fade/ducking need a validated command; AudioSettings fields
 * already existed in the step 3 model. */
data class SetAudio(
    val clipId: String,
    val audio: AudioSettings,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

/** Added in step 10 (additive contract change, noted in docs/PROGRESS.md):
 * subtitle text correction needs a validated command; Clip.text
 * already existed in the step 3 model. */
data class SetCaptionText(
    val clipId: String,
    val text: String,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

/** Added in step 13 (additive): set/replace an MG1 scene on a clip. */
data class SetMgScene(
    val clipId: String,
    val mgSceneJson: String?,
    val text: String?,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

/** Added in step 13 (additive): choose the project Style Pack. */
data class SetStylePack(
    val stylePackId: String,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

/** Added in step 14 (additive): replace a clip's effect presets. */
data class SetEffects(
    val clipId: String,
    val effects: List<Effect>,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

data class SetLocked(
    val clipId: String,
    val locked: Boolean,
    override val actor: CreatedBy,
    override val reason: String? = null,
    override val confidence: Double? = null,
) : TimelineCommand

enum class ValidationErrorCode {
    CLIP_NOT_FOUND,
    TRACK_NOT_FOUND,
    INVALID_TIME_RANGE,
    OVERLAP,
    CLIP_LOCKED,
    TRACK_LOCKED,
    TRACK_TYPE_MISMATCH,
    INVALID_SPEED,
    DUPLICATE_CLIP_ID,
    LOW_CONFIDENCE_NEEDS_USER,
}

data class ValidationError(
    val code: ValidationErrorCode,
    val message: String,
    val clipId: String? = null,
)

sealed interface CommandResult {
    data class Applied(
        val project: Project,
        val events: List<TimelineEvent>,
    ) : CommandResult

    data class Rejected(
        val errors: List<ValidationError>,
    ) : CommandResult
}

/**
 * Implemented by the timeline engine in step 4.
 * One AI round is one [roundId]: undo must revert the whole round
 * in one action, or single commands separately.
 */
interface TimelineEngine {
    fun validate(project: Project, command: TimelineCommand): List<ValidationError>
    fun apply(project: Project, command: TimelineCommand, roundId: String?): CommandResult
    fun applyRound(project: Project, commands: List<TimelineCommand>, roundId: String): CommandResult
    fun undo(project: Project): Project?
    fun redo(project: Project): Project?
}
