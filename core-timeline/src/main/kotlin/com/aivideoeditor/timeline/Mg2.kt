package com.aivideoeditor.timeline

import kotlin.math.abs

/**
 * Step 15 MG2/MG3 pure-Kotlin helpers (original code; ideas such as
 * keyframe/easing editors, shape layers and beat markers were
 * studied from other editors, nothing copied): keyframe editing,
 * shape/chart data, brand kit, Lottie info parsing (placeholder,
 * not rendered), manual point tracking and beat detection.
 */
object Mg2 {
    /** Properties the keyframe editor can animate. */
    val properties = listOf("offsetX", "offsetY", "scale", "rotation", "opacity")

    val shapeKinds = listOf("rect", "circle", "line", "triangle", "star")
    val maskKinds = listOf("none", "rect", "circle")

    /** Classic ease-out bounce approximation, 0..1 -> 0..1. */
    fun bounce(t: Double): Double {
        val x = t.coerceIn(0.0, 1.0)
        val n1 = 7.5625
        val d1 = 2.75
        return when {
            x < 1.0 / d1 -> n1 * x * x
            x < 2.0 / d1 -> {
                val u = x - 1.5 / d1
                n1 * u * u + 0.75
            }
            x < 2.5 / d1 -> {
                val u = x - 2.25 / d1
                n1 * u * u + 0.9375
            }
            else -> {
                val u = x - 2.625 / d1
                n1 * u * u + 0.984375
            }
        }
    }

    fun isValidKeyframe(frame: MgKeyframe, durationMs: Long): Boolean =
        frame.property in properties + "grow" &&
            frame.atMs in 0..durationMs.coerceAtLeast(0L) &&
            frame.value.isFinite() &&
            when (frame.property) {
                "opacity", "grow" -> frame.value in 0.0..1.0
                "scale" -> frame.value in 0.05..5.0
                "rotation" -> frame.value in -720.0..720.0
                else -> frame.value in -1.5..1.5
            }

    private fun withLayerKeyframes(
        scene: MgScene,
        layerId: String,
        transform: (List<MgKeyframe>) -> List<MgKeyframe>,
    ): MgScene = scene.copy(
        layers = scene.layers.map { layer ->
            if (layer.id != layerId) {
                layer
            } else {
                val frames = transform(layer.keyframes)
                    .sortedWith(compareBy({ it.property }, { it.atMs }))
                when (layer) {
                    is MgTextLayer -> layer.copy(keyframes = frames)
                    is MgShapeLayer -> layer.copy(keyframes = frames)
                    is MgImageLayer -> layer.copy(keyframes = frames)
                    is MgLottieLayer -> layer.copy(keyframes = frames)
                }
            }
        },
    )

    /** Adds or replaces the keyframe at the same property+time. */
    fun upsertKeyframe(scene: MgScene, layerId: String, frame: MgKeyframe): MgScene {
        require(isValidKeyframe(frame, scene.durationMs)) { "ভুল keyframe মান" }
        require(scene.layers.any { it.id == layerId }) { "layer পাওয়া যায়নি" }
        return withLayerKeyframes(scene, layerId) { frames ->
            frames.filterNot { it.property == frame.property && it.atMs == frame.atMs } + frame
        }
    }

    fun removeKeyframe(
        scene: MgScene,
        layerId: String,
        property: String,
        atMs: Long,
    ): MgScene = withLayerKeyframes(scene, layerId) { frames ->
        frames.filterNot { it.property == property && it.atMs == atMs }
    }

    /** 2.5D camera: replace camera keyframes (scale/offset only). */
    fun withCamera(scene: MgScene, frames: List<MgKeyframe>): MgScene {
        require(frames.all { it.property in listOf("scale", "offsetX", "offsetY") }) {
            "camera-তে শুধু scale/offset"
        }
        require(frames.all { isValidKeyframe(it, scene.durationMs) }) { "ভুল camera keyframe" }
        return scene.copy(cameraKeyframes = frames.sortedBy { it.atMs })
    }

    fun cameraAt(scene: MgScene, atMs: Long): Triple<Double, Double, Double> = Triple(
        MgEvaluator.propertyAt(scene.cameraKeyframes, "scale", atMs, 1.0),
        MgEvaluator.propertyAt(scene.cameraKeyframes, "offsetX", atMs, 0.0),
        MgEvaluator.propertyAt(scene.cameraKeyframes, "offsetY", atMs, 0.0),
    )

    /** "10, 25,18" -> [10,25,18]; invalid/negative entries dropped, max 12. */
    fun parseChartData(data: String): List<Double> =
        data.split(',', ' ', ';')
            .mapNotNull { it.trim().toDoubleOrNull() }
            .filter { it.isFinite() && it >= 0.0 }
            .take(12)

    // ---- Manual point tracking (no ML model; user taps points) ----

    data class TrackPoint(val atMs: Long, val xFraction: Double, val yFraction: Double)

    /** Linear interpolation between tapped points; holds at the ends. */
    fun trackAt(points: List<TrackPoint>, atMs: Long): Pair<Double, Double>? {
        if (points.isEmpty()) return null
        val sorted = points.sortedBy { it.atMs }
        if (atMs <= sorted.first().atMs) {
            return sorted.first().xFraction to sorted.first().yFraction
        }
        if (atMs >= sorted.last().atMs) {
            return sorted.last().xFraction to sorted.last().yFraction
        }
        for (i in 0 until sorted.size - 1) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (atMs in a.atMs..b.atMs) {
                val t = (atMs - a.atMs).toDouble() / (b.atMs - a.atMs).coerceAtLeast(1L)
                return (a.xFraction + (b.xFraction - a.xFraction) * t) to
                    (a.yFraction + (b.yFraction - a.yFraction) * t)
            }
        }
        return sorted.last().xFraction to sorted.last().yFraction
    }

    /**
     * Turns tapped points into offsetX/offsetY keyframes relative to
     * the layer's anchor, so the MG follows the tapped path.
     */
    fun applyManualTrack(
        scene: MgScene,
        layerId: String,
        points: List<TrackPoint>,
        anchorX: Double,
        anchorY: Double,
    ): MgScene {
        require(points.isNotEmpty()) { "আগে tracking point দাও" }
        var result = withLayerKeyframes(scene, layerId) { frames ->
            frames.filterNot { it.property == "offsetX" || it.property == "offsetY" }
        }
        for (point in points.sortedBy { it.atMs }) {
            val at = point.atMs.coerceIn(0L, scene.durationMs)
            result = upsertKeyframe(
                result, layerId,
                MgKeyframe(at, "offsetX", (point.xFraction - anchorX).coerceIn(-1.5, 1.5)),
            )
            result = upsertKeyframe(
                result, layerId,
                MgKeyframe(at, "offsetY", (point.yFraction - anchorY).coerceIn(-1.5, 1.5)),
            )
        }
        return result
    }

    // ---- Beat markers from amplitude windows ----

    /**
     * Simple onset detection: a window whose RMS jumps well above
     * the recent average is a beat. [windowMs] per amplitude value.
     * Returns beat times in ms, at least [minIntervalMs] apart.
     */
    fun detectBeats(
        amplitudes: List<Double>,
        windowMs: Long = 50L,
        minIntervalMs: Long = 280L,
    ): List<Long> {
        if (amplitudes.size < 8) return emptyList()
        val beats = mutableListOf<Long>()
        var lastBeatMs = -minIntervalMs
        for (i in 4 until amplitudes.size) {
            val recent = amplitudes.subList(i - 4, i).average()
            val current = amplitudes[i]
            val atMs = i * windowMs
            if (current > 0.08 && current > recent * 1.7 + 0.03 &&
                atMs - lastBeatMs >= minIntervalMs
            ) {
                beats += atMs
                lastBeatMs = atMs
            }
        }
        return beats
    }

    // ---- Lottie placeholder: parse info only, not rendered ----

    data class LottieInfo(
        val name: String,
        val layerCount: Int,
        val frameRate: Double,
        val durationMs: Long,
    )

    /** Reads name/layers/fps/duration from Lottie JSON; null if invalid. */
    fun parseLottieInfo(json: String): LottieInfo? = try {
        val root = MiniJsonLike.parse(json) as? Map<*, *> ?: return null
        val layers = (root["layers"] as? List<*>)?.size ?: return null
        val fps = (root["fr"] as? Number)?.toDouble() ?: 30.0
        val inFrame = (root["ip"] as? Number)?.toDouble() ?: 0.0
        val outFrame = (root["op"] as? Number)?.toDouble() ?: inFrame
        LottieInfo(
            name = root["nm"] as? String ?: "Lottie",
            layerCount = layers,
            frameRate = fps,
            durationMs = if (fps > 0) ((outFrame - inFrame) / fps * 1000).toLong() else 0L,
        )
    } catch (e: Exception) {
        null
    }
}

/** Brand kit: colours + logo text + size preset, saved on the phone. */
data class BrandKit(
    val primaryColorArgb: Long = 0xFFFFD54F,
    val secondaryColorArgb: Long = 0xFFFFFFFF,
    val logoText: String = "",
    val fontSizeFraction: Double = 0.06,
) {
    fun toJson(): String =
        "{\"primary\":$primaryColorArgb,\"secondary\":$secondaryColorArgb," +
            "\"logo\":${quote(logoText)},\"size\":$fontSizeFraction}"

    companion object {
        fun fromJson(json: String?): BrandKit? {
            if (json.isNullOrBlank()) return null
            return try {
                val root = MiniJsonLike.parse(json) as? Map<*, *> ?: return null
                BrandKit(
                    primaryColorArgb = (root["primary"] as? Number)?.toLong() ?: 0xFFFFD54F,
                    secondaryColorArgb = (root["secondary"] as? Number)?.toLong()
                        ?: 0xFFFFFFFF,
                    logoText = root["logo"] as? String ?: "",
                    fontSizeFraction = ((root["size"] as? Number)?.toDouble() ?: 0.06)
                        .coerceIn(0.02, 0.15),
                )
            } catch (e: Exception) {
                null
            }
        }

        private fun quote(value: String): String = buildString {
            append('"')
            for (ch in value) {
                when (ch) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\n' -> append("\\n")
                    else -> append(ch)
                }
            }
            append('"')
        }
    }
}

/** Star polygon points (unit box 0..1), pure math for preview+export. */
fun starPoints(points: Int = 5, innerRatio: Double = 0.45): List<Pair<Double, Double>> {
    val result = mutableListOf<Pair<Double, Double>>()
    val total = points * 2
    for (i in 0 until total) {
        val radius = if (i % 2 == 0) 0.5 else 0.5 * innerRatio
        val angle = -Math.PI / 2 + i * Math.PI / points
        result += (0.5 + radius * kotlin.math.cos(angle)) to
            (0.5 + radius * kotlin.math.sin(angle))
    }
    return result
}

/** Sanity helper for tests/UI: values close enough. */
internal fun closeTo(a: Double, b: Double): Boolean = abs(a - b) < 0.0001
