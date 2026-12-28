package com.aivideoeditor.app.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FootageAnalysisTest {

    @Test
    fun silenceDetectionFindsLongQuietRun() {
        // 100ms windows: 1s loud, 2s quiet, 1s loud.
        val rms = List(10) { 0.5 } + List(20) { 0.001 } + List(10) { 0.5 }
        val silence = FootageAnalysis.silenceRanges(rms)
        assertEquals(1, silence.size)
        assertEquals(TimeRange(1000L, 3000L), silence[0])
        val speech = FootageAnalysis.speechRanges(silence, 4000L)
        assertEquals(listOf(TimeRange(0L, 1000L), TimeRange(3000L, 4000L)), speech)
    }

    @Test
    fun shortGapIsNotSilence() {
        val rms = List(10) { 0.5 } + List(3) { 0.001 } + List(10) { 0.5 }
        assertTrue(FootageAnalysis.silenceRanges(rms).isEmpty())
    }

    @Test
    fun shotCandidatesFromHistogramJump() {
        val dark = doubleArrayOf(1.0, 0.0, 0.0)
        val bright = doubleArrayOf(0.0, 0.0, 1.0)
        val shots = FootageAnalysis.shotCandidates(
            listOf(dark, dark, bright, bright),
            listOf(0L, 1000L, 2000L, 3000L),
        )
        assertEquals(listOf(2000L), shots)
    }

    @Test
    fun asrChunksRespectLimitAndPreferSilence() {
        val chunks = FootageAnalysis.asrChunks(
            durationMs = 40_000L,
            silence = listOf(TimeRange(15_000L, 16_000L)),
        )
        assertTrue(chunks.all { it.durationMs <= 18_000L })
        assertEquals(15_500L, chunks[0].endMs)
        assertEquals(40_000L, chunks.last().endMs)
    }

    @Test
    fun footageIndexJsonRoundTrip() {
        val index = FootageIndex(
            sourceId = "media-1",
            durationMs = 12_000L,
            speechRanges = listOf(TimeRange(0L, 5000L)),
            silenceRanges = listOf(TimeRange(5000L, 6000L)),
            shotTimesMs = listOf(3000L, 9000L),
            transcript = listOf(TranscriptSegment(0L, 5000L, "আসসালামু আলাইকুম")),
        )
        val restored = FootageIndex.fromJson(index.toJson())
        assertEquals(index.sourceId, restored?.sourceId)
        assertEquals(index.silenceRanges, restored?.silenceRanges)
        assertEquals(index.shotTimesMs, restored?.shotTimesMs)
        assertEquals("আসসালামু আলাইকুম", restored?.transcript?.first()?.text)
    }
}
