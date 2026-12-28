package com.aivideoeditor.timeline

import kotlin.math.pow

/**
 * Step 13 MG1: original motion-graphics templates (title, lower
 * third, word-highlight subtitles, fade, slide). Ideas only were
 * taken from studying other editors (bottom property panels,
 * preset lists with parameters); all code and templates here are
 * our own. A scene is JSON stored on the overlay clip
 * ([Clip.mgSceneJson]); preview evaluates it per frame with
 * [MgEvaluator], export burns a static frame of it (animated
 * export is step 15).
 *
 * Bengali text is animated by whole word so conjuncts never break;
 * Android/Compose text layout does the shaping.
 */

data class MgParams(
    val templateId: String = MgTemplates.TITLE,
    val text: String = "",
    val subtext: String = "",
    val colorArgb: Long = 0xFFFFFFFF,
    /** "top" | "center" | "bottom" | "lower" */
    val position: String = "center",
    val durationMs: Long = 3_000L,
    /** Step 15 shape template: rect|circle|line|triangle|star. */
    val shapeKind: String = "rect",
    /** Step 15 shape size as fraction of frame height (0.05..0.9). */
    val shapeSizeFraction: Double = 0.28,
    val cornerFraction: Double = 0.08,
    /** Step 15 chart: comma numbers, e.g. "10,25,18" (user data). */
    val chartData: String = "",
    /** Step 15 mask: none|rect|circle. */
    val maskKind: String = "none",
)

data class MgTemplateInfo(
    val id: String,
    val nameBn: String,
    val descriptionBn: String,
    val defaultPosition: String,
    val defaultDurationMs: Long,
)

object MgTemplates {
    const val TITLE = "mg1-title"
    const val LOWER_THIRD = "mg1-lower-third"
    const val WORD_HIGHLIGHT = "mg1-word-highlight"
    const val FADE_TEXT = "mg1-fade-text"
    const val SLIDE_TEXT = "mg1-slide-text"
    // Step 14 advertisement structure templates (user text only;
    // claims/prices are never invented by the app or the AI).
    const val AD_PROBLEM = "mg1-ad-problem"
    const val AD_SOLUTION = "mg1-ad-solution"
    const val AD_CTA = "mg1-ad-cta"
    // Step 15 MG2/MG3 templates (original code).
    const val SHAPE = "mg2-shape"
    const val CHART = "mg3-bar-chart"

    /** Preset list shown in the Graphics panel (parameter panel below it). */
    val all: List<MgTemplateInfo> = listOf(
        MgTemplateInfo(TITLE, "Title (শিরোনাম)", "বড় শিরোনাম, fade + হালকা slide", "center", 3_000L),
        MgTemplateInfo(LOWER_THIRD, "Lower Third (নাম/পরিচিতি)", "নিচে নাম ও পরিচিতি, পাশ থেকে slide", "lower", 4_000L),
        MgTemplateInfo(WORD_HIGHLIGHT, "Word Highlight Subtitle", "শব্দে শব্দে রং বদলে subtitle", "bottom", 3_000L),
        MgTemplateInfo(FADE_TEXT, "Fade Text", "লেখা ধীরে আসে, ধীরে যায়", "center", 3_000L),
        MgTemplateInfo(SLIDE_TEXT, "Slide Text", "লেখা নিচ থেকে উঠে আসে", "bottom", 3_000L),
        MgTemplateInfo(AD_PROBLEM, "Ad: সমস্যা (Problem)", "বিজ্ঞাপনের শুরুতে সমস্যাটা", "center", 3_000L),
        MgTemplateInfo(AD_SOLUTION, "Ad: সমাধান (Solution)", "পণ্য/সেবা কীভাবে সমাধান দেয়", "center", 3_000L),
        MgTemplateInfo(AD_CTA, "Ad: Call to Action", "শেষে বড় করে: এখনই অর্ডার করো (তোমার লেখা)", "center", 3_500L),
        MgTemplateInfo(SHAPE, "Shape (আকৃতি)", "আয়ত/বৃত্ত/লাইন/ত্রিভুজ/তারা, রং ও মাপ বদলানো যায়", "center", 3_000L),
        MgTemplateInfo(CHART, "Bar Chart (গ্রাফ)", "তোমার সংখ্যা থেকে animated বার গ্রাফ", "center", 4_000L),
    )

    fun info(id: String): MgTemplateInfo = all.firstOrNull { it.id == id } ?: all.first()

    private fun anchorY(position: String): Double = when (position) {
        "top" -> 0.16
        "center" -> 0.5
        "lower" -> 0.78
        else -> 0.85 // bottom, above Shorts UI safe area edge
    }

    /** Builds the scene for [params]; keyframes drive fade/slide. */
    fun buildScene(sceneId: String, params: MgParams): MgScene {
        val duration = params.durationMs.coerceAtLeast(500L)
        val fadeIn = minOf(400L, duration / 4)
        val fadeOutStart = duration - minOf(400L, duration / 4)
        val y = anchorY(params.position)
        val layers = mutableListOf<MgLayer>()

        fun fadeKeyframes(): List<MgKeyframe> = listOf(
            MgKeyframe(0L, "opacity", 0.0, MgEasing.EASE_OUT),
            MgKeyframe(fadeIn, "opacity", 1.0, MgEasing.EASE_OUT),
            MgKeyframe(fadeOutStart, "opacity", 1.0, MgEasing.EASE_IN),
            MgKeyframe(duration, "opacity", 0.0, MgEasing.EASE_IN),
        )

        when (params.templateId) {
            LOWER_THIRD -> {
                // Accent bar + name + subtext, sliding in from the left.
                val slide = listOf(
                    MgKeyframe(0L, "offsetX", -0.35, MgEasing.EASE_OUT),
                    MgKeyframe(500L, "offsetX", 0.0, MgEasing.EASE_OUT),
                    MgKeyframe(fadeOutStart, "offsetX", 0.0, MgEasing.EASE_IN),
                    MgKeyframe(duration, "offsetX", -0.35, MgEasing.EASE_IN),
                )
                layers += MgShapeLayer(
                    id = "bar", shape = "rect", colorArgb = params.colorArgb,
                    xFraction = 0.06, yFraction = y - 0.055,
                    widthFraction = 0.012, heightFraction = 0.11,
                    keyframes = fadeKeyframes() + slide,
                )
                layers += MgTextLayer(
                    id = "name", text = params.text, sizeFraction = 0.055,
                    colorArgb = params.colorArgb, anchorXFraction = 0.10,
                    anchorYFraction = y - 0.02, animateByWord = false,
                    keyframes = fadeKeyframes() + slide,
                )
                if (params.subtext.isNotBlank()) {
                    layers += MgTextLayer(
                        id = "sub", text = params.subtext, sizeFraction = 0.038,
                        colorArgb = params.colorArgb, anchorXFraction = 0.10,
                        anchorYFraction = y + 0.035, animateByWord = false,
                        keyframes = fadeKeyframes() + slide,
                    )
                }
            }
            WORD_HIGHLIGHT -> {
                layers += MgTextLayer(
                    id = "words", text = params.text, sizeFraction = 0.06,
                    colorArgb = params.colorArgb, anchorXFraction = 0.5,
                    anchorYFraction = y, animateByWord = true,
                    keyframes = fadeKeyframes(),
                )
            }
            SLIDE_TEXT -> {
                val rise = listOf(
                    MgKeyframe(0L, "offsetY", 0.08, MgEasing.EASE_OUT),
                    MgKeyframe(600L, "offsetY", 0.0, MgEasing.EASE_OUT),
                    MgKeyframe(fadeOutStart, "offsetY", 0.0, MgEasing.EASE_IN),
                    MgKeyframe(duration, "offsetY", 0.08, MgEasing.EASE_IN),
                )
                layers += MgTextLayer(
                    id = "main", text = params.text, sizeFraction = 0.06,
                    colorArgb = params.colorArgb, anchorXFraction = 0.5,
                    anchorYFraction = y, animateByWord = false,
                    keyframes = fadeKeyframes() + rise,
                )
                if (params.subtext.isNotBlank()) {
                    layers += MgTextLayer(
                        id = "sub", text = params.subtext, sizeFraction = 0.04,
                        colorArgb = params.colorArgb, anchorXFraction = 0.5,
                        anchorYFraction = y + 0.07, animateByWord = false,
                        keyframes = fadeKeyframes() + rise,
                    )
                }
            }
            SHAPE -> {
                val size = params.shapeSizeFraction.coerceIn(0.05, 0.9)
                layers += MgShapeLayer(
                    id = "shape", shape = params.shapeKind,
                    colorArgb = params.colorArgb,
                    xFraction = 0.5 - size / 2, yFraction = y - size / 2,
                    widthFraction = size,
                    heightFraction = if (params.shapeKind == "line") 0.02 else size,
                    cornerFraction = params.cornerFraction,
                    keyframes = fadeKeyframes(),
                )
                if (params.text.isNotBlank()) {
                    layers += MgTextLayer(
                        id = "main", text = params.text, sizeFraction = 0.05,
                        colorArgb = 0xFFFFFFFF, anchorXFraction = 0.5,
                        anchorYFraction = y, animateByWord = false,
                        keyframes = fadeKeyframes(),
                    )
                }
            }
            CHART -> {
                val values = Mg2.parseChartData(params.chartData)
                val maxValue = values.maxOrNull()?.coerceAtLeast(0.001) ?: 1.0
                if (params.text.isNotBlank()) {
                    layers += MgTextLayer(
                        id = "title", text = params.text, sizeFraction = 0.055,
                        colorArgb = params.colorArgb, anchorXFraction = 0.5,
                        anchorYFraction = 0.16, animateByWord = false,
                        keyframes = fadeKeyframes(),
                    )
                }
                val baseY = 0.82
                val slot = if (values.isEmpty()) 0.1 else 0.76 / values.size
                values.forEachIndexed { index, value ->
                    val barHeight = 0.55 * (value / maxValue)
                    layers += MgShapeLayer(
                        id = "bar-$index", shape = "rect",
                        colorArgb = params.colorArgb,
                        xFraction = 0.12 + index * slot + slot * 0.15,
                        yFraction = baseY - barHeight,
                        widthFraction = slot * 0.7,
                        heightFraction = barHeight,
                        cornerFraction = 0.04,
                        keyframes = listOf(
                            MgKeyframe(0L, "grow", 0.0, MgEasing.EASE_OUT),
                            MgKeyframe(
                                minOf(duration, 500L + index * 180L),
                                "grow", 1.0, MgEasing.EASE_OUT,
                            ),
                            MgKeyframe(fadeOutStart, "opacity", 1.0, MgEasing.EASE_IN),
                            MgKeyframe(duration, "opacity", 0.0, MgEasing.EASE_IN),
                        ),
                    )
                    layers += MgTextLayer(
                        id = "val-$index",
                        text = if (value % 1.0 == 0.0) value.toInt().toString()
                        else value.toString(),
                        sizeFraction = 0.035, colorArgb = params.colorArgb,
                        anchorXFraction = 0.12 + index * slot + slot / 2,
                        anchorYFraction = baseY + 0.045, animateByWord = false,
                        keyframes = fadeKeyframes(),
                    )
                }
            }
            else -> { // TITLE and FADE_TEXT
                val size = if (params.templateId == TITLE || params.templateId == AD_CTA) 0.085 else 0.06
                val drift = if (params.templateId == TITLE) {
                    listOf(
                        MgKeyframe(0L, "offsetY", 0.03, MgEasing.EASE_OUT),
                        MgKeyframe(700L, "offsetY", 0.0, MgEasing.EASE_OUT),
                    )
                } else {
                    emptyList()
                }
                layers += MgTextLayer(
                    id = "main", text = params.text, sizeFraction = size,
                    colorArgb = params.colorArgb, anchorXFraction = 0.5,
                    anchorYFraction = y, animateByWord = false,
                    keyframes = fadeKeyframes() + drift,
                )
                if (params.subtext.isNotBlank()) {
                    layers += MgTextLayer(
                        id = "sub", text = params.subtext, sizeFraction = 0.042,
                        colorArgb = params.colorArgb, anchorXFraction = 0.5,
                        anchorYFraction = y + 0.09, animateByWord = false,
                        keyframes = fadeKeyframes() + drift,
                    )
                }
            }
        }
        return MgScene(
            id = sceneId,
            templateId = params.templateId,
            durationMs = duration,
            layers = layers,
            maskKind = params.maskKind,
        )
    }
}

/** Evaluated state of one layer at one moment (fractions of frame). */
data class MgLayerState(
    val layer: MgLayer,
    val opacity: Double,
    val offsetXFraction: Double,
    val offsetYFraction: Double,
    val scale: Double,
    /** Step 15: rotation degrees + chart-bar grow factor 0..1. */
    val rotationDegrees: Double = 0.0,
    val grow: Double = 1.0,
)

/** Pure-Kotlin keyframe evaluation shared by preview (and tests). */
object MgEvaluator {

    fun easingValue(easing: MgEasing, t: Double): Double {
        val x = t.coerceIn(0.0, 1.0)
        return when (easing) {
            MgEasing.LINEAR -> x
            MgEasing.EASE_IN -> x * x
            MgEasing.EASE_OUT -> 1.0 - (1.0 - x).pow(2)
            MgEasing.EASE_IN_OUT -> if (x < 0.5) 2.0 * x * x else 1.0 - ((-2.0 * x + 2.0).pow(2)) / 2.0
            MgEasing.BOUNCE -> Mg2.bounce(x)
        }
    }

    /** Interpolates one property; before/after the ends it holds. */
    fun propertyAt(keyframes: List<MgKeyframe>, property: String, atMs: Long, default: Double): Double {
        val frames = keyframes.filter { it.property == property }.sortedBy { it.atMs }
        if (frames.isEmpty()) return default
        if (atMs <= frames.first().atMs) return frames.first().value
        if (atMs >= frames.last().atMs) return frames.last().value
        for (i in 0 until frames.size - 1) {
            val a = frames[i]
            val b = frames[i + 1]
            if (atMs in a.atMs..b.atMs) {
                val span = (b.atMs - a.atMs).coerceAtLeast(1L)
                val t = (atMs - a.atMs).toDouble() / span
                return a.value + (b.value - a.value) * easingValue(b.easing, t)
            }
        }
        return frames.last().value
    }

    fun evaluate(scene: MgScene, atMs: Long): List<MgLayerState> =
        scene.layers.map { layer ->
            MgLayerState(
                layer = layer,
                opacity = propertyAt(layer.keyframes, "opacity", atMs, 1.0).coerceIn(0.0, 1.0),
                offsetXFraction = propertyAt(layer.keyframes, "offsetX", atMs, 0.0),
                offsetYFraction = propertyAt(layer.keyframes, "offsetY", atMs, 0.0),
                scale = propertyAt(layer.keyframes, "scale", atMs, 1.0),
                rotationDegrees = propertyAt(layer.keyframes, "rotation", atMs, 0.0),
                grow = propertyAt(layer.keyframes, "grow", atMs, 1.0).coerceIn(0.0, 1.0),
            )
        }

    /** Words split on whitespace; whole words keep Bengali conjuncts intact. */
    fun words(text: String): List<String> =
        text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    /**
     * Index of the word being spoken at [atMs] inside a clip of
     * [durationMs], spread evenly (real word timings come from ASR
     * captionWords when available). -1 when there are no words.
     */
    fun activeWordIndex(text: String, atMs: Long, durationMs: Long): Int {
        val count = words(text).size
        if (count == 0 || durationMs <= 0L) return -1
        val fraction = (atMs.toDouble() / durationMs).coerceIn(0.0, 0.999)
        return (fraction * count).toInt().coerceIn(0, count - 1)
    }
}

/**
 * Scene JSON encode/decode (pure Kotlin, no org.json so core stays
 * Android-free and unit-testable). Params are stored alongside the
 * scene so the Graphics panel can re-open and edit them.
 */
object MgSceneJson {

    fun encode(scene: MgScene, params: MgParams): String = buildString {
        append("{")
        append("\"version\":").append(scene.version).append(',')
        append("\"id\":").append(quote(scene.id)).append(',')
        append("\"templateId\":").append(quote(scene.templateId)).append(',')
        append("\"durationMs\":").append(scene.durationMs).append(',')
        append("\"params\":{")
        append("\"templateId\":").append(quote(params.templateId)).append(',')
        append("\"text\":").append(quote(params.text)).append(',')
        append("\"subtext\":").append(quote(params.subtext)).append(',')
        append("\"colorArgb\":").append(params.colorArgb).append(',')
        append("\"position\":").append(quote(params.position)).append(',')
        append("\"durationMs\":").append(params.durationMs).append(',')
        append("\"shapeKind\":").append(quote(params.shapeKind)).append(',')
        append("\"shapeSizeFraction\":").append(params.shapeSizeFraction).append(',')
        append("\"cornerFraction\":").append(params.cornerFraction).append(',')
        append("\"chartData\":").append(quote(params.chartData)).append(',')
        append("\"maskKind\":").append(quote(params.maskKind))
        append("},")
        append("\"maskKind\":").append(quote(scene.maskKind)).append(',')
        append("\"cameraKeyframes\":[")
        scene.cameraKeyframes.forEachIndexed { index, frame ->
            if (index > 0) append(',')
            append("{\"atMs\":").append(frame.atMs)
            append(",\"property\":").append(quote(frame.property))
            append(",\"value\":").append(frame.value)
            append(",\"easing\":").append(quote(frame.easing.name))
            append('}')
        }
        append("],\"layers\":[")
        scene.layers.forEachIndexed { index, layer ->
            if (index > 0) append(',')
            append(encodeLayer(layer))
        }
        append("]}")
    }

    private fun encodeLayer(layer: MgLayer): String = buildString {
        append("{")
        when (layer) {
            is MgTextLayer -> {
                append("\"kind\":\"text\",")
                append("\"text\":").append(quote(layer.text)).append(',')
                append("\"sizeFraction\":").append(layer.sizeFraction).append(',')
                append("\"colorArgb\":").append(layer.colorArgb).append(',')
                append("\"anchorXFraction\":").append(layer.anchorXFraction).append(',')
                append("\"anchorYFraction\":").append(layer.anchorYFraction).append(',')
                append("\"animateByWord\":").append(layer.animateByWord).append(',')
            }
            is MgShapeLayer -> {
                append("\"kind\":\"shape\",")
                append("\"shape\":").append(quote(layer.shape)).append(',')
                append("\"colorArgb\":").append(layer.colorArgb).append(',')
                append("\"xFraction\":").append(layer.xFraction).append(',')
                append("\"yFraction\":").append(layer.yFraction).append(',')
                append("\"widthFraction\":").append(layer.widthFraction).append(',')
                append("\"heightFraction\":").append(layer.heightFraction).append(',')
                append("\"cornerFraction\":").append(layer.cornerFraction).append(',')
            }
            is MgImageLayer -> {
                append("\"kind\":\"image\",\"sourceId\":").append(quote(layer.sourceId)).append(',')
                append("\"xFraction\":").append(layer.xFraction).append(',')
                append("\"yFraction\":").append(layer.yFraction).append(',')
                append("\"widthFraction\":").append(layer.widthFraction).append(',')
                append("\"heightFraction\":").append(layer.heightFraction).append(',')
            }
            is MgLottieLayer -> {
                append("\"kind\":\"lottie\",\"sourceId\":").append(quote(layer.sourceId)).append(',')
                append("\"xFraction\":").append(layer.xFraction).append(',')
                append("\"yFraction\":").append(layer.yFraction).append(',')
                append("\"widthFraction\":").append(layer.widthFraction).append(',')
                append("\"heightFraction\":").append(layer.heightFraction).append(',')
            }
        }
        append("\"id\":").append(quote(layer.id)).append(',')
        append("\"keyframes\":[")
        layer.keyframes.forEachIndexed { index, frame ->
            if (index > 0) append(',')
            append("{\"atMs\":").append(frame.atMs)
            append(",\"property\":").append(quote(frame.property))
            append(",\"value\":").append(frame.value)
            append(",\"easing\":").append(quote(frame.easing.name))
            append('}')
        }
        append("]}")
    }

    private fun quote(value: String): String = buildString {
        append('"')
        for (ch in value) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
        append('"')
    }

    /** Returns scene+params, or null when the JSON is not a valid scene. */
    fun decode(json: String?): Pair<MgScene, MgParams>? {
        if (json.isNullOrBlank()) return null
        return try {
            val root = MiniJsonLike.parse(json) as? Map<*, *> ?: return null
            val paramsMap = root["params"] as? Map<*, *>
            val params = MgParams(
                templateId = paramsMap?.get("templateId") as? String
                    ?: root["templateId"] as? String ?: MgTemplates.TITLE,
                text = paramsMap?.get("text") as? String ?: "",
                subtext = paramsMap?.get("subtext") as? String ?: "",
                colorArgb = (paramsMap?.get("colorArgb") as? Number)?.toLong() ?: 0xFFFFFFFF,
                position = paramsMap?.get("position") as? String ?: "center",
                durationMs = (paramsMap?.get("durationMs") as? Number)?.toLong() ?: 3_000L,
                shapeKind = paramsMap?.get("shapeKind") as? String ?: "rect",
                shapeSizeFraction = (paramsMap?.get("shapeSizeFraction") as? Number)
                    ?.toDouble() ?: 0.28,
                cornerFraction = (paramsMap?.get("cornerFraction") as? Number)
                    ?.toDouble() ?: 0.08,
                chartData = paramsMap?.get("chartData") as? String ?: "",
                maskKind = paramsMap?.get("maskKind") as? String ?: "none",
            )
            val layers = (root["layers"] as? List<*>)?.mapNotNull { raw ->
                val m = raw as? Map<*, *> ?: return@mapNotNull null
                val keyframes = (m["keyframes"] as? List<*>)?.mapNotNull { kRaw ->
                    val k = kRaw as? Map<*, *> ?: return@mapNotNull null
                    MgKeyframe(
                        atMs = (k["atMs"] as? Number)?.toLong() ?: 0L,
                        property = k["property"] as? String ?: "opacity",
                        value = (k["value"] as? Number)?.toDouble() ?: 0.0,
                        easing = runCatching {
                            MgEasing.valueOf(k["easing"] as? String ?: "EASE_IN_OUT")
                        }.getOrDefault(MgEasing.EASE_IN_OUT),
                    )
                } ?: emptyList()
                val id = m["id"] as? String ?: "layer"
                when (m["kind"] as? String) {
                    "text" -> MgTextLayer(
                        id = id,
                        text = m["text"] as? String ?: "",
                        sizeFraction = (m["sizeFraction"] as? Number)?.toDouble() ?: 0.06,
                        colorArgb = (m["colorArgb"] as? Number)?.toLong() ?: 0xFFFFFFFF,
                        anchorXFraction = (m["anchorXFraction"] as? Number)?.toDouble() ?: 0.5,
                        anchorYFraction = (m["anchorYFraction"] as? Number)?.toDouble() ?: 0.85,
                        animateByWord = m["animateByWord"] as? Boolean ?: true,
                        keyframes = keyframes,
                    )
                    "shape" -> MgShapeLayer(
                        id = id,
                        shape = m["shape"] as? String ?: "rect",
                        colorArgb = (m["colorArgb"] as? Number)?.toLong() ?: 0xFFFFFFFF,
                        xFraction = (m["xFraction"] as? Number)?.toDouble() ?: 0.0,
                        yFraction = (m["yFraction"] as? Number)?.toDouble() ?: 0.0,
                        widthFraction = (m["widthFraction"] as? Number)?.toDouble() ?: 0.1,
                        heightFraction = (m["heightFraction"] as? Number)?.toDouble() ?: 0.1,
                        cornerFraction = (m["cornerFraction"] as? Number)?.toDouble() ?: 0.08,
                        keyframes = keyframes,
                    )
                    "lottie" -> MgLottieLayer(
                        id = id,
                        sourceId = m["sourceId"] as? String ?: "",
                        xFraction = (m["xFraction"] as? Number)?.toDouble() ?: 0.25,
                        yFraction = (m["yFraction"] as? Number)?.toDouble() ?: 0.25,
                        widthFraction = (m["widthFraction"] as? Number)?.toDouble() ?: 0.5,
                        heightFraction = (m["heightFraction"] as? Number)?.toDouble() ?: 0.5,
                        keyframes = keyframes,
                    )
                    else -> null
                }
            } ?: emptyList()
            val scene = MgScene(
                id = root["id"] as? String ?: "scene",
                version = (root["version"] as? Number)?.toInt() ?: MG_FORMAT_VERSION,
                templateId = root["templateId"] as? String ?: params.templateId,
                durationMs = (root["durationMs"] as? Number)?.toLong() ?: params.durationMs,
                layers = layers,
                maskKind = root["maskKind"] as? String ?: params.maskKind,
                cameraKeyframes = (root["cameraKeyframes"] as? List<*>)
                    ?.mapNotNull { kRaw ->
                        val k = kRaw as? Map<*, *> ?: return@mapNotNull null
                        MgKeyframe(
                            atMs = (k["atMs"] as? Number)?.toLong() ?: 0L,
                            property = k["property"] as? String ?: "scale",
                            value = (k["value"] as? Number)?.toDouble() ?: 1.0,
                            easing = runCatching {
                                MgEasing.valueOf(k["easing"] as? String ?: "EASE_IN_OUT")
                            }.getOrDefault(MgEasing.EASE_IN_OUT),
                        )
                    } ?: emptyList(),
            )
            scene to params
        } catch (e: Exception) {
            null
        }
    }
}

/** Minimal JSON parser for core (agent module has its own MiniJson). */
internal object MiniJsonLike {
    fun parse(text: String): Any? {
        val parser = Parser(text)
        val value = parser.value()
        parser.skipWs()
        require(parser.atEnd()) { "trailing characters" }
        return value
    }

    private class Parser(private val text: String) {
        private var pos = 0
        fun atEnd(): Boolean = pos >= text.length
        fun skipWs() {
            while (pos < text.length && text[pos].isWhitespace()) pos++
        }

        fun value(): Any? {
            skipWs()
            if (pos >= text.length) throw IllegalArgumentException("empty")
            return when (text[pos]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> string()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> number()
            }
        }

        private fun literal(word: String, result: Any?): Any? {
            require(text.startsWith(word, pos)) { "bad literal" }
            pos += word.length
            return result
        }

        private fun obj(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            pos++ // {
            skipWs()
            if (pos < text.length && text[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                val key = string()
                skipWs()
                require(pos < text.length && text[pos] == ':') { "expected :" }
                pos++
                map[key] = value()
                skipWs()
                if (pos < text.length && text[pos] == ',') {
                    pos++
                } else if (pos < text.length && text[pos] == '}') {
                    pos++
                    return map
                } else {
                    throw IllegalArgumentException("expected , or }")
                }
            }
        }

        private fun arr(): List<Any?> {
            val list = mutableListOf<Any?>()
            pos++ // [
            skipWs()
            if (pos < text.length && text[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list += value()
                skipWs()
                if (pos < text.length && text[pos] == ',') {
                    pos++
                } else if (pos < text.length && text[pos] == ']') {
                    pos++
                    return list
                } else {
                    throw IllegalArgumentException("expected , or ]")
                }
            }
        }

        private fun string(): String {
            require(pos < text.length && text[pos] == '"') { "expected string" }
            pos++
            val sb = StringBuilder()
            while (pos < text.length) {
                val ch = text[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= text.length) break
                        when (val esc = text[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                require(pos + 4 <= text.length) { "bad unicode" }
                                sb.append(text.substring(pos, pos + 4).toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("unterminated string")
        }

        private fun number(): Double {
            val start = pos
            while (pos < text.length && text[pos] in "-+0123456789.eE") pos++
            require(pos > start) { "bad number" }
            return text.substring(start, pos).toDouble()
        }
    }
}
