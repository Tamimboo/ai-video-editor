package com.aivideoeditor.app.analysis

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Step 10 pure analysis: no Android dependencies, unit-tested.
 * Times are milliseconds on the source clip timeline.
 */

data class TimeRange(val startMs: Long, val endMs: Long) {
    val durationMs: Long get() = endMs - startMs
}

data class TranscriptSegment(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val confidence: Double? = null,
)

/** Everything step 10 learns about one source clip. */
data class FootageIndex(
    val sourceId: String,
    val durationMs: Long,
    val speechRanges: List<TimeRange> = emptyList(),
    val silenceRanges: List<TimeRange> = emptyList(),
    val shotTimesMs: List<Long> = emptyList(),
    val transcript: List<TranscriptSegment> = emptyList(),
) {
    /** Hand-rolled JSON (org.json is stubbed in unit tests). */
    fun toJson(): String {
        fun ranges(list: List<TimeRange>): String =
            list.joinToString(",", "[", "]") { "[${it.startMs},${it.endMs}]" }
        val shots = shotTimesMs.joinToString(",", "[", "]")
        val segments = transcript.joinToString(",", "[", "]") { segment ->
            val escaped = segment.text
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
            "{\"startMs\":${segment.startMs},\"endMs\":${segment.endMs}," +
                "\"text\":\"$escaped\"}"
        }
        return "{\"sourceId\":\"$sourceId\",\"durationMs\":$durationMs," +
            "\"speech\":${ranges(speechRanges)},\"silence\":${ranges(silenceRanges)}," +
            "\"shots\":$shots,\"transcript\":$segments}"
    }

    companion object {
        fun fromJson(json: String): FootageIndex? {
            return try {
                fun longField(name: String): Long =
                    Regex("\"$name\":(-?\\d+)").find(json)?.groupValues?.get(1)?.toLong() ?: 0L

                fun rangesField(name: String): List<TimeRange> {
                    val start = json.indexOf("\"$name\":")
                    if (start < 0) return emptyList()
                    val rest = json.substring(start)
                    val end = rest.indexOf("]]")
                    val body = if (end >= 0) rest.substring(0, end + 2) else rest
                    return Regex("\\[(\\d+),(\\d+)]").findAll(body)
                        .map { TimeRange(it.groupValues[1].toLong(), it.groupValues[2].toLong()) }
                        .toList()
                }

                val sourceId = Regex("\"sourceId\":\"([^\"]*)\"")
                    .find(json)?.groupValues?.get(1) ?: return null
                val shotsBody = Regex("\"shots\":\\[([\\d,]*)]")
                    .find(json)?.groupValues?.get(1).orEmpty()
                val shots = if (shotsBody.isEmpty()) {
                    emptyList()
                } else {
                    shotsBody.split(",").map { it.toLong() }
                }
                val transcript = Regex(
                    "\\{\"startMs\":(\\d+),\"endMs\":(\\d+),\"text\":\"((?:\\\\.|[^\"\\\\])*)\"}",
                ).findAll(json).map { match ->
                    TranscriptSegment(
                        startMs = match.groupValues[1].toLong(),
                        endMs = match.groupValues[2].toLong(),
                        text = match.groupValues[3]
                            .replace("\\n", "\n")
                            .replace("\\\"", "\"")
                            .replace("\\\\", "\\"),
                    )
                }.toList()
                FootageIndex(
                    sourceId = sourceId,
                    durationMs = longField("durationMs"),
                    speechRanges = rangesField("speech"),
                    silenceRanges = rangesField("silence"),
                    shotTimesMs = shots,
                    transcript = transcript,
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}

object FootageAnalysis {

    /** RMS (0..1) of mono float samples in fixed windows. */
    fun rmsWindows(samples: FloatArray, sampleRate: Int, windowMs: Long = 100L): List<Double> {
        if (samples.isEmpty() || sampleRate <= 0) return emptyList()
        val windowSamples = maxOf(1, (sampleRate * windowMs / 1000L).toInt())
        val result = mutableListOf<Double>()
        var index = 0
        while (index < samples.size) {
            val end = minOf(samples.size, index + windowSamples)
            var sum = 0.0
            for (i in index until end) {
                val value = samples[i].toDouble()
                sum += value * value
            }
            result += sqrt(sum / (end - index))
            index = end
        }
        return result
    }

    /**
     * Silence = consecutive windows below [threshold] lasting at
     * least [minSilenceMs]. Short gaps inside speech are ignored.
     */
    fun silenceRanges(
        rms: List<Double>,
        windowMs: Long = 100L,
        threshold: Double = 0.02,
        minSilenceMs: Long = 700L,
    ): List<TimeRange> {
        val result = mutableListOf<TimeRange>()
        var runStart = -1
        for (i in rms.indices) {
            if (rms[i] < threshold) {
                if (runStart < 0) runStart = i
            } else {
                if (runStart >= 0) {
                    addIfLong(result, runStart, i, windowMs, minSilenceMs)
                    runStart = -1
                }
            }
        }
        if (runStart >= 0) {
            addIfLong(result, runStart, rms.size, windowMs, minSilenceMs)
        }
        return result
    }

    private fun addIfLong(
        result: MutableList<TimeRange>,
        startWindow: Int,
        endWindow: Int,
        windowMs: Long,
        minSilenceMs: Long,
    ) {
        val range = TimeRange(startWindow * windowMs, endWindow * windowMs)
        if (range.durationMs >= minSilenceMs) result += range
    }

    /** Speech = everything that is not silence, within [durationMs]. */
    fun speechRanges(silence: List<TimeRange>, durationMs: Long): List<TimeRange> {
        val result = mutableListOf<TimeRange>()
        var cursor = 0L
        for (range in silence.sortedBy { it.startMs }) {
            if (range.startMs > cursor) {
                result += TimeRange(cursor, minOf(range.startMs, durationMs))
            }
            cursor = maxOf(cursor, range.endMs)
        }
        if (cursor < durationMs) result += TimeRange(cursor, durationMs)
        return result.filter { it.durationMs > 0L }
    }

    /** Normalized L1 distance between two histograms (0..1). */
    fun histogramDifference(a: DoubleArray, b: DoubleArray): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val size = minOf(a.size, b.size)
        var sum = 0.0
        for (i in 0 until size) sum += abs(a[i] - b[i])
        return (sum / 2.0).coerceIn(0.0, 1.0)
    }

    /**
     * Shot-change candidates: times where consecutive frame
     * histograms differ by more than [threshold]. Candidates only;
     * a human/AI confirms before cutting.
     */
    fun shotCandidates(
        histograms: List<DoubleArray>,
        frameTimesMs: List<Long>,
        threshold: Double = 0.45,
    ): List<Long> {
        val result = mutableListOf<Long>()
        for (i in 1 until minOf(histograms.size, frameTimesMs.size)) {
            if (histogramDifference(histograms[i - 1], histograms[i]) > threshold) {
                result += frameTimesMs[i]
            }
        }
        return result
    }

    /**
     * Split [durationMs] into ASR chunks of at most [maxChunkMs],
     * preferring to cut inside silence ranges near the limit.
     */
    fun asrChunks(
        durationMs: Long,
        silence: List<TimeRange>,
        maxChunkMs: Long = 18_000L,
    ): List<TimeRange> {
        if (durationMs <= 0L) return emptyList()
        val result = mutableListOf<TimeRange>()
        var start = 0L
        while (durationMs - start > maxChunkMs) {
            val limit = start + maxChunkMs
            val cut = silence
                .filter { it.startMs > start + 2_000L && it.startMs < limit }
                .maxByOrNull { it.startMs }
                ?.let { (it.startMs + it.endMs) / 2L }
                ?.takeIf { it > start && it <= limit }
                ?: limit
            result += TimeRange(start, cut)
            start = cut
        }
        result += TimeRange(start, durationMs)
        return result
    }
}
