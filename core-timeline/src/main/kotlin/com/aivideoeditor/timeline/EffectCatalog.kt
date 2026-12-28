package com.aivideoeditor.timeline

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * AbsentMotion-inspired declarative Effect Catalog & Parameter Inspector model.
 *
 * Every effect is defined declaratively with a category, Bengali + English labels,
 * and typed [EffectParamSpec]s (min, max, step, default, unit, beatReactive) so the
 * UI can render dynamic parameter sliders and the preview/export engine can evaluate them.
 */

enum class EffectCategory(val id: String, val labelBn: String) {
    MOVE("move", "Move / Shake (নড়াচড়া)"),
    BLUR("blur", "Blur (ব্লার)"),
    COLOR("color", "Color / Light (রং ও আলো)"),
    STYLIZE("stylize", "Stylize (স্টাইল)"),
    AUDIO("audio", "Audio React (বিট ও শব্দ)"),
}

data class EffectParamSpec(
    val id: String,
    val label: String,
    val min: Double = 0.0,
    val max: Double = 1.0,
    val step: Double = 0.05,
    val defaultValue: Double = 0.5,
    val unit: String = "",
    val asPercent: Boolean = false,
)

data class EffectSpec(
    val id: String,
    val name: String,
    val nameBn: String,
    val category: EffectCategory,
    val descriptionBn: String,
    val beatReactive: Boolean = false,
    val params: List<EffectParamSpec> = emptyList(),
) {
    fun createEffect(instanceId: String = "fx-$id-${System.nanoTime()}"): Effect =
        Effect(
            id = instanceId,
            type = id,
            params = params.associate { it.id to it.defaultValue.toString() },
        )
}

object EffectCatalog {

    val all: List<EffectSpec> = listOf(
        EffectSpec(
            id = "beatshake",
            name = "Beat Shake",
            nameBn = "বিট শেক",
            category = EffectCategory.MOVE,
            descriptionBn = "প্রতি বিটে ফ্রেম কেঁপে ওঠে এবং পরের বিটের আগে স্থির হয়।",
            beatReactive = true,
            params = listOf(
                EffectParamSpec("strength", "Strength", 0.0, 0.5, 0.01, 0.08, asPercent = true),
                EffectParamSpec("frequency", "Frequency", 1.0, 60.0, 1.0, 14.0, unit = "Hz"),
                EffectParamSpec("decay", "Decay", 0.05, 2.0, 0.05, 0.4, unit = "s"),
                EffectParamSpec("bpm", "Fallback BPM", 60.0, 200.0, 1.0, 120.0, unit = "BPM"),
            ),
        ),
        EffectSpec(
            id = "autoshake",
            name = "Auto Shake",
            nameBn = "অটো শেক",
            category = EffectCategory.MOVE,
            descriptionBn = "হ্যান্ডহেল্ড ক্যামেরার মতো মসৃণ নড়াচড়া।",
            params = listOf(
                EffectParamSpec("magnitude", "Magnitude", 0.0, 0.3, 0.01, 0.04, asPercent = true),
                EffectParamSpec("speed", "Speed", 0.2, 8.0, 0.1, 1.5, unit = "Hz"),
            ),
        ),
        EffectSpec(
            id = "oscillate",
            name = "Oscillate",
            nameBn = "দোলন (Oscillate)",
            category = EffectCategory.MOVE,
            descriptionBn = "নির্দিষ্ট কোণে ছন্দময় দোলন।",
            params = listOf(
                EffectParamSpec("angle", "Angle", 0.0, 360.0, 5.0, 90.0, unit = "°"),
                EffectParamSpec("frequency", "Frequency", 0.1, 10.0, 0.1, 2.0, unit = "Hz"),
                EffectParamSpec("magnitude", "Magnitude", 0.0, 0.4, 0.01, 0.06, asPercent = true),
            ),
        ),
        EffectSpec(
            id = "beatblur",
            name = "Beat Blur",
            nameBn = "বিট ব্লার",
            category = EffectCategory.BLUR,
            descriptionBn = "বিটের সাথে ঝাপসা হয়ে ধীরে পরিষ্কার হয়।",
            beatReactive = true,
            params = listOf(
                EffectParamSpec("strength", "Strength", 0.0, 1.0, 0.05, 0.45, asPercent = true),
                EffectParamSpec("decay", "Decay", 0.05, 1.5, 0.05, 0.35, unit = "s"),
                EffectParamSpec("bpm", "Fallback BPM", 60.0, 200.0, 1.0, 120.0, unit = "BPM"),
            ),
        ),
        EffectSpec(
            id = "zoomblur",
            name = "Radial Zoom Blur",
            nameBn = "জুম ব্লার",
            category = EffectCategory.BLUR,
            descriptionBn = "কেন্দ্র থেকে বাইরের দিকে গতির ঝাপসা ভাব।",
            params = listOf(
                EffectParamSpec("strength", "Strength", 0.0, 1.0, 0.05, 0.3, asPercent = true),
            ),
        ),
        EffectSpec(
            id = "beatrgbsplit",
            name = "Beat RGB Split",
            nameBn = "বিট RGB স্প্লিট",
            category = EffectCategory.COLOR,
            descriptionBn = "বিটে লাল-নীল চ্যানেল আলাদা হয়ে গ্লিচ লুক দেয়।",
            beatReactive = true,
            params = listOf(
                EffectParamSpec("intensity", "Intensity", 0.0, 1.0, 0.05, 0.5, asPercent = true),
                EffectParamSpec("decay", "Decay", 0.05, 1.5, 0.05, 0.3, unit = "s"),
                EffectParamSpec("bpm", "Fallback BPM", 60.0, 200.0, 1.0, 120.0, unit = "BPM"),
            ),
        ),
        EffectSpec(
            id = "beatglow",
            name = "Beat Glow",
            nameBn = "বিট গ্লো",
            category = EffectCategory.COLOR,
            descriptionBn = "বিটের তালে উজ্জ্বল আভা।",
            beatReactive = true,
            params = listOf(
                EffectParamSpec("intensity", "Intensity", 0.0, 1.0, 0.05, 0.55, asPercent = true),
                EffectParamSpec("bpm", "Fallback BPM", 60.0, 200.0, 1.0, 120.0, unit = "BPM"),
            ),
        ),
        EffectSpec(
            id = "vignette",
            name = "Vignette",
            nameBn = "ভিনিয়েট (কিনারা গাঢ়)",
            category = EffectCategory.COLOR,
            descriptionBn = "ফ্রেমের চারপাশে সিনেমাটিক অন্ধকার আবহ।",
            params = listOf(
                EffectParamSpec("size", "Size", 0.1, 1.0, 0.05, 0.65, asPercent = true),
                EffectParamSpec("strength", "Strength", 0.0, 1.0, 0.05, 0.5, asPercent = true),
            ),
        ),
        EffectSpec(
            id = "glitch",
            name = "Digital Glitch",
            nameBn = "ডিজিটাল গ্লিচ",
            category = EffectCategory.STYLIZE,
            descriptionBn = "ডিজিটাল সিগন্যাল ও স্ক্যানলাইন গ্লিচ।",
            params = listOf(
                EffectParamSpec("amount", "Amount", 0.0, 1.0, 0.05, 0.35, asPercent = true),
                EffectParamSpec("speed", "Speed", 1.0, 30.0, 1.0, 10.0, unit = "Hz"),
            ),
        ),
        EffectSpec(
            id = "audioreact",
            name = "Audio Pulse",
            nameBn = "অডিও পালস",
            category = EffectCategory.AUDIO,
            descriptionBn = "বিট বা BPM অনুযায়ী স্কেল পালস।",
            beatReactive = true,
            params = listOf(
                EffectParamSpec("scaleBoost", "Scale Boost", 0.0, 0.4, 0.01, 0.12, asPercent = true),
                EffectParamSpec("bpm", "BPM", 60.0, 200.0, 1.0, 120.0, unit = "BPM"),
            ),
        ),
    )

    fun byId(id: String): EffectSpec? = all.firstOrNull { it.id == id }

    fun byCategory(category: EffectCategory): List<EffectSpec> =
        all.filter { it.category == category }

    fun paramValue(effect: Effect, paramId: String, spec: EffectSpec? = byId(effect.type)): Double {
        val raw = effect.params[paramId]?.toDoubleOrNull()
        val def = spec?.params?.firstOrNull { it.id == paramId }?.defaultValue ?: 0.0
        return raw ?: def
    }

    /**
     * Evaluates a beat-reactive pulse (0.0..1.0) at [timeMs] given [beatTimesMs]
     * or a fallback [bpm] + [decaySec].
     */
    fun beatEnvelope(
        timeMs: Long,
        beatTimesMs: List<Long> = emptyList(),
        bpm: Double = 120.0,
        decaySec: Double = 0.4,
    ): Double {
        val secSinceBeat = if (beatTimesMs.isNotEmpty()) {
            val prev = beatTimesMs.lastOrNull { it <= timeMs } ?: return 0.0
            (timeMs - prev) / 1000.0
        } else {
            val periodMs = (60_000.0 / bpm.coerceIn(40.0, 240.0)).toLong().coerceAtLeast(1L)
            (timeMs % periodMs) / 1000.0
        }
        val decay = decaySec.coerceAtLeast(0.05)
        return exp(-secSinceBeat / (decay * 0.45)).coerceIn(0.0, 1.0)
    }

    /** Computes a live preview offset/scale/opacity delta for an [Effect] at [timeMs]. */
    fun evaluatePreview(
        effect: Effect,
        timeMs: Long,
        beatTimesMs: List<Long> = emptyList(),
    ): EffectState {
        val spec = byId(effect.type)
        val tSec = timeMs / 1000.0
        return when (effect.type) {
            "beatshake" -> {
                val strength = paramValue(effect, "strength", spec)
                val freq = paramValue(effect, "frequency", spec)
                val decay = paramValue(effect, "decay", spec)
                val bpm = paramValue(effect, "bpm", spec)
                val env = beatEnvelope(timeMs, beatTimesMs, bpm, decay)
                val wave = sin(2.0 * Math.PI * freq * tSec)
                EffectState(offsetXFraction = strength * env * wave)
            }
            "autoshake" -> {
                val mag = paramValue(effect, "magnitude", spec)
                val speed = paramValue(effect, "speed", spec)
                EffectState(
                    offsetXFraction = mag * sin(2.0 * Math.PI * speed * tSec),
                    offsetYFraction = mag * 0.7 * sin(2.0 * Math.PI * (speed * 1.31) * tSec),
                )
            }
            "audioreact" -> {
                val boost = paramValue(effect, "scaleBoost", spec)
                val bpm = paramValue(effect, "bpm", spec)
                val env = beatEnvelope(timeMs, beatTimesMs, bpm, 0.3)
                EffectState(scale = 1.0 + boost * env)
            }
            "beatglow" -> {
                val intensity = paramValue(effect, "intensity", spec)
                val bpm = paramValue(effect, "bpm", spec)
                val env = beatEnvelope(timeMs, beatTimesMs, bpm, 0.35)
                EffectState(glowAmount = intensity * env, brightnessDelta = intensity * env * 0.25)
            }
            "beatblur" -> {
                val strength = paramValue(effect, "strength", spec)
                val decay = paramValue(effect, "decay", spec)
                val bpm = paramValue(effect, "bpm", spec)
                val env = beatEnvelope(timeMs, beatTimesMs, bpm, decay)
                EffectState(blurAmount = (strength * env).coerceIn(0.0, 1.0))
            }
            "zoomblur" -> {
                val strength = paramValue(effect, "strength", spec)
                EffectState(blurAmount = strength.coerceIn(0.0, 1.0))
            }
            "vignette" -> {
                val strength = paramValue(effect, "strength", spec)
                EffectState(vignetteStrength = strength.coerceIn(0.0, 1.0))
            }
            else -> EffectState()
        }
    }
}
