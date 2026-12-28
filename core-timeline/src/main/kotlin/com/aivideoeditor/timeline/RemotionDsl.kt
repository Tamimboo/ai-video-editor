package com.aivideoeditor.timeline

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Remotion-inspired programmatic composition engine for :core-timeline.
 *
 * Implements frame-based deterministic evaluation:
 * - [RemotionComposition]: fps, widthPx, heightPx, durationInFrames, sequences
 * - [RemotionSequence]: fromFrame, durationInFrames, layer definition, animations
 * - [RemotionMath.interpolate]: piecewise linear interpolation with clamp/extend & easing
 * - [RemotionMath.spring]: damped harmonic oscillator physics (damping, stiffness, mass)
 * - [RemotionCompiler.compileToMgScene]: compiles a code/DSL composition into an [MgScene]
 *   so both ExoPlayer preview and Media3 Transformer export render it identically.
 */

enum class ExtrapolateMode { CLAMP, EXTEND }

data class SpringConfig(
    val damping: Double = 10.0,
    val stiffness: Double = 100.0,
    val mass: Double = 1.0,
)

enum class RemotionAnimKind { INTERPOLATE, SPRING }

data class RemotionAnim(
    val property: String,
    val kind: RemotionAnimKind = RemotionAnimKind.INTERPOLATE,
    val inputFrames: List<Double> = listOf(0.0, 30.0),
    val outputValues: List<Double> = listOf(0.0, 1.0),
    val extrapolateLeft: ExtrapolateMode = ExtrapolateMode.CLAMP,
    val extrapolateRight: ExtrapolateMode = ExtrapolateMode.CLAMP,
    val easing: MgEasing = MgEasing.EASE_IN_OUT,
    val springConfig: SpringConfig = SpringConfig(),
)

data class RemotionSequence(
    val id: String,
    val name: String = "Layer",
    val fromFrame: Int = 0,
    val durationInFrames: Int = 90,
    /** "text" | "shape" */
    val layerType: String = "text",
    val text: String = "",
    val shapeKind: String = "rect",
    val colorArgb: Long = 0xFFFFFFFF,
    val xFraction: Double = 0.5,
    val yFraction: Double = 0.5,
    val widthFraction: Double = 0.35,
    val heightFraction: Double = 0.16,
    val sizeFraction: Double = 0.065,
    val cornerFraction: Double = 0.10,
    val animateByWord: Boolean = true,
    val animations: List<RemotionAnim> = emptyList(),
)

data class RemotionComposition(
    val id: String = "remotion-comp",
    val name: String = "Code Composition",
    val widthPx: Int = 1920,
    val heightPx: Int = 1080,
    val fps: Int = 30,
    val durationInFrames: Int = 90,
    val maskKind: String = "none",
    val sequences: List<RemotionSequence> = emptyList(),
) {
    val durationMs: Long
        get() = ((durationInFrames.coerceAtLeast(1) * 1000L) / fps.coerceAtLeast(1))
}

object RemotionMath {

    fun applyEasing(t: Double, easing: MgEasing): Double {
        val x = t.coerceIn(0.0, 1.0)
        return when (easing) {
            MgEasing.LINEAR -> x
            MgEasing.EASE_IN -> x * x
            MgEasing.EASE_OUT -> 1.0 - (1.0 - x) * (1.0 - x)
            MgEasing.EASE_IN_OUT ->
                if (x < 0.5) 2.0 * x * x else 1.0 - (-2.0 * x + 2.0).pow(2) / 2.0
            MgEasing.BOUNCE -> Mg2.bounce(x)
        }
    }

    /**
     * Remotion-style piecewise interpolation across [inputRange] -> [outputRange].
     */
    fun interpolate(
        frame: Double,
        inputRange: List<Double>,
        outputRange: List<Double>,
        extrapolateLeft: ExtrapolateMode = ExtrapolateMode.CLAMP,
        extrapolateRight: ExtrapolateMode = ExtrapolateMode.CLAMP,
        easing: MgEasing = MgEasing.LINEAR,
    ): Double {
        if (inputRange.isEmpty() || outputRange.isEmpty()) return 0.0
        val count = minOf(inputRange.size, outputRange.size)
        if (count == 1) return outputRange[0]

        if (frame <= inputRange[0]) {
            if (extrapolateLeft == ExtrapolateMode.CLAMP) return outputRange[0]
            val dx = inputRange[1] - inputRange[0]
            if (dx == 0.0) return outputRange[0]
            val slope = (outputRange[1] - outputRange[0]) / dx
            return outputRange[0] + slope * (frame - inputRange[0])
        }

        val last = count - 1
        if (frame >= inputRange[last]) {
            if (extrapolateRight == ExtrapolateMode.CLAMP) return outputRange[last]
            val dx = inputRange[last] - inputRange[last - 1]
            if (dx == 0.0) return outputRange[last]
            val slope = (outputRange[last] - outputRange[last - 1]) / dx
            return outputRange[last] + slope * (frame - inputRange[last])
        }

        var idx = 0
        for (i in 0 until last) {
            if (frame >= inputRange[i] && frame <= inputRange[i + 1]) {
                idx = i
                break
            }
        }
        val inStart = inputRange[idx]
        val inEnd = inputRange[idx + 1]
        val outStart = outputRange[idx]
        val outEnd = outputRange[idx + 1]
        val span = inEnd - inStart
        if (span <= 0.0) return outEnd
        val rawT = (frame - inStart) / span
        val easedT = applyEasing(rawT, easing)
        return outStart + (outEnd - outStart) * easedT
    }

    /**
     * Damped harmonic oscillator spring (0 -> 1) matching Remotion's spring().
     */
    fun spring(
        frame: Double,
        fps: Int = 30,
        config: SpringConfig = SpringConfig(),
    ): Double {
        if (frame <= 0.0) return 0.0
        val t = frame / fps.coerceAtLeast(1).toDouble()
        val m = config.mass.coerceAtLeast(0.01)
        val k = config.stiffness.coerceAtLeast(0.1)
        val c = config.damping.coerceAtLeast(0.0)

        val omega0 = sqrt(k / m)
        val zeta = c / (2.0 * sqrt(k * m))

        val value = when {
            zeta < 1.0 -> {
                val omegaD = omega0 * sqrt(1.0 - zeta * zeta)
                val envelope = exp(-zeta * omega0 * t)
                1.0 - envelope * (cos(omegaD * t) + (zeta * omega0 / omegaD) * sin(omegaD * t))
            }
            zeta == 1.0 -> {
                val envelope = exp(-omega0 * t)
                1.0 - envelope * (1.0 + omega0 * t)
            }
            else -> {
                val gamma = omega0 * sqrt(zeta * zeta - 1.0)
                val r1 = -zeta * omega0 + gamma
                val r2 = -zeta * omega0 - gamma
                val c1 = r2 / (r2 - r1)
                val c2 = -r1 / (r2 - r1)
                1.0 - (c1 * exp(r1 * t) + c2 * exp(r2 * t))
            }
        }
        return value.coerceIn(-0.5, 2.0)
    }

    /** Evaluates a single [RemotionAnim] at a sequence-local [localFrame]. */
    fun evaluateAnim(anim: RemotionAnim, localFrame: Double, fps: Int): Double {
        return when (anim.kind) {
            RemotionAnimKind.INTERPOLATE -> interpolate(
                frame = localFrame,
                inputRange = anim.inputFrames,
                outputRange = anim.outputValues,
                extrapolateLeft = anim.extrapolateLeft,
                extrapolateRight = anim.extrapolateRight,
                easing = anim.easing,
            )
            RemotionAnimKind.SPRING -> {
                val s = spring(localFrame, fps, anim.springConfig)
                val from = anim.outputValues.firstOrNull() ?: 0.0
                val to = anim.outputValues.lastOrNull() ?: 1.0
                from + (to - from) * s
            }
        }
    }
}

object RemotionCompiler {

    /**
     * Compiles a [RemotionComposition] into an [MgScene] by sampling each
     * sequence's animations into [MgKeyframe]s so Preview and Export share one path.
     */
    fun compileToMgScene(comp: RemotionComposition): MgScene {
        val fps = comp.fps.coerceAtLeast(1)
        val durationMs = comp.durationMs
        val layers = comp.sequences.map { seq ->
            val keyframes = compileSequenceKeyframes(seq, fps, durationMs)
            if (seq.layerType == "shape") {
                MgShapeLayer(
                    id = seq.id,
                    shape = seq.shapeKind,
                    colorArgb = seq.colorArgb,
                    xFraction = seq.xFraction,
                    yFraction = seq.yFraction,
                    widthFraction = seq.widthFraction,
                    heightFraction = seq.heightFraction,
                    cornerFraction = seq.cornerFraction,
                    keyframes = keyframes,
                )
            } else {
                MgTextLayer(
                    id = seq.id,
                    text = seq.text.ifBlank { seq.name },
                    sizeFraction = seq.sizeFraction,
                    colorArgb = seq.colorArgb,
                    anchorXFraction = seq.xFraction,
                    anchorYFraction = seq.yFraction,
                    animateByWord = seq.animateByWord,
                    keyframes = keyframes,
                )
            }
        }
        return MgScene(
            id = comp.id,
            version = MG_FORMAT_VERSION,
            templateId = "remotion-dsl",
            durationMs = durationMs,
            layers = layers,
            maskKind = comp.maskKind,
        )
    }

    private fun compileSequenceKeyframes(
        seq: RemotionSequence,
        fps: Int,
        totalDurationMs: Long,
    ): List<MgKeyframe> {
        val out = mutableListOf<MgKeyframe>()
        val seqStartMs = (seq.fromFrame.coerceAtLeast(0) * 1000L) / fps
        val seqDurFrames = seq.durationInFrames.coerceAtLeast(1)
        val seqEndMs = ((seq.fromFrame + seqDurFrames) * 1000L) / fps

        // Hide before sequence starts if fromFrame > 0 and no explicit opacity anim covers it.
        val hasOpacity = seq.animations.any { it.property == "opacity" }
        if (!hasOpacity && seq.fromFrame > 0) {
            out += MgKeyframe(0L, "opacity", 0.0, MgEasing.LINEAR)
            out += MgKeyframe((seqStartMs - 1).coerceAtLeast(0L), "opacity", 0.0, MgEasing.LINEAR)
            out += MgKeyframe(seqStartMs, "opacity", 1.0, MgEasing.LINEAR)
            if (seqEndMs < totalDurationMs) {
                out += MgKeyframe(seqEndMs, "opacity", 1.0, MgEasing.LINEAR)
                out += MgKeyframe((seqEndMs + 1).coerceAtMost(totalDurationMs), "opacity", 0.0, MgEasing.LINEAR)
            }
        }

        for (anim in seq.animations) {
            when (anim.kind) {
                RemotionAnimKind.INTERPOLATE -> {
                    val count = minOf(anim.inputFrames.size, anim.outputValues.size)
                    for (i in 0 until count) {
                        val absFrame = seq.fromFrame + anim.inputFrames[i]
                        val atMs = ((absFrame * 1000.0) / fps).toLong().coerceIn(0L, totalDurationMs)
                        out += MgKeyframe(
                            atMs = atMs,
                            property = anim.property,
                            value = anim.outputValues[i],
                            easing = anim.easing,
                        )
                    }
                }
                RemotionAnimKind.SPRING -> {
                    // Sample spring into 8 keyframes over the first 45 frames (or seq duration).
                    val sampleFrames = minOf(45, seqDurFrames)
                    val steps = 8
                    for (s in 0..steps) {
                        val localF = (sampleFrames.toDouble() * s) / steps
                        val absFrame = seq.fromFrame + localF
                        val atMs = ((absFrame * 1000.0) / fps).toLong().coerceIn(0L, totalDurationMs)
                        val v = RemotionMath.evaluateAnim(anim, localF, fps)
                        out += MgKeyframe(
                            atMs = atMs,
                            property = anim.property,
                            value = v,
                            easing = MgEasing.LINEAR,
                        )
                    }
                }
            }
        }
        return out.sortedBy { it.atMs }
    }

    fun toDslJson(comp: RemotionComposition): String {
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"id\": \"${esc(comp.id)}\",\n")
        sb.append("  \"name\": \"${esc(comp.name)}\",\n")
        sb.append("  \"fps\": ${comp.fps},\n")
        sb.append("  \"durationInFrames\": ${comp.durationInFrames},\n")
        sb.append("  \"widthPx\": ${comp.widthPx},\n")
        sb.append("  \"heightPx\": ${comp.heightPx},\n")
        sb.append("  \"maskKind\": \"${esc(comp.maskKind)}\",\n")
        sb.append("  \"sequences\": [\n")
        comp.sequences.forEachIndexed { idx, seq ->
            sb.append("    {\n")
            sb.append("      \"id\": \"${esc(seq.id)}\",\n")
            sb.append("      \"name\": \"${esc(seq.name)}\",\n")
            sb.append("      \"fromFrame\": ${seq.fromFrame},\n")
            sb.append("      \"durationInFrames\": ${seq.durationInFrames},\n")
            sb.append("      \"layerType\": \"${esc(seq.layerType)}\",\n")
            sb.append("      \"text\": \"${esc(seq.text)}\",\n")
            sb.append("      \"shapeKind\": \"${esc(seq.shapeKind)}\",\n")
            sb.append("      \"colorHex\": \"#${(seq.colorArgb and 0xFFFFFFFFL).toString(16).padStart(8, '0').uppercase()}\",\n")
            sb.append("      \"x\": ${seq.xFraction},\n")
            sb.append("      \"y\": ${seq.yFraction},\n")
            sb.append("      \"width\": ${seq.widthFraction},\n")
            sb.append("      \"height\": ${seq.heightFraction},\n")
            sb.append("      \"size\": ${seq.sizeFraction},\n")
            sb.append("      \"animations\": [\n")
            seq.animations.forEachIndexed { aIdx, anim ->
                sb.append("        {\n")
                sb.append("          \"property\": \"${esc(anim.property)}\",\n")
                sb.append("          \"kind\": \"${anim.kind.name.lowercase()}\",\n")
                sb.append("          \"inputFrames\": [${anim.inputFrames.joinToString(", ")}],\n")
                sb.append("          \"outputValues\": [${anim.outputValues.joinToString(", ")}],\n")
                sb.append("          \"easing\": \"${anim.easing.name}\",\n")
                sb.append("          \"damping\": ${anim.springConfig.damping},\n")
                sb.append("          \"stiffness\": ${anim.springConfig.stiffness},\n")
                sb.append("          \"mass\": ${anim.springConfig.mass}\n")
                sb.append("        }${if (aIdx < seq.animations.lastIndex) "," else ""}\n")
            }
            sb.append("      ]\n")
            sb.append("    }${if (idx < comp.sequences.lastIndex) "," else ""}\n")
        }
        sb.append("  ]\n")
        sb.append("}")
        return sb.toString()
    }

    fun parseDslJson(json: String): RemotionComposition {
        val root = TinyJson.parseObject(json)
        val seqList = (root["sequences"] as? List<*>)?.mapNotNull { item ->
            val obj = item as? Map<*, *> ?: return@mapNotNull null
            val anims = (obj["animations"] as? List<*>)?.mapNotNull { aItem ->
                val aObj = aItem as? Map<*, *> ?: return@mapNotNull null
                val kindStr = (aObj["kind"] as? String)?.uppercase() ?: "INTERPOLATE"
                val easingStr = (aObj["easing"] as? String)?.uppercase() ?: "EASE_IN_OUT"
                RemotionAnim(
                    property = (aObj["property"] as? String) ?: "opacity",
                    kind = runCatching { RemotionAnimKind.valueOf(kindStr) }
                        .getOrDefault(RemotionAnimKind.INTERPOLATE),
                    inputFrames = numList(aObj["inputFrames"], listOf(0.0, 30.0)),
                    outputValues = numList(aObj["outputValues"], listOf(0.0, 1.0)),
                    easing = runCatching { MgEasing.valueOf(easingStr) }
                        .getOrDefault(MgEasing.EASE_IN_OUT),
                    springConfig = SpringConfig(
                        damping = num(aObj["damping"], 10.0),
                        stiffness = num(aObj["stiffness"], 100.0),
                        mass = num(aObj["mass"], 1.0),
                    ),
                )
            } ?: emptyList()

            val colorHex = (obj["colorHex"] as? String)?.removePrefix("#")
            val colorArgb = colorHex?.toLongOrNull(16) ?: 0xFFFFFFFFL

            RemotionSequence(
                id = (obj["id"] as? String) ?: "seq-${System.nanoTime()}",
                name = (obj["name"] as? String) ?: "Layer",
                fromFrame = num(obj["fromFrame"], 0.0).toInt(),
                durationInFrames = num(obj["durationInFrames"], 90.0).toInt().coerceAtLeast(1),
                layerType = (obj["layerType"] as? String) ?: "text",
                text = (obj["text"] as? String) ?: "",
                shapeKind = (obj["shapeKind"] as? String) ?: "rect",
                colorArgb = colorArgb,
                xFraction = num(obj["x"], 0.5),
                yFraction = num(obj["y"], 0.5),
                widthFraction = num(obj["width"], 0.35),
                heightFraction = num(obj["height"], 0.16),
                sizeFraction = num(obj["size"], 0.065),
                animations = anims,
            )
        } ?: emptyList()

        return RemotionComposition(
            id = (root["id"] as? String) ?: "remotion-comp",
            name = (root["name"] as? String) ?: "Code Composition",
            fps = num(root["fps"], 30.0).toInt().coerceIn(1, 120),
            durationInFrames = num(root["durationInFrames"], 90.0).toInt().coerceAtLeast(1),
            widthPx = num(root["widthPx"], 1920.0).toInt().coerceAtLeast(16),
            heightPx = num(root["heightPx"], 1080.0).toInt().coerceAtLeast(16),
            maskKind = (root["maskKind"] as? String) ?: "none",
            sequences = seqList,
        )
    }

    private fun num(v: Any?, fallback: Double): Double = (v as? Number)?.toDouble() ?: fallback

    private fun numList(v: Any?, fallback: List<Double>): List<Double> {
        val list = (v as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() }
        return if (list.isNullOrEmpty()) fallback else list
    }

    private fun esc(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
}

object RemotionTemplates {
    val springTitlePop = RemotionComposition(
        id = "remotion-spring-title",
        name = "Spring Title Pop",
        fps = 30,
        durationInFrames = 90,
        sequences = listOf(
            RemotionSequence(
                id = "bg-card",
                name = "Card",
                fromFrame = 0,
                durationInFrames = 90,
                layerType = "shape",
                shapeKind = "rect",
                colorArgb = 0xCC1E293BL,
                xFraction = 0.5,
                yFraction = 0.5,
                widthFraction = 0.72,
                heightFraction = 0.24,
                animations = listOf(
                    RemotionAnim(
                        property = "scale",
                        kind = RemotionAnimKind.SPRING,
                        outputValues = listOf(0.4, 1.0),
                        springConfig = SpringConfig(damping = 11.0, stiffness = 140.0, mass = 1.0),
                    ),
                    RemotionAnim(
                        property = "opacity",
                        kind = RemotionAnimKind.INTERPOLATE,
                        inputFrames = listOf(0.0, 10.0, 78.0, 90.0),
                        outputValues = listOf(0.0, 1.0, 1.0, 0.0),
                    ),
                ),
            ),
            RemotionSequence(
                id = "title-text",
                name = "শিরোনাম",
                fromFrame = 6,
                durationInFrames = 84,
                layerType = "text",
                text = "নতুন ভিডিও প্রজেক্ট",
                colorArgb = 0xFFFFFFFFL,
                xFraction = 0.5,
                yFraction = 0.5,
                sizeFraction = 0.07,
                animations = listOf(
                    RemotionAnim(
                        property = "scale",
                        kind = RemotionAnimKind.SPRING,
                        outputValues = listOf(0.7, 1.0),
                        springConfig = SpringConfig(damping = 12.0, stiffness = 160.0),
                    ),
                ),
            ),
        ),
    )

    val sequenceLowerThird = RemotionComposition(
        id = "remotion-lower-third",
        name = "Sequence Lower Third",
        fps = 30,
        durationInFrames = 120,
        sequences = listOf(
            RemotionSequence(
                id = "accent-bar",
                name = "Accent Bar",
                fromFrame = 0,
                durationInFrames = 120,
                layerType = "shape",
                shapeKind = "rect",
                colorArgb = 0xFF0B84F3L,
                xFraction = 0.26,
                yFraction = 0.80,
                widthFraction = 0.42,
                heightFraction = 0.11,
                animations = listOf(
                    RemotionAnim(
                        property = "offsetX",
                        kind = RemotionAnimKind.INTERPOLATE,
                        inputFrames = listOf(0.0, 18.0, 102.0, 120.0),
                        outputValues = listOf(-0.45, 0.0, 0.0, -0.45),
                        easing = MgEasing.EASE_OUT,
                    ),
                ),
            ),
            RemotionSequence(
                id = "speaker-name",
                name = "Speaker",
                fromFrame = 10,
                durationInFrames = 105,
                layerType = "text",
                text = "উপস্থাপক • AI Video Editor",
                colorArgb = 0xFFFFFFFFL,
                xFraction = 0.26,
                yFraction = 0.80,
                sizeFraction = 0.05,
                animations = listOf(
                    RemotionAnim(
                        property = "opacity",
                        kind = RemotionAnimKind.INTERPOLATE,
                        inputFrames = listOf(0.0, 12.0, 92.0, 105.0),
                        outputValues = listOf(0.0, 1.0, 1.0, 0.0),
                    ),
                ),
            ),
        ),
    )

    val bounceBadge = RemotionComposition(
        id = "remotion-bounce-badge",
        name = "Bounce Badge",
        fps = 30,
        durationInFrames = 90,
        sequences = listOf(
            RemotionSequence(
                id = "star-badge",
                name = "Star",
                fromFrame = 0,
                durationInFrames = 90,
                layerType = "shape",
                shapeKind = "star",
                colorArgb = 0xFFF59E0BL,
                xFraction = 0.5,
                yFraction = 0.42,
                widthFraction = 0.24,
                heightFraction = 0.24,
                animations = listOf(
                    RemotionAnim(
                        property = "scale",
                        kind = RemotionAnimKind.INTERPOLATE,
                        inputFrames = listOf(0.0, 24.0, 75.0, 90.0),
                        outputValues = listOf(0.1, 1.15, 1.0, 0.0),
                        easing = MgEasing.BOUNCE,
                    ),
                    RemotionAnim(
                        property = "rotation",
                        kind = RemotionAnimKind.INTERPOLATE,
                        inputFrames = listOf(0.0, 90.0),
                        outputValues = listOf(-15.0, 15.0),
                        easing = MgEasing.LINEAR,
                    ),
                ),
            ),
        ),
    )

    val all: List<RemotionComposition> = listOf(springTitlePop, sequenceLowerThird, bounceBadge)
}

/**
 * Tiny reflection-free JSON parser for Remotion DSL strings.
 */
private object TinyJson {
    fun parseObject(src: String): Map<String, Any?> {
        val p = Parser(src)
        p.skipWs()
        return p.readObject()
    }

    private class Parser(private val s: String) {
        var i = 0

        fun skipWs() {
            while (i < s.length && s[i].isWhitespace()) i++
        }

        fun readValue(): Any? {
            skipWs()
            if (i >= s.length) return null
            return when (s[i]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't', 'f' -> readBool()
                'n' -> {
                    i += 4
                    null
                }
                else -> readNumber()
            }
        }

        fun readObject(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            if (i >= s.length || s[i] != '{') return map
            i++
            while (i < s.length) {
                skipWs()
                if (i < s.length && s[i] == '}') {
                    i++
                    break
                }
                val key = readString()
                skipWs()
                if (i < s.length && s[i] == ':') i++
                val value = readValue()
                map[key] = value
                skipWs()
                if (i < s.length && s[i] == ',') {
                    i++
                } else if (i < s.length && s[i] == '}') {
                    i++
                    break
                } else if (i >= s.length) {
                    break
                }
            }
            return map
        }

        fun readArray(): List<Any?> {
            val list = ArrayList<Any?>()
            if (i >= s.length || s[i] != '[') return list
            i++
            while (i < s.length) {
                skipWs()
                if (i < s.length && s[i] == ']') {
                    i++
                    break
                }
                list.add(readValue())
                skipWs()
                if (i < s.length && s[i] == ',') {
                    i++
                } else if (i < s.length && s[i] == ']') {
                    i++
                    break
                } else if (i >= s.length) {
                    break
                }
            }
            return list
        }

        fun readString(): String {
            if (i >= s.length || s[i] != '"') return ""
            i++
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                if (c == '"') break
                if (c == '\\' && i < s.length) {
                    val esc = s[i++]
                    when (esc) {
                        '"', '\\', '/' -> sb.append(esc)
                        'n' -> sb.append('\n')
                        't' -> sb.append('\t')
                        'r' -> sb.append('\r')
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            return sb.toString()
        }

        fun readBool(): Boolean {
            return if (s.startsWith("true", i)) {
                i += 4
                true
            } else {
                i += 5
                false
            }
        }

        fun readNumber(): Double {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "-+.eE")) i++
            return s.substring(start, i).toDoubleOrNull() ?: 0.0
        }
    }
}
