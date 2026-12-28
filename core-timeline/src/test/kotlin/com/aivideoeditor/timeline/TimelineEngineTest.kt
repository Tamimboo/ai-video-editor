package com.aivideoeditor.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineEngineTest {

    private var idCounter = 0
    private fun engine() = DefaultTimelineEngine(nowEpochMs = { 1_000L }, newId = { "new-${++idCounter}" })

    private fun clip(id: String, startMs: Long, durationMs: Long = 10_000L, locked: Boolean = false) = Clip(
        id = id,
        sourceId = "media-$id",
        sourceInMs = 0L,
        sourceOutMs = durationMs,
        startMs = startMs,
        locked = locked,
    )

    private fun project(vararg clips: Clip) = Project(
        id = "p1",
        name = "Test",
        tracks = listOf(
            Track(id = "video", type = TrackType.VIDEO, clips = clips.toList()),
            Track(id = "music", type = TrackType.MUSIC),
            Track(id = "subs", type = TrackType.SUBTITLE),
        ),
    )

    private fun applied(result: CommandResult): Project {
        assertTrue("expected Applied, got $result", result is CommandResult.Applied)
        return (result as CommandResult.Applied).project
    }

    private fun rejectedCodes(result: CommandResult): List<ValidationErrorCode> {
        assertTrue("expected Rejected, got $result", result is CommandResult.Rejected)
        return (result as CommandResult.Rejected).errors.map { it.code }
    }

    @Test
    fun addSplitMoveTrimDelete() {
        val engine = engine()
        var p = project(clip("a", 0L))
        p = applied(engine.apply(p, AddClip("video", clip("b", 10_000L), CreatedBy.USER), null))
        assertEquals(20_000L, p.durationMs)

        p = applied(engine.apply(p, SplitClip("a", 4_000L, CreatedBy.USER), null))
        val videoClips = p.tracks.first { it.id == "video" }.clips
        assertEquals(3, videoClips.size)
        assertEquals(4_000L, videoClips[0].durationMs)
        assertEquals(6_000L, videoClips[1].durationMs)
        assertEquals(4_000L, videoClips[1].sourceInMs)

        p = applied(engine.apply(p, TrimClip("b", 2_000L, 8_000L, 10_000L, CreatedBy.USER), null))
        assertEquals(6_000L, p.clipById("b")!!.durationMs)

        p = applied(engine.apply(p, DeleteClip("b", CreatedBy.USER), null))
        assertNull(p.clipById("b"))
    }

    @Test
    fun overlapAndDuplicateAreRejected() {
        val engine = engine()
        val p = project(clip("a", 0L))
        assertTrue(
            ValidationErrorCode.OVERLAP in
                rejectedCodes(engine.apply(p, AddClip("video", clip("b", 5_000L), CreatedBy.USER), null)),
        )
        assertTrue(
            ValidationErrorCode.DUPLICATE_CLIP_ID in
                rejectedCodes(engine.apply(p, AddClip("video", clip("a", 20_000L), CreatedBy.USER), null)),
        )
        assertTrue(
            ValidationErrorCode.CLIP_NOT_FOUND in
                rejectedCodes(engine.apply(p, DeleteClip("missing", CreatedBy.AI), null)),
        )
    }

    @Test
    fun aiCannotTouchLockedClipButUserCan() {
        val engine = engine()
        val p = project(clip("a", 0L, locked = true))
        assertTrue(
            ValidationErrorCode.CLIP_LOCKED in
                rejectedCodes(engine.apply(p, DeleteClip("a", CreatedBy.AI), null)),
        )
        assertTrue(
            ValidationErrorCode.CLIP_LOCKED in
                rejectedCodes(engine.apply(p, SetLocked("a", false, CreatedBy.AI), null)),
        )
        val unlocked = applied(engine.apply(p, SetLocked("a", false, CreatedBy.USER), null))
        assertEquals(false, unlocked.clipById("a")!!.locked)
    }

    @Test
    fun lowConfidenceAiCommandNeedsUser() {
        val engine = engine()
        val p = project(clip("a", 0L))
        val codes = rejectedCodes(
            engine.apply(p, DeleteClip("a", CreatedBy.AI, reason = "maybe", confidence = 0.3), null),
        )
        assertTrue(ValidationErrorCode.LOW_CONFIDENCE_NEEDS_USER in codes)
    }

    @Test
    fun cutRangeRipplesLaterClips() {
        val engine = engine()
        val p = project(clip("a", 0L), clip("b", 10_000L), clip("c", 20_000L))
        val next = applied(engine.apply(p, CutRange("video", 10_000L, 20_000L, CreatedBy.AI, confidence = 0.9), "r1"))
        assertNull(next.clipById("b"))
        assertEquals(10_000L, next.clipById("c")!!.startMs)
        assertEquals(20_000L, next.durationMs)
    }

    @Test
    fun cutRangeInsideOneClipJoinsHeadAndTail() {
        val engine = engine()
        val p = project(clip("a", 0L, durationMs = 30_000L))
        val next = applied(engine.apply(p, CutRange("video", 10_000L, 20_000L, CreatedBy.USER), null))
        val clips = next.tracks.first { it.id == "video" }.clips
        assertEquals(2, clips.size)
        assertEquals(10_000L, clips[0].durationMs)
        assertEquals(10_000L, clips[1].startMs)
        assertEquals(20_000L, clips[1].sourceInMs)
        assertEquals(20_000L, next.durationMs)
    }

    @Test
    fun speedChangeAndInvalidSpeed() {
        val engine = engine()
        val p = project(clip("a", 0L))
        val next = applied(engine.apply(p, SetSpeed("a", 2.0, CreatedBy.USER), null))
        assertEquals(5_000L, next.clipById("a")!!.durationMs)
        assertTrue(
            ValidationErrorCode.INVALID_SPEED in
                rejectedCodes(engine.apply(p, SetSpeed("a", 0.0, CreatedBy.USER), null)),
        )
    }

    @Test
    fun musicAndCaptionsNeedRightTrackType() {
        val engine = engine()
        val p = project(clip("a", 0L))
        assertTrue(
            ValidationErrorCode.TRACK_TYPE_MISMATCH in
                rejectedCodes(engine.apply(p, AddMusic("video", clip("m", 0L), CreatedBy.AI), null)),
        )
        val withMusic = applied(engine.apply(p, AddMusic("music", clip("m", 0L), CreatedBy.AI, confidence = 0.8), null))
        assertEquals("m", withMusic.tracks.first { it.id == "music" }.clips.single().id)

        val caption = clip("s1", 0L, durationMs = 2_000L).copy(text = "হ্যালো")
        val withSubs = applied(engine.apply(withMusic, AddCaptions("subs", listOf(caption), CreatedBy.AI), null))
        assertEquals("হ্যালো", withSubs.clipById("s1")!!.text)
    }

    @Test
    fun roundIsAtomicAndUndoesInOneAction() {
        val engine = engine()
        val p = project(clip("a", 0L), clip("b", 10_000L))
        val badRound = engine.applyRound(
            p,
            listOf(
                DeleteClip("a", CreatedBy.AI, confidence = 0.9),
                DeleteClip("missing", CreatedBy.AI, confidence = 0.9),
            ),
            roundId = "round-bad",
        )
        assertTrue(badRound is CommandResult.Rejected)

        val next = applied(
            engine.applyRound(
                p,
                listOf(
                    DeleteClip("a", CreatedBy.AI, confidence = 0.9),
                    MoveClip("b", "video", 0L, CreatedBy.AI, confidence = 0.9),
                ),
                roundId = "round-1",
            ),
        )
        assertEquals(0L, next.clipById("b")!!.startMs)

        val undone = engine.undo(next)
        assertEquals(p, undone)
        val redone = engine.redo(undone!!)
        assertEquals(next, redone)
    }

    @Test
    fun renderPlanLayersAreOrdered() {
        val p = project(clip("a", 0L)).copy(
            tracks = listOf(
                Track(id = "subs", type = TrackType.SUBTITLE, clips = listOf(clip("s", 0L, 2_000L))),
                Track(id = "video", type = TrackType.VIDEO, clips = listOf(clip("a", 0L))),
            ),
        )
        val plan = RenderPlanBuilder.build(p)
        assertEquals(listOf(TrackType.VIDEO, TrackType.SUBTITLE), plan.layers.map { it.type })
        assertEquals(10_000L, plan.durationMs)
        assertEquals(PROJECT_FORMAT_VERSION, plan.projectVersion)
    }

    @Test
    fun setTransformAppliesAndRejectsBadCrop() {
        val engine = engine()
        val p = project(clip("a", 0L))
        val rotated = applied(
            engine.apply(
                p,
                SetTransform(
                    "a",
                    Transform(rotationDegrees = 90.0, cropLeftFraction = 0.1, cropRightFraction = 0.1),
                    CreatedBy.USER,
                ),
                null,
            ),
        )
        assertEquals(90.0, rotated.clipById("a")!!.transform.rotationDegrees, 0.0)
        val bad = engine.apply(
            p,
            SetTransform(
                "a",
                Transform(cropLeftFraction = 0.6, cropRightFraction = 0.6),
                CreatedBy.USER,
            ),
            null,
        )
        assertTrue(rejectedCodes(bad).isNotEmpty())
    }

    @Test
    fun setAudioAppliesAndRejectsBadVolumeAndFade() {
        val engine = engine()
        var p = project(clip("a", 0L))
        p = applied(
            engine.apply(
                p,
                SetAudio(
                    "a",
                    AudioSettings(volume = 0.5, fadeInMs = 1_000L, fadeOutMs = 2_000L, duckUnderVoice = true),
                    CreatedBy.USER,
                ),
                null,
            ),
        )
        val audio = p.clipById("a")!!.audio
        assertEquals(0.5, audio.volume, 0.0)
        assertEquals(1_000L, audio.fadeInMs)
        assertTrue(audio.duckUnderVoice)

        val badVolume = engine.apply(
            p,
            SetAudio("a", AudioSettings(volume = 2.0), CreatedBy.USER),
            null,
        )
        assertTrue(badVolume is CommandResult.Rejected)

        val badFade = engine.apply(
            p,
            SetAudio("a", AudioSettings(fadeInMs = 99_000L), CreatedBy.USER),
            null,
        )
        assertTrue(badFade is CommandResult.Rejected)
    }
}
