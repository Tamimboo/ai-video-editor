package com.aivideoeditor.timeline

import kotlin.math.abs
import kotlin.math.max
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

/**
 * Effects round: a real preset library with categories. Every
 * preset is our own original definition (clean-room ideas only).
 * Old types (ken-burns/shake/vignette/grain) stay valid with their
 * old parameter names, so saved projects keep working.
 */
data class EffectPreset(
    val type: String,
    val nameBn: String,
    val descriptionBn: String,
    /** Parameter name -> (min, max, default). */
    val params: Map<String, Triple<Double, Double, Double>>,
    /** One of EffectPresets.CATEGORIES. */
    val category: String = EffectPresets.CAT_MOTION,
)

object EffectPresets {
    const val CAT_MOTION = "Motion"
    const val CAT_BLUR_GLOW = "Blur-Glow"
    const val CAT_COLOUR = "Colour FX"
    const val CAT_OVERLAY = "Overlay"

    /** Category id -> short Bengali chip label. */
    val CATEGORIES: List<Pair<String, String>> = listOf(
        CAT_MOTION to "নড়াচড়া",
        CAT_BLUR_GLOW to "ঝাপসা-আলো",
        CAT_COLOUR to "রঙ",
        CAT_OVERLAY to "ফ্রেম",
    )

    const val KEN_BURNS = "ken-burns"
    const val ZOOM_OUT = "zoom-out"
    const val PAN_LEFT = "pan-left"
    const val PAN_RIGHT = "pan-right"
    const val SHAKE = "shake"
    const val BOUNCE = "bounce"
    const val SPIN_SLOW = "spin-slow"
    const val BLUR = "blur-approx"
    const val GLOW = "glow"
    const val VIGNETTE = "vignette"
    const val GRAIN = "grain"
    const val MONO_FX = "mono-fx"
    const val WARM_FX = "warm-fx"
    const val COOL_FX = "cool-fx"
    const val VIVID_FX = "vivid-fx"
    const val FADED_FX = "faded-fx"
    const val INVERT = "invert"
    const val LETTERBOX = "letterbox"
    const val BORDER_FRAME = "border-frame"
    const val FLASH = "flash"
    const val FADE_IN = "fade-in"
    const val FADE_OUT = "fade-out"

    private fun amount(default: Double) =
        mapOf("amount" to Triple(0.0, 1.0, default))

    val all: List<EffectPreset> = listOf(
        // Motion
        EffectPreset(
            KEN_BURNS, "Zoom In", "ধীরে zoom in; Preview + export",
            mapOf("zoom" to Triple(1.0, 1.6, 1.25)), CAT_MOTION,
        ),
        EffectPreset(
            ZOOM_OUT, "Zoom Out", "বড় থেকে স্বাভাবিক; Preview + export",
            mapOf("amount" to Triple(0.0, 0.6, 0.3)), CAT_MOTION,
        ),
        EffectPreset(PAN_LEFT, "Pan বামে", "ক্যামেরা বামে সরে; Preview + export (ধাপে)", amount(0.6), CAT_MOTION),
        EffectPreset(PAN_RIGHT, "Pan ডানে", "ক্যামেরা ডানে সরে; Preview + export (ধাপে)", amount(0.6), CAT_MOTION),
        EffectPreset(SHAKE, "Shake", "ক্যামেরা কাঁপে; export-এ ধাপে pulse", amount(0.4), CAT_MOTION),
        EffectPreset(BOUNCE, "Bounce", "লাফানোর মতো নড়ে; export-এ ধাপে", amount(0.6), CAT_MOTION),
        EffectPreset(SPIN_SLOW, "Spin ধীরে", "ধীরে ঘোরে; export-এ ধাপে ঘূর্ণন", amount(0.5), CAT_MOTION),
        // Blur / glow
        EffectPreset(
            BLUR, "Blur", "ঝাপসা ভাব (আসল blur নয়, কাছাকাছি); Preview + export কাছাকাছি",
            amount(0.5), CAT_BLUR_GLOW,
        ),
        EffectPreset(GLOW, "Glow", "নরম আলোর ঝলক; Preview + export", amount(0.5), CAT_BLUR_GLOW),
        EffectPreset(
            VIGNETTE, "Vignette", "কিনারা অন্ধকার; Preview + export",
            mapOf("strength" to Triple(0.0, 1.0, 0.5)), CAT_BLUR_GLOW,
        ),
        EffectPreset(GRAIN, "Grain", "পুরনো film-এর দানা; Preview + export (ধাপে)", amount(0.35), CAT_BLUR_GLOW),
        // Colour FX
        EffectPreset(MONO_FX, "Mono", "সাদা-কালো; Preview + export", amount(1.0), CAT_COLOUR),
        EffectPreset(WARM_FX, "Warm", "উষ্ণ রঙ; Preview + export", amount(0.7), CAT_COLOUR),
        EffectPreset(COOL_FX, "Cool", "ঠান্ডা রঙ; Preview + export", amount(0.7), CAT_COLOUR),
        EffectPreset(VIVID_FX, "Vivid", "ঝকঝকে রঙ; Preview + export", amount(0.7), CAT_COLOUR),
        EffectPreset(FADED_FX, "Faded", "পুরনো ছবির রঙ; Preview + export", amount(0.7), CAT_COLOUR),
        EffectPreset(
            INVERT, "Invert", "রঙ উল্টো; শুধু Preview (export-এ এখনো নয়)",
            amount(1.0), CAT_COLOUR,
        ),
        // Overlay
        EffectPreset(LETTERBOX, "Letterbox", "উপরে-নিচে কালো বার; Preview + export", amount(0.8), CAT_OVERLAY),
        EffectPreset(BORDER_FRAME, "Border", "চারদিকে ফ্রেম; Preview + export", amount(0.7), CAT_OVERLAY),
        EffectPreset(FLASH, "Flash", "শুরুতে সাদা ঝলক; Preview + export (ধাপে)", amount(0.8), CAT_OVERLAY),
        EffectPreset(FADE_IN, "Fade In", "কালো থেকে আসে; Preview + export (ধাপে)", amount(1.0), CAT_OVERLAY),
        EffectPreset(FADE_OUT, "Fade Out", "কালো হয়ে শেষ; Preview + export (ধাপে)", amount(1.0), CAT_OVERLAY),
    )

    fun byType(type: String): EffectPreset? = all.firstOrNull { it.type == type }

    fun byCategory(category: String?): List<EffectPreset> =
        if (category == null) all else all.filter { it.category == category }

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

    /** The single intensity value of an effect (first parameter). */
    fun intensity(effect: Effect): Double {
        val name = byType(effect.type)?.params?.keys?.firstOrNull() ?: return 0.0
        return param(effect, name)
    }
}

/** Preview/export state contributed by effect presets at one moment. */
data class EffectState(
    val scale: Double = 1.0,
    val offsetXFraction: Double = 0.0,
    val offsetYFraction: Double = 0.0,
    val rotationDeg: Double = 0.0,
    val alpha: Double = 1.0,
    val vignetteStrength: Double = 0.0,
    val grainAmount: Double = 0.0,
    /** 0..1 approximation strength (not a real blur kernel). */
    val blurAmount: Double = 0.0,
    val glowAmount: Double = 0.0,
    val saturationDelta: Double = 0.0,
    val temperatureDelta: Double = 0.0,
    val contrastDelta: Double = 0.0,
    val brightnessDelta: Double = 0.0,
    /** 0 = normal colours, 1 = fully inverted. */
    val invertAmount: Double = 0.0,
    /** Height of each black bar as a fraction of frame height. */
    val letterboxFraction: Double = 0.0,
    val borderStrength: Double = 0.0,
    val flashAlpha: Double = 0.0,
    /** Black overlay opacity (fade-in / fade-out effects). */
    val blackAlpha: Double = 0.0,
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
        val remainingMs = (clipDurationMs - positionInClipMs).coerceAtLeast(0L)
        for (effect in effects) {
            val amount = EffectPresets.intensity(effect)
            state = when (effect.type) {
                EffectPresets.KEN_BURNS -> {
                    val zoom = EffectPresets.param(effect, "zoom")
                    state.copy(scale = state.scale * (1.0 + (zoom - 1.0) * progress))
                }
                EffectPresets.ZOOM_OUT ->
                    state.copy(scale = state.scale * (1.0 + amount * (1.0 - progress)))
                EffectPresets.PAN_LEFT, EffectPresets.PAN_RIGHT -> {
                    val dir = if (effect.type == EffectPresets.PAN_LEFT) -1.0 else 1.0
                    state.copy(
                        scale = state.scale * (1.0 + 0.10 * amount),
                        offsetXFraction = state.offsetXFraction +
                            dir * 0.07 * amount * (progress - 0.5) * 2.0,
                    )
                }
                EffectPresets.SHAKE -> {
                    val a = amount * 0.012
                    val t = positionInClipMs / 1000.0
                    state.copy(
                        offsetXFraction = state.offsetXFraction + a * sin(t * 31.0),
                        offsetYFraction = state.offsetYFraction + a * sin(t * 47.0 + 1.3),
                    )
                }
                EffectPresets.BOUNCE -> {
                    val hop = abs(sin(progress * Math.PI * 3.0))
                    state.copy(
                        offsetYFraction = state.offsetYFraction - hop * 0.05 * amount,
                        scale = state.scale * (1.0 + 0.04 * amount * hop),
                    )
                }
                EffectPresets.SPIN_SLOW -> state.copy(
                    rotationDeg = state.rotationDeg + (progress - 0.5) * 60.0 * amount,
                    scale = state.scale * (1.0 + 0.12 * amount),
                )
                EffectPresets.BLUR -> state.copy(
                    blurAmount = max(state.blurAmount, amount),
                    scale = state.scale * (1.0 + 0.03 * amount),
                )
                EffectPresets.GLOW -> state.copy(
                    glowAmount = max(state.glowAmount, amount),
                    brightnessDelta = state.brightnessDelta + 0.12 * amount,
                )
                EffectPresets.VIGNETTE -> state.copy(
                    vignetteStrength = max(
                        state.vignetteStrength,
                        EffectPresets.param(effect, "strength"),
                    ),
                )
                EffectPresets.GRAIN -> state.copy(
                    grainAmount = max(state.grainAmount, amount),
                )
                EffectPresets.MONO_FX -> state.copy(
                    saturationDelta = state.saturationDelta - amount,
                )
                EffectPresets.WARM_FX -> state.copy(
                    temperatureDelta = state.temperatureDelta + 0.6 * amount,
                    saturationDelta = state.saturationDelta + 0.15 * amount,
                )
                EffectPresets.COOL_FX -> state.copy(
                    temperatureDelta = state.temperatureDelta - 0.6 * amount,
                    saturationDelta = state.saturationDelta + 0.05 * amount,
                )
                EffectPresets.VIVID_FX -> state.copy(
                    saturationDelta = state.saturationDelta + 0.5 * amount,
                    contrastDelta = state.contrastDelta + 0.15 * amount,
                )
                EffectPresets.FADED_FX -> state.copy(
                    saturationDelta = state.saturationDelta - 0.35 * amount,
                    contrastDelta = state.contrastDelta - 0.2 * amount,
                    brightnessDelta = state.brightnessDelta + 0.06 * amount,
                )
                EffectPresets.INVERT -> state.copy(
                    invertAmount = max(state.invertAmount, amount),
                )
                EffectPresets.LETTERBOX -> state.copy(
                    letterboxFraction = max(state.letterboxFraction, 0.12 * amount),
                )
                EffectPresets.BORDER_FRAME -> state.copy(
                    borderStrength = max(state.borderStrength, amount),
                )
                EffectPresets.FLASH -> {
                    val fade = (1.0 - positionInClipMs / 600.0).coerceIn(0.0, 1.0)
                    state.copy(flashAlpha = max(state.flashAlpha, amount * fade))
                }
                EffectPresets.FADE_IN -> {
                    val fade = (1.0 - positionInClipMs / 800.0).coerceIn(0.0, 1.0)
                    state.copy(blackAlpha = max(state.blackAlpha, amount * fade))
                }
                EffectPresets.FADE_OUT -> {
                    val fade = if (clipDurationMs > 0) {
                        (1.0 - remainingMs / 800.0).coerceIn(0.0, 1.0)
                    } else {
                        0.0
                    }
                    state.copy(blackAlpha = max(state.blackAlpha, amount * fade))
                }
                else -> {
                    val catalogSpec = EffectCatalog.byId(effect.type)
                    if (catalogSpec != null) {
                        val fxState = EffectCatalog.evaluatePreview(effect, positionInClipMs)
                        state.copy(
                            scale = state.scale * fxState.scale,
                            offsetXFraction = state.offsetXFraction + fxState.offsetXFraction,
                            offsetYFraction = state.offsetYFraction + fxState.offsetYFraction,
                            blurAmount = max(state.blurAmount, fxState.blurAmount),
                            glowAmount = max(state.glowAmount, fxState.glowAmount),
                            vignetteStrength = max(state.vignetteStrength, fxState.vignetteStrength),
                            brightnessDelta = state.brightnessDelta + fxState.brightnessDelta,
                        )
                    } else {
                        state
                    }
                }
            }
        }
        return state.copy(
            saturationDelta = state.saturationDelta.coerceIn(-1.0, 1.0),
            temperatureDelta = state.temperatureDelta.coerceIn(-1.0, 1.0),
            contrastDelta = state.contrastDelta.coerceIn(-1.0, 1.0),
            brightnessDelta = state.brightnessDelta.coerceIn(-1.0, 1.0),
            alpha = state.alpha.coerceIn(0.0, 1.0),
            flashAlpha = state.flashAlpha.coerceIn(0.0, 1.0),
            blackAlpha = state.blackAlpha.coerceIn(0.0, 1.0),
        )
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
