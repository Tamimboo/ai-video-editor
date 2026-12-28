package com.aivideoeditor.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ContractsTest {

    private fun clip(id: String, startMs: Long, speed: Double = 1.0) = Clip(
        id = id,
        sourceId = "media-1",
        sourceInMs = 0L,
        sourceOutMs = 10_000L,
        startMs = startMs,
        speed = speed,
    )

    @Test
    fun clipDurationAccountsForSpeed() {
        assertEquals(10_000L, clip("a", 0L).durationMs)
        assertEquals(5_000L, clip("b", 0L, speed = 2.0).durationMs)
        assertEquals(15_000L, clip("c", 5_000L).endMs)
    }

    @Test
    fun invalidClipIsRejected() {
        try {
            Clip(id = "x", sourceId = "m", sourceInMs = 5_000L, sourceOutMs = 5_000L, startMs = 0L)
            fail("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun projectDurationAndLookup() {
        val project = Project(
            id = "p1",
            name = "Test",
            tracks = listOf(
                Track(
                    id = "t1",
                    type = TrackType.VIDEO,
                    clips = listOf(clip("a", 0L), clip("b", 10_000L)),
                ),
                Track(id = "t2", type = TrackType.SUBTITLE, clips = listOf(clip("s", 0L))),
            ),
        )
        assertEquals(20_000L, project.durationMs)
        assertEquals("b", project.clipById("b")?.id)
        assertEquals("t2", project.trackOf("s")?.id)
        assertEquals(PROJECT_FORMAT_VERSION, project.version)
    }

    @Test
    fun builtInStylePacksCoverAllVideoTypes() {
        assertEquals(VideoType.entries.toSet(), BuiltInStylePacks.all.map { it.type }.toSet())
        assertTrue(BuiltInStylePacks.documentary.hardRules.isNotEmpty())
        assertTrue(BuiltInStylePacks.advertisement.hardRules.isNotEmpty())
    }

    @Test
    fun userClipIsLockedByContractDefaultOnlyWhenSet() {
        val userClip = clip("a", 0L).copy(createdBy = CreatedBy.USER, locked = true)
        assertTrue(userClip.locked)
        assertEquals(CreatedBy.USER, userClip.createdBy)
    }
}
