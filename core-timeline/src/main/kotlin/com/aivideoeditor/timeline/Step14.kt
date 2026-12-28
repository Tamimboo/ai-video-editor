package com.aivideoeditor.timeline

import kotlin.math.sin

/**
 * Step 14: remaining style packs, transitions, colour looks and
 * effect presets. Preset lists with parameter panels (idea studied
 * from other editors, clean-room): every preset here is our own
 * original definition; no code/assets copied from any app.
 */

// ---------- Colour looks ----------

data class LookPreset(
    val id: String,
    val nameBn: String,
    val color: ColorSettings,
)

object LookPresets {
    val all: List<LookPreset> = listOf(
        LookPreset("natural", "Natural (স্বাভাবিক)", ColorSettings(lookId = "natural")),
        LookPreset(
            "warm", "Warm (উষ্ণ)",
            ColorSettings(lookId = "warm", saturation = 0.15, temperature = 0.4),
        ),
        LookPreset(
            "cool", "Cool (ঠান্ডা)",
            ColorSettings(lookId = "cool", saturation = 0.05, temperature = -0.4),
        ),
        LookPreset("mono", "Mono (সাদা-কালো)", ColorSettings(lookId = "mono", saturation = -1.0)),
        LookPreset(
            "teal-orange", "Cinematic Teal-Orange",
            ColorSettings(
                lookId = "teal-orange", contrast = 0.18,
                saturation = 0.22, temperature = 0.18,
            ),
        ),
        LookPreset(
            "vivid", "Vivid (ঝকঝকে)",
            ColorSettings(lookId = "vivid", contrast = 0.12, saturation = 0.45),
        ),
        LookPreset(
            "faded-film", "Faded Film (পুরনো ছবি)",
            ColorSettings(
                lookId = "faded-film", exposure = 0.06, contrast = -0.22,
                saturation = -0.35, temperature = 0.12,
            ),
        ),
    )

    fun byId(id: String?): LookPreset? = all.firstOrNull { it.id == id }

    /** Valid ranges for manual sliders / AI values. */
    fun isValid(color: ColorSettings): Boolean =
        (color.lookId == null || byId(color.lookId) != null) &&
            color.exposure in -1.0..1.0 &&
            color.contrast in -1.0..1.0 &&
            color.saturation in -1.0..1.0 &&
            color.temperature in -1.0..1.0
}

// ---------- Transitions ----------

data class TransitionPreset(
    val type: String,
    val nameBn: String,
    val defaultDurationMs: Long,
)

object TransitionPresets {
    const val FADE = "fade"
    const val DISSOLVE = "dissolve"
    const val SLIDE = "slide"
    const val ZOOM = "zoom"
    const val WIPE = "wipe"
    const val DIP_TO_BLACK = "dip-to-black"

    val all: List<TransitionPreset> = listOf(
        TransitionPreset(FADE, "Fade (ধীরে আসা)", 500L),
        TransitionPreset(DISSOLVE, "Dissolve (মিশে যাওয়া)", 700L),
        TransitionPreset(SLIDE, "Slide (পাশ থেকে)", 500L),
        TransitionPreset(ZOOM, "Zoom (বড় হয়ে আসা)", 500L),
        TransitionPreset(WIPE, "Wipe (মুছে আসা)", 500L),
        TransitionPreset(DIP_TO_BLACK, "Dip to Black (কালো হয়ে)", 800L),
    )

    fun isKnown(type: String): Boolean = all.any { it.type == type }
}

/** Preview state of a transition at one moment (fractions). */
data class TransitionState(
    val alpha: Double = 1.0,
    val offsetXFraction: Double = 0.0,
    val scale: Double = 1.0,
    /** Black overlay opacity (dip-to-black / fade approximation). */
    val blackAlpha: Double = 0.0,
    /** Fraction of frame width still covered from the left (wipe). */
    val coverLeftFraction: Double = 0.0,
)

object TransitionMath {
    /**
     * [positionInClipMs] is time since the clip started. The
     * transition plays over the first [Transition.durationMs].
     * Preview has one video player, so dissolve/fade are shown as a
     * fade-from-black approximation; export uses stepped overlays.
     */
    fun stateAt(transition: Transition?, positionInClipMs: Long): TransitionState {
        if (transition == null || positionInClipMs >= transition.durationMs) {
            return TransitionState()
        }
        val t = (positionInClipMs.toDouble() / transition.durationMs)
            .coerceIn(0.0, 1.0)
        val eased = t * t * (3 - 2 * t) // smoothstep
        return when (transition.type) {
            TransitionPresets.FADE, TransitionPresets.DISSOLVE ->
                TransitionState(alpha = eased, blackAlpha = 1.0 - eased)
            TransitionPresets.DIP_TO_BLACK ->
                TransitionState(blackAlpha = 1.0 - eased)
            TransitionPresets.SLIDE ->
                TransitionState(offsetXFraction = 1.0 - eased)
            TransitionPresets.ZOOM ->
                TransitionState(alpha = eased, scale = 0.7 + 0.3 * eased)
            TransitionPresets.WIPE ->
                TransitionState(coverLeftFraction = 1.0 - eased)
            else -> TransitionState()
        }
    }
}

// ---------- Effect presets ----------

data class EffectPreset(
    val type: String,
    val nameBn: String,
    val descriptionBn: String,
    /** Parameter name -> (min, max, default). */
    val params: Map<String, Triple<Double, Double, Double>>,
)

object EffectPresets {
    const val KEN_BURNS = "ken-burns"
    const val SHAKE = "shake"
    const val VIGNETTE = "vignette"
    const val GRAIN = "grain"

    val all: List<EffectPreset> = listOf(
        EffectPreset(
            KEN_BURNS, "Slow Zoom (Ken Burns)",
            "ধীরে ধীরে zoom in; Preview ও export দুটোতেই",
            mapOf("zoom" to Triple(1.0, 1.6, 1.25)),
        ),
        EffectPreset(
            SHAKE, "হালকা Shake",
            "ক্যামেরা কাঁপার মতো; শুধু Preview (export ধাপ ১৫)",
            mapOf("amount" to Triple(0.0, 1.0, 0.4)),
        ),
        EffectPreset(
            VIGNETTE, "Vignette (কিনারা অন্ধকার)",
            "চার কিনারা অন্ধকার; Preview ও export দুটোতেই",
            mapOf("strength" to Triple(0.0, 1.0, 0.5)),
        ),
        EffectPreset(
            GRAIN, "Film Grain",
            "পুরনো film-এর দানা; শুধু Preview (export ধাপ ১৫)",
            mapOf("amount" to Triple(0.0, 1.0, 0.35)),
        ),
    )

    fun byType(type: String): EffectPreset? = all.firstOrNull { it.type == type }

    fun make(type: String, id: String, value: Double? = null): Effect? {
        val preset = byType(type) ?: return null
        val params = preset.params.mapValues { (_, range) ->
            (value ?: range.third).coerceIn(range.first, range.second).toString()
        }
        return Effect(id = id, type = type, params = params)
    }

    fun isValid(effect: Effect): Boolean {
        val preset = byType(effect.type) ?: return false
        return effect.params.all { (name, raw) ->
            val range = preset.params[name] ?: return@all false
            val value = raw.toDoubleOrNull() ?: return@all false
            value in range.first..range.second
        }
    }

    fun param(effect: Effect, name: String): Double {
        val preset = byType(effect.type)
        val fallback = preset?.params?.get(name)?.third ?: 0.0
        return effect.params[name]?.toDoubleOrNull() ?: fallback
    }
}

/** Preview state contributed by effect presets at one moment. */
data class EffectState(
    val scale: Double = 1.0,
    val offsetXFraction: Double = 0.0,
    val offsetYFraction: Double = 0.0,
    val vignetteStrength: Double = 0.0,
    val grainAmount: Double = 0.0,
)

object EffectMath {
    fun stateAt(
        effects: List<Effect>,
        positionInClipMs: Long,
        clipDurationMs: Long,
    ): EffectState {
        var state = EffectState()
        val progress = if (clipDurationMs > 0) {
            (positionInClipMs.toDouble() / clipDurationMs).coerceIn(0.0, 1.0)
        } else {
            0.0
        }
        for (effect in effects) {
            state = when (effect.type) {
                EffectPresets.KEN_BURNS -> {
                    val zoom = EffectPresets.param(effect, "zoom")
                    state.copy(scale = state.scale * (1.0 + (zoom - 1.0) * progress))
                }
                EffectPresets.SHAKE -> {
                    val amount = EffectPresets.param(effect, "amount") * 0.012
                    val t = positionInClipMs / 1000.0
                    state.copy(
                        offsetXFraction = state.offsetXFraction + amount * sin(t * 31.0),
                        offsetYFraction = state.offsetYFraction + amount * sin(t * 47.0 + 1.3),
                    )
                }
                EffectPresets.VIGNETTE -> state.copy(
                    vignetteStrength = EffectPresets.param(effect, "strength"),
                )
                EffectPresets.GRAIN -> state.copy(
                    grainAmount = EffectPresets.param(effect, "amount"),
                )
                else -> state
            }
        }
        return state
    }
}

// ---------- Pack rules / evaluation helpers ----------

object PackRules {
    /** Bengali warnings for the chosen pack; empty means fine. */
    fun warnings(pack: StylePack, durationMs: Long, hasCallToAction: Boolean): List<String> {
        val warnings = mutableListOf<String>()
        val target = pack.targetDurationMs
        if (target != null && durationMs > 0) {
            if (durationMs < target.first) {
                warnings += "${pack.id}: ভিডিও ${durationMs / 1000}s, লক্ষ্য কমপক্ষে ${target.first / 1000}s।"
            }
            if (durationMs > target.last) {
                warnings += "${pack.id}: ভিডিও ${durationMs / 1000}s, লক্ষ্য সর্বোচ্চ ${target.last / 1000}s।"
            }
        }
        if (pack.type == VideoType.ADVERTISEMENT && !hasCallToAction) {
            warnings += "Advertisement: শেষে call to action (যেমন \"এখনই অর্ডার করো\") Graphics দিয়ে যোগ করো। দাম/দাবি শুধু তোমার লেখা থেকে হবে।"
        }
        if (pack.type == VideoType.DOCUMENTARY) {
            warnings += "Documentary: কাটায় বক্তব্যের অর্থ বদলানো যাবে না; নাম/পরিচিতি lower third-এ দাও।"
        }
        if (pack.type == VideoType.CINEMATIC) {
            warnings += "Cinematic: রঙ সব clip-এ একরকম রাখো, cut music-এর beat বা মুহূর্তে রাখো।"
        }
        return warnings
    }
}
