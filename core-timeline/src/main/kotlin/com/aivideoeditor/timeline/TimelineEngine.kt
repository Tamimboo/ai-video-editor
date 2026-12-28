package com.aivideoeditor.timeline

/**
 * Step 4 timeline engine. Pure Kotlin, no Android dependencies.
 *
 * Rules enforced here (step 3 contracts):
 * - Invalid commands are rejected, never partially applied.
 * - AI commands cannot touch locked clips or locked tracks.
 * - AI commands below [AI_CONFIDENCE_THRESHOLD] need the user first.
 * - One AI round (applyRound) is atomic and undoes in one action.
 * - Clips on one track never overlap.
 */
class DefaultTimelineEngine(
    private val nowEpochMs: () -> Long = { System.currentTimeMillis() },
    private val newId: () -> String = { java.util.UUID.randomUUID().toString() },
) : TimelineEngine {

    companion object {
        const val AI_CONFIDENCE_THRESHOLD: Double = 0.5
    }

    private data class HistoryEntry(val before: Project, val after: Project, val roundId: String?)

    private val undoStack = ArrayDeque<HistoryEntry>()
    private val redoStack = ArrayDeque<HistoryEntry>()

    override fun validate(project: Project, command: TimelineCommand): List<ValidationError> {
        val errors = mutableListOf<ValidationError>()

        if (command.actor == CreatedBy.AI) {
            val confidence = command.confidence
            if (confidence != null && confidence < AI_CONFIDENCE_THRESHOLD) {
                errors += ValidationError(
                    ValidationErrorCode.LOW_CONFIDENCE_NEEDS_USER,
                    "AI confidence $confidence is below $AI_CONFIDENCE_THRESHOLD; ask the user first",
                )
            }
        }

        when (command) {
            is CutRange -> {
                val track = project.tracks.firstOrNull { it.id == command.trackId }
                if (track == null) {
                    errors += err(ValidationErrorCode.TRACK_NOT_FOUND, "track ${command.trackId} not found")
                } else {
                    if (command.fromMs < 0 || command.toMs <= command.fromMs) {
                        errors += err(ValidationErrorCode.INVALID_TIME_RANGE, "cut range must be positive")
                    }
                    if (command.actor == CreatedBy.AI) {
                        if (track.locked) errors += err(ValidationErrorCode.TRACK_LOCKED, "track is locked")
                        track.clips.filter { it.locked && overlaps(it.startMs, it.endMs, command.fromMs, command.toMs) }
                            .forEach { errors += err(ValidationErrorCode.CLIP_LOCKED, "clip ${it.id} is locked", it.id) }
                    }
                }
            }

            is SplitClip -> {
                val clip = requireClip(project, command.clipId, command.actor, errors)
                if (clip != null && (command.atMs <= clip.startMs || command.atMs >= clip.endMs)) {
                    errors += err(ValidationErrorCode.INVALID_TIME_RANGE, "split point must be inside the clip", clip.id)
                }
            }

            is MoveClip -> {
                val clip = requireClip(project, command.clipId, command.actor, errors)
                val target = project.tracks.firstOrNull { it.id == command.toTrackId }
                if (target == null) {
                    errors += err(ValidationErrorCode.TRACK_NOT_FOUND, "track ${command.toTrackId} not found")
                }
                if (command.toStartMs < 0) {
                    errors += err(ValidationErrorCode.INVALID_TIME_RANGE, "start must not be negative")
                }
                if (clip != null && target != null) {
                    if (command.actor == CreatedBy.AI && target.locked) {
                        errors += err(ValidationErrorCode.TRACK_LOCKED, "target track is locked")
                    }
                    val sourceTrack = project.trackOf(clip.id)
                    if (sourceTrack != null && sourceTrack.type != target.type) {
                        errors += err(ValidationErrorCode.TRACK_TYPE_MISMATCH, "cannot move clip to a different track type", clip.id)
                    }
                    checkOverlap(target, clip.id, command.toStartMs, command.toStartMs + clip.durationMs, errors)
                }
            }

            is TrimClip -> {
                val clip = requireClip(project, command.clipId, command.actor, errors)
                if (command.newSourceOutMs <= command.newSourceInMs || command.newSourceInMs < 0 || command.newStartMs < 0) {
                    errors += err(ValidationErrorCode.INVALID_TIME_RANGE, "trim range must be positive")
                } else if (clip != null) {
                    val track = project.trackOf(clip.id)
                    val newDuration = ((command.newSourceOutMs - command.newSourceInMs) / clip.speed).toLong()
                    if (track != null) {
                        checkOverlap(track, clip.id, command.newStartMs, command.newStartMs + newDuration, errors)
                    }
                }
            }

            is DeleteClip -> requireClip(project, command.clipId, command.actor, errors)

            is AddClip -> validateAdd(project, command.trackId, listOf(command.clip), null, errors)

            is AddMusic -> validateAdd(project, command.trackId, listOf(command.clip), TrackType.MUSIC, errors)

            is AddCaptions -> validateAdd(project, command.trackId, command.captionClips, TrackType.SUBTITLE, errors)

            is SetSpeed -> {
                val clip = requireClip(project, command.clipId, command.actor, errors)
                if (command.speed <= 0.0) {
                    errors += err(ValidationErrorCode.INVALID_SPEED, "speed must be positive", command.clipId)
                } else if (clip != null) {
                    val track = project.trackOf(clip.id)
                    val newDuration = (clip.sourceDurationMs / command.speed).toLong()
                    if (track != null) {
                        checkOverlap(track, clip.id, clip.startMs, clip.startMs + newDuration, errors)
                    }
                }
            }

            is AddTransition -> {
                val clip = requireClip(project, command.clipId, command.actor, errors)
                if (!TransitionPresets.isKnown(command.transition.type)) {
                    errors += err(ValidationErrorCode.INVALID_TIME_RANGE, "অজানা transition: ${command.transition.type}", command.clipId)
                }
                if (command.transition.durationMs <= 0 ||
                    (clip != null && command.transition.durationMs > clip.durationMs)
                ) {
                    errors += err(ValidationErrorCode.INVALID_TIME_RANGE, "transition সময় clip-এর দৈর্ঘ্যের মধ্যে হতে হবে", command.clipId)
                }
            }

            is ApplyLook -> {
                if (command.clipId != null) requireClip(project, command.clipId, command.actor, errors)
                if (!LookPresets.isValid(command.color)) {
                    errors += err(ValidationErrorCode.INVALID_TIME_RANGE, "রঙের মান সীমার বাইরে (প্রতিটা -1..1, জানা look)", command.clipId)
                }
            }

            is SetEffects -> {
                requireClip(project, command.clipId, command.actor, errors)
                if (command.effects.any { !EffectPresets.isValid(it) }) {
                    errors += err(ValidationErrorCode.INVALID_TIME_RANGE, "অজানা effect বা parameter সীমার বাইরে", command.clipId)
                }
                if (command.effects.map { it.type }.distinct().size != command.effects.size) {
                    errors += err(ValidationErrorCode.INVALID_TIME_RANGE, "একই effect দুবার দেওয়া যাবে না", command.clipId)
                }
            }

            is SetTransform -> {
                requireClip(project, command.clipId, command.actor, errors)
                val tr = command.transform
                val cropOk = listOf(
                    tr.cropLeftFraction, tr.cropRightFraction,
                    tr.cropTopFraction, tr.cropBottomFraction,
                ).all { it in 0.0..0.9 } &&
                    tr.cropLeftFraction + tr.cropRightFraction < 1.0 &&
                    tr.cropTopFraction + tr.cropBottomFraction < 1.0
                if (tr.scale <= 0.0 || tr.opacity !in 0.0..1.0 || !cropOk) {
                    errors += err(
                        ValidationErrorCode.INVALID_TIME_RANGE,
                        "transform scale/opacity/crop out of range",
                        command.clipId,
                    )
                }
            }

            is SetAudio -> {
                val clip = requireClip(project, command.clipId, command.actor, errors)
                val a = command.audio
                val fadeOk = clip == null ||
                    (a.fadeInMs in 0..clip.durationMs && a.fadeOutMs in 0..clip.durationMs)
                if (a.volume !in 0.0..1.5 || !fadeOk) {
                    errors += err(
                        ValidationErrorCode.INVALID_TIME_RANGE,
                        "audio volume must be 0-150% and fades within clip duration",
                        command.clipId,
                    )
                }
            }

            is SetCaptionText -> {
                requireClip(project, command.clipId, command.actor, errors)
                if (command.text.isBlank()) {
                    errors += err(
                        ValidationErrorCode.INVALID_TIME_RANGE,
                        "caption text must not be blank",
                        command.clipId,
                    )
                }
            }

            is SetMgScene -> {
                requireClip(project, command.clipId, command.actor, errors)
                if (command.mgSceneJson != null && MgSceneJson.decode(command.mgSceneJson) == null) {
                    errors += err(
                        ValidationErrorCode.INVALID_TIME_RANGE,
                        "MG scene JSON ঠিক নেই",
                        command.clipId,
                    )
                }
            }

            is SetStylePack -> {
                if (StylePackSupport.byId(command.stylePackId) == null) {
                    errors += err(
                        ValidationErrorCode.INVALID_TIME_RANGE,
                        "অজানা style pack: ${command.stylePackId}",
                    )
                }
            }

            is SetLocked -> {
                // Only the user locks/unlocks; AI cannot unlock its way in.
                val clip = project.clipById(command.clipId)
                if (clip == null) {
                    errors += err(ValidationErrorCode.CLIP_NOT_FOUND, "clip ${command.clipId} not found", command.clipId)
                } else if (command.actor == CreatedBy.AI) {
                    errors += err(ValidationErrorCode.CLIP_LOCKED, "AI cannot change lock state", clip.id)
                }
            }
        }
        return errors
    }

    override fun apply(project: Project, command: TimelineCommand, roundId: String?): CommandResult {
        val errors = validate(project, command)
        if (errors.isNotEmpty()) return CommandResult.Rejected(errors)
        val (next, events) = execute(project, command, roundId)
        undoStack.addLast(HistoryEntry(project, next, roundId))
        redoStack.clear()
        return CommandResult.Applied(next, events)
    }

    override fun applyRound(project: Project, commands: List<TimelineCommand>, roundId: String): CommandResult {
        var current = project
        val allEvents = mutableListOf<TimelineEvent>()
        for (command in commands) {
            val errors = validate(current, command)
            if (errors.isNotEmpty()) return CommandResult.Rejected(errors)
            val (next, events) = execute(current, command, roundId)
            current = next
            allEvents += events
        }
        undoStack.addLast(HistoryEntry(project, current, roundId))
        redoStack.clear()
        return CommandResult.Applied(current, allEvents)
    }

    override fun undo(project: Project): Project? {
        val entry = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(entry)
        return entry.before
    }

    override fun redo(project: Project): Project? {
        val entry = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(entry)
        return entry.after
    }

    // ---------- execution ----------

    private fun execute(project: Project, command: TimelineCommand, roundId: String?): Pair<Project, List<TimelineEvent>> {
        return when (command) {
            is CutRange -> cutRange(project, command, roundId)
            is SplitClip -> splitClip(project, command, roundId)
            is MoveClip -> {
                val clip = project.clipById(command.clipId)!!
                val moved = clip.copy(startMs = command.toStartMs)
                val next = replaceClip(project, clip.id, moved, targetTrackId = command.toTrackId)
                next to listOf(event(TimelineEventType.CLIP_MOVED, clip, moved, command, roundId, command.toTrackId))
            }

            is TrimClip -> {
                val clip = project.clipById(command.clipId)!!
                val trimmed = clip.copy(
                    sourceInMs = command.newSourceInMs,
                    sourceOutMs = command.newSourceOutMs,
                    startMs = command.newStartMs,
                )
                replaceClip(project, clip.id, trimmed) to
                    listOf(event(TimelineEventType.CLIP_TRIMMED, clip, trimmed, command, roundId))
            }

            is DeleteClip -> {
                val clip = project.clipById(command.clipId)!!
                val next = project.copy(
                    tracks = project.tracks.map { track ->
                        track.copy(clips = track.clips.filterNot { it.id == clip.id })
                    },
                )
                next to listOf(event(TimelineEventType.CLIP_REMOVED, clip, null, command, roundId))
            }

            is AddClip -> addClips(project, command.trackId, listOf(command.clip), TimelineEventType.CLIP_ADDED, command, roundId)
            is AddMusic -> addClips(project, command.trackId, listOf(command.clip), TimelineEventType.MUSIC_ADDED, command, roundId)
            is AddCaptions -> addClips(project, command.trackId, command.captionClips, TimelineEventType.CAPTIONS_ADDED, command, roundId)

            is SetSpeed -> {
                val clip = project.clipById(command.clipId)!!
                val changed = clip.copy(speed = command.speed)
                replaceClip(project, clip.id, changed) to
                    listOf(event(TimelineEventType.SPEED_CHANGED, clip, changed, command, roundId))
            }

            is AddTransition -> {
                val clip = project.clipById(command.clipId)!!
                val changed = clip.copy(transitionIn = command.transition)
                replaceClip(project, clip.id, changed) to
                    listOf(event(TimelineEventType.TRANSITION_ADDED, clip, changed, command, roundId))
            }

            is ApplyLook -> {
                if (command.clipId == null) {
                    val events = mutableListOf<TimelineEvent>()
                    val next = project.copy(
                        tracks = project.tracks.map { track ->
                            if (track.type != TrackType.VIDEO && track.type != TrackType.OVERLAY) {
                                track
                            } else {
                                track.copy(
                                    clips = track.clips.map { clip ->
                                        if (command.actor == CreatedBy.AI && clip.locked) {
                                            clip
                                        } else {
                                            val changed = clip.copy(color = command.color)
                                            events += event(TimelineEventType.LOOK_APPLIED, clip, changed, command, roundId, track.id)
                                            changed
                                        }
                                    },
                                )
                            }
                        },
                    )
                    next to events
                } else {
                    val clip = project.clipById(command.clipId)!!
                    val changed = clip.copy(color = command.color)
                    replaceClip(project, clip.id, changed) to
                        listOf(event(TimelineEventType.LOOK_APPLIED, clip, changed, command, roundId))
                }
            }

            is SetEffects -> {
                val clip = project.clipById(command.clipId)!!
                val changed = clip.copy(effects = command.effects)
                replaceClip(project, clip.id, changed) to
                    listOf(event(TimelineEventType.EFFECT_CHANGED, clip, changed, command, roundId))
            }

            is SetTransform -> {
                val clip = project.clipById(command.clipId)!!
                val changed = clip.copy(transform = command.transform)
                replaceClip(project, clip.id, changed) to
                    listOf(event(TimelineEventType.TRANSFORM_CHANGED, clip, changed, command, roundId))
            }

            is SetAudio -> {
                val clip = project.clipById(command.clipId)!!
                val changed = clip.copy(audio = command.audio)
                replaceClip(project, clip.id, changed) to
                    listOf(event(TimelineEventType.AUDIO_CHANGED, clip, changed, command, roundId))
            }

            is SetCaptionText -> {
                val clip = project.clipById(command.clipId)!!
                val changed = clip.copy(text = command.text)
                replaceClip(project, clip.id, changed) to
                    listOf(event(TimelineEventType.CAPTION_EDITED, clip, changed, command, roundId))
            }

            is SetMgScene -> {
                val clip = project.clipById(command.clipId)!!
                val changed = clip.copy(
                    mgSceneJson = command.mgSceneJson,
                    text = command.text ?: clip.text,
                    motionGraphicsSceneId = MgSceneJson.decode(command.mgSceneJson)?.first?.id,
                )
                replaceClip(project, clip.id, changed) to
                    listOf(event(TimelineEventType.MG_CHANGED, clip, changed, command, roundId))
            }

            is SetStylePack -> {
                val pack = StylePackSupport.byId(command.stylePackId)!!
                val (width, height) = StylePackSupport.projectSize(pack)
                val next = project.copy(
                    stylePackId = pack.id,
                    widthPx = width,
                    heightPx = height,
                )
                next to listOf(
                    event(TimelineEventType.STYLE_PACK_CHANGED, null, null, command, roundId),
                )
            }

            is SetLocked -> {
                val clip = project.clipById(command.clipId)!!
                val changed = clip.copy(locked = command.locked)
                replaceClip(project, clip.id, changed) to
                    listOf(event(TimelineEventType.LOCK_CHANGED, clip, changed, command, roundId))
            }
        }
    }

    /** Ripple cut: remove [fromMs, toMs) from the track, shift later clips left. */
    private fun cutRange(project: Project, command: CutRange, roundId: String?): Pair<Project, List<TimelineEvent>> {
        val cutLength = command.toMs - command.fromMs
        val events = mutableListOf<TimelineEvent>()
        val next = project.copy(
            tracks = project.tracks.map { track ->
                if (track.id != command.trackId) {
                    track
                } else {
                    val newClips = mutableListOf<Clip>()
                    for (clip in track.clips.sortedBy { it.startMs }) {
                        when {
                            clip.endMs <= command.fromMs -> newClips += clip
                            clip.startMs >= command.toMs -> {
                                val shifted = clip.copy(startMs = clip.startMs - cutLength)
                                newClips += shifted
                                events += event(TimelineEventType.CLIP_MOVED, clip, shifted, command, roundId, track.id)
                            }

                            clip.startMs >= command.fromMs && clip.endMs <= command.toMs -> {
                                events += event(TimelineEventType.RANGE_CUT, clip, null, command, roundId, track.id)
                            }

                            clip.startMs < command.fromMs && clip.endMs > command.toMs -> {
                                // Cut a hole in the middle: keep head, join tail after it.
                                val headSourceOut = clip.sourceInMs + ((command.fromMs - clip.startMs) * clip.speed).toLong()
                                val tailSourceIn = clip.sourceInMs + ((command.toMs - clip.startMs) * clip.speed).toLong()
                                val head = clip.copy(sourceOutMs = headSourceOut)
                                val tail = clip.copy(
                                    id = newId(),
                                    sourceInMs = tailSourceIn,
                                    startMs = command.fromMs,
                                )
                                newClips += head
                                newClips += tail
                                events += event(TimelineEventType.RANGE_CUT, clip, head, command, roundId, track.id)
                            }

                            clip.startMs < command.fromMs -> {
                                val headSourceOut = clip.sourceInMs + ((command.fromMs - clip.startMs) * clip.speed).toLong()
                                val head = clip.copy(sourceOutMs = headSourceOut)
                                newClips += head
                                events += event(TimelineEventType.RANGE_CUT, clip, head, command, roundId, track.id)
                            }

                            else -> {
                                val tailSourceIn = clip.sourceInMs + ((command.toMs - clip.startMs) * clip.speed).toLong()
                                val tail = clip.copy(sourceInMs = tailSourceIn, startMs = command.fromMs)
                                newClips += tail
                                events += event(TimelineEventType.RANGE_CUT, clip, tail, command, roundId, track.id)
                            }
                        }
                    }
                    track.copy(clips = newClips.sortedBy { it.startMs })
                }
            },
        )
        return next to events
    }

    private fun splitClip(project: Project, command: SplitClip, roundId: String?): Pair<Project, List<TimelineEvent>> {
        val clip = project.clipById(command.clipId)!!
        val offsetSourceMs = ((command.atMs - clip.startMs) * clip.speed).toLong()
        val left = clip.copy(sourceOutMs = clip.sourceInMs + offsetSourceMs)
        val right = clip.copy(
            id = newId(),
            sourceInMs = clip.sourceInMs + offsetSourceMs,
            startMs = command.atMs,
            transitionIn = null,
        )
        val next = project.copy(
            tracks = project.tracks.map { track ->
                if (track.clips.none { it.id == clip.id }) {
                    track
                } else {
                    track.copy(
                        clips = track.clips.flatMap { if (it.id == clip.id) listOf(left, right) else listOf(it) }
                            .sortedBy { it.startMs },
                    )
                }
            },
        )
        return next to listOf(event(TimelineEventType.CLIP_SPLIT, clip, left, command, roundId))
    }

    private fun addClips(
        project: Project,
        trackId: String,
        clips: List<Clip>,
        type: TimelineEventType,
        command: TimelineCommand,
        roundId: String?,
    ): Pair<Project, List<TimelineEvent>> {
        val next = project.copy(
            tracks = project.tracks.map { track ->
                if (track.id == trackId) {
                    track.copy(clips = (track.clips + clips).sortedBy { it.startMs })
                } else {
                    track
                }
            },
        )
        return next to clips.map { event(type, null, it, command, roundId, trackId) }
    }

    private fun replaceClip(
        project: Project,
        clipId: String,
        replacement: Clip,
        targetTrackId: String? = null,
    ): Project {
        return project.copy(
            tracks = project.tracks.map { track ->
                val without = track.clips.filterNot { it.id == clipId }
                val isTarget = if (targetTrackId != null) {
                    track.id == targetTrackId
                } else {
                    track.clips.any { it.id == clipId }
                }
                track.copy(
                    clips = if (isTarget) {
                        (without + replacement).sortedBy { it.startMs }
                    } else {
                        without
                    },
                )
            },
        )
    }

    // ---------- validation helpers ----------

    private fun validateAdd(
        project: Project,
        trackId: String,
        clips: List<Clip>,
        requiredType: TrackType?,
        errors: MutableList<ValidationError>,
    ) {
        val track = project.tracks.firstOrNull { it.id == trackId }
        if (track == null) {
            errors += err(ValidationErrorCode.TRACK_NOT_FOUND, "track $trackId not found")
            return
        }
        if (requiredType != null && track.type != requiredType) {
            errors += err(ValidationErrorCode.TRACK_TYPE_MISMATCH, "track must be $requiredType")
        }
        val existingIds = project.tracks.flatMap { it.clips }.map { it.id }.toSet()
        val seen = mutableSetOf<String>()
        for (clip in clips) {
            if (clip.id in existingIds || !seen.add(clip.id)) {
                errors += err(ValidationErrorCode.DUPLICATE_CLIP_ID, "clip id ${clip.id} already exists", clip.id)
            }
            checkOverlap(track, null, clip.startMs, clip.endMs, errors)
            for (other in clips) {
                if (other.id != clip.id && overlaps(clip.startMs, clip.endMs, other.startMs, other.endMs)) {
                    errors += err(ValidationErrorCode.OVERLAP, "new clips overlap each other", clip.id)
                    break
                }
            }
        }
    }

    private fun requireClip(
        project: Project,
        clipId: String,
        actor: CreatedBy,
        errors: MutableList<ValidationError>,
    ): Clip? {
        val clip = project.clipById(clipId)
        if (clip == null) {
            errors += err(ValidationErrorCode.CLIP_NOT_FOUND, "clip $clipId not found", clipId)
            return null
        }
        if (actor == CreatedBy.AI) {
            if (clip.locked) {
                errors += err(ValidationErrorCode.CLIP_LOCKED, "clip $clipId is locked", clipId)
            }
            val track = project.trackOf(clipId)
            if (track != null && track.locked) {
                errors += err(ValidationErrorCode.TRACK_LOCKED, "track ${track.id} is locked", clipId)
            }
        }
        return clip
    }

    private fun checkOverlap(
        track: Track,
        ignoreClipId: String?,
        startMs: Long,
        endMs: Long,
        errors: MutableList<ValidationError>,
    ) {
        for (other in track.clips) {
            if (other.id == ignoreClipId) continue
            if (overlaps(startMs, endMs, other.startMs, other.endMs)) {
                errors += err(
                    ValidationErrorCode.OVERLAP,
                    "overlaps clip ${other.id} on track ${track.id}",
                    ignoreClipId,
                )
                return
            }
        }
    }

    private fun overlaps(aStart: Long, aEnd: Long, bStart: Long, bEnd: Long): Boolean =
        aStart < bEnd && bStart < aEnd

    private fun err(code: ValidationErrorCode, message: String, clipId: String? = null): ValidationError =
        ValidationError(code, message, clipId)

    private fun event(
        type: TimelineEventType,
        before: Clip?,
        after: Clip?,
        command: TimelineCommand,
        roundId: String?,
        trackId: String? = null,
    ): TimelineEvent = TimelineEvent(
        id = newId(),
        type = type,
        clipId = after?.id ?: before?.id,
        trackId = trackId,
        before = before,
        after = after,
        actor = command.actor,
        reason = command.reason,
        confidence = command.confidence,
        status = ChangeStatus.APPLIED,
        roundId = roundId,
        atEpochMs = nowEpochMs(),
    )
}
