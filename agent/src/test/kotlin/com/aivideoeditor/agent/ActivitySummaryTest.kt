package com.aivideoeditor.agent

import com.aivideoeditor.timeline.ChangeStatus
import com.aivideoeditor.timeline.Clip
import com.aivideoeditor.timeline.CreatedBy
import com.aivideoeditor.timeline.Project
import com.aivideoeditor.timeline.TimelineEvent
import com.aivideoeditor.timeline.TimelineEventType
import com.aivideoeditor.timeline.Track
import com.aivideoeditor.timeline.TrackType
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivitySummaryTest {

    private fun project(durationMs: Long, clips: Int): Project = Project(
        id = "p1",
        name = "Test",
        tracks = listOf(
            Track(
                id = "track-video", type = TrackType.VIDEO, name = "Video",
                clips = (0 until clips).map { i ->
                    Clip(
                        id = "c$i", sourceId = "m1",
                        sourceInMs = 0L, sourceOutMs = durationMs,
                        startMs = i * durationMs, createdBy = CreatedBy.IMPORT,
                    )
                },
            ),
        ),
    )

    @Test
    fun eventSummaryShowsBeforeAfterReasonConfidence() {
        val before = Clip("c1", "m1", 0L, 10_000L, 0L, createdBy = CreatedBy.IMPORT)
        val after = before.copy(startMs = 2_000L)
        val event = TimelineEvent(
            id = "e1", type = TimelineEventType.CLIP_MOVED, clipId = "c1",
            trackId = "track-video", before = before, after = after,
            actor = CreatedBy.AI, reason = "hook আগে", confidence = 0.9,
            status = ChangeStatus.APPLIED, roundId = "r1", atEpochMs = 1L,
        )
        val summary = ActivitySummary.eventSummary(event)
        assertTrue(summary.contains("CLIP_MOVED"))
        assertTrue(summary.contains("90%"))
        assertTrue(summary.contains("hook আগে"))
        assertTrue(summary.contains("→"))
    }

    @Test
    fun diffSummaryShowsDurationChange() {
        val diff = ActivitySummary.diffSummary(project(10_000L, 1), project(8_000L, 1))
        assertTrue(diff.contains("আগে"))
        assertTrue(diff.contains("পরে"))
        assertTrue(diff.contains("-2.0s"))
    }
}
