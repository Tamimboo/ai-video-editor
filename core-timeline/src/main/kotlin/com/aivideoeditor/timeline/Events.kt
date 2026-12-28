package com.aivideoeditor.timeline

/** Every change emits an event so AI editing is visible in preview. */
enum class ChangeStatus { PROPOSED, APPLIED, REJECTED, UNDONE, CANCELLED }

enum class TimelineEventType {
    CLIP_ADDED,
    CLIP_REMOVED,
    CLIP_MOVED,
    CLIP_TRIMMED,
    CLIP_SPLIT,
    RANGE_CUT,
    SPEED_CHANGED,
    TRANSITION_ADDED,
    MUSIC_ADDED,
    CAPTIONS_ADDED,
    LOOK_APPLIED,
    LOCK_CHANGED,
    TRANSFORM_CHANGED,
    AUDIO_CHANGED,
    CAPTION_EDITED,
    MG_CHANGED,
    STYLE_PACK_CHANGED,
    EFFECT_CHANGED,
    ROUND_STARTED,
    ROUND_FINISHED,
}

data class TimelineEvent(
    val id: String,
    val type: TimelineEventType,
    val clipId: String?,
    val trackId: String?,
    val before: Clip?,
    val after: Clip?,
    val actor: CreatedBy,
    val reason: String?,
    val confidence: Double?,
    val status: ChangeStatus,
    val roundId: String?,
    val atEpochMs: Long,
)

/** How visible AI editing is shown to the user (step 12 UI). */
enum class AiVisibilityMode { STEP_BY_STEP, AUTOMATIC, DIRECT_RESULT }
