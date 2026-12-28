package com.aivideoeditor.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class Step14Test {

    private fun project(): Project {
        val clip = Clip(
            id = "c1", sourceId = "m1", sourceInMs = 0L, sourceOutMs = 10_000L,
            startMs = 0L, createdBy = CreatedBy.IMPORT,
        )
        return Project(
            id = "p1", name = "test",
            tracks = listOf(Track(id = "v1", type = TrackType.VIDEO, clips = listOf(clip))),
        )
    }

    @Test
    fun allPacksAndVariantsEnabledWithSizes() {
        for (pack in BuiltInStylePacks.allWithVariants) {
            assertTrue(StylePackSupport.isEnabled(pack))
            assertEquals(pack, StylePackSupport.byId(pack.id))
            val (w, h) = StylePackSupport.exportSize(pack, 720)
            assertTrue(w % 2 == 0 && h % 2 == 0)
        }
        assertEquals(720 to 720, StylePackSupport.exportSize(BuiltInStylePacks.advertisementSquare, 720))
        assertEquals(720 to 1280, StylePackSupport.exportSize(BuiltInStylePacks.advertisementVertical, 720))
        // Cinematic 2.39:1 at 720 short side -> 1720x720 (even).
        assertEquals(1720 to 720, StylePackSupport.exportSize(BuiltInStylePacks.cinematic, 720))
        assertEquals(1920 to 804, StylePackSupport.projectSize(BuiltInStylePacks.cinematic))
        assertTrue(StylePackSupport.hintBn(BuiltInStylePacks.documentary).contains("অর্থ"))
        assertTrue(StylePackSupport.hintBn(BuiltInStylePacks.advertisement).contains("call to action"))
    }

    @Test
    fun packWarningsAdDocumentaryCinematic() {
        val ad = BuiltInStylePacks.advertisement
        assertTrue(PackRules.warnings(ad, 10_000L, hasCallToAction = false).size >= 2)
        assertTrue(PackRules.warnings(ad, 90_000L, hasCallToAction = true).isNotEmpty())
        assertTrue(PackRules.warnings(ad, 30_000L, hasCallToAction = true).isEmpty())
        assertTrue(
            PackRules.warnings(BuiltInStylePacks.documentary, 60_000L, true)
                .any { it.contains("অর্থ") },
        )
        assertTrue(
            PackRules.warnings(BuiltInStylePacks.cinematic, 60_000L, true)
                .any { it.contains("beat") },
        )
    }

    @Test
    fun transitionMathProgress() {
        val fade = Transition(TransitionPresets.FADE, 500L)
        assertEquals(1.0, TransitionMath.stateAt(fade, 0L).blackAlpha, 0.001)
        assertEquals(0.5, TransitionMath.stateAt(fade, 250L).alpha, 0.001)
        assertEquals(TransitionState(), TransitionMath.stateAt(fade, 500L))
        val slide = Transition(TransitionPresets.SLIDE, 500L)
        assertEquals(1.0, TransitionMath.stateAt(slide, 0L).offsetXFraction, 0.001)
        assertEquals(0.0, TransitionMath.stateAt(slide, 500L).offsetXFraction, 0.001)
        val wipe = Transition(TransitionPresets.WIPE, 500L)
        assertTrue(TransitionMath.stateAt(wipe, 125L).coverLeftFraction > 0.5)
        val zoom = Transition(TransitionPresets.ZOOM, 500L)
        assertTrue(TransitionMath.stateAt(zoom, 250L).scale in 0.8..0.9)
    }

    @Test
    fun engineValidatesTransitionLookEffects() {
        val engine = DefaultTimelineEngine()
        val badTransition = engine.apply(
            project(),
            AddTransition("c1", Transition("spin", 500L), CreatedBy.USER),
            null,
        )
        assertTrue(badTransition is CommandResult.Rejected)
        val longTransition = engine.apply(
            project(),
            AddTransition("c1", Transition("fade", 99_000L), CreatedBy.USER),
            null,
        )
        assertTrue(longTransition is CommandResult.Rejected)
        val good = engine.apply(
            project(),
            AddTransition("c1", Transition("wipe", 500L), CreatedBy.USER),
            null,
        ) as CommandResult.Applied
        assertEquals("wipe", good.project.clipById("c1")?.transitionIn?.type)

        val badLook = engine.apply(
            project(),
            ApplyLook("c1", ColorSettings(lookId = "nope"), CreatedBy.USER),
            null,
        )
        assertTrue(badLook is CommandResult.Rejected)
        val badRange = engine.apply(
            project(),
            ApplyLook("c1", ColorSettings(saturation = 2.0), CreatedBy.USER),
            null,
        )
        assertTrue(badRange is CommandResult.Rejected)
        val teal = engine.apply(
            project(),
            ApplyLook("c1", LookPresets.byId("teal-orange")!!.color, CreatedBy.USER),
            null,
        ) as CommandResult.Applied
        assertEquals("teal-orange", teal.project.clipById("c1")?.color?.lookId)

        val effect = EffectPresets.make(EffectPresets.KEN_BURNS, "fx1", 1.4)!!
        val withEffect = engine.apply(
            project(), SetEffects("c1", listOf(effect), CreatedBy.USER), null,
        ) as CommandResult.Applied
        assertEquals(1, withEffect.project.clipById("c1")?.effects?.size)
        val badEffect = engine.apply(
            project(),
            SetEffects("c1", listOf(Effect("x", "blur", mapOf("amount" to "1"))), CreatedBy.USER),
            null,
        )
        assertTrue(badEffect is CommandResult.Rejected)
    }

    @Test
    fun effectMathKenBurnsAndVignette() {
        val ken = EffectPresets.make(EffectPresets.KEN_BURNS, "fx1", 1.5)!!
        assertEquals(1.0, EffectMath.stateAt(listOf(ken), 0L, 10_000L).scale, 0.001)
        assertEquals(1.25, EffectMath.stateAt(listOf(ken), 5_000L, 10_000L).scale, 0.001)
        assertEquals(1.5, EffectMath.stateAt(listOf(ken), 10_000L, 10_000L).scale, 0.001)
        val vignette = EffectPresets.make(EffectPresets.VIGNETTE, "fx2", 0.8)!!
        assertEquals(0.8, EffectMath.stateAt(listOf(vignette), 0L, 10_000L).vignetteStrength, 0.001)
        assertTrue(!EffectPresets.isValid(Effect("x", EffectPresets.GRAIN, mapOf("amount" to "5"))))
    }

    @Test
    fun adTemplatesBuildScenes() {
        for (template in listOf(MgTemplates.AD_PROBLEM, MgTemplates.AD_SOLUTION, MgTemplates.AD_CTA)) {
            val params = MgParams(templateId = template, text = "আমার লেখা", durationMs = 3_000L)
            val scene = MgTemplates.buildScene("s-$template", params)
            assertTrue(scene.layers.isNotEmpty())
            val decoded = MgSceneJson.decode(MgSceneJson.encode(scene, params))
            assertEquals(template, decoded?.second?.templateId)
        }
    }

    @Test
    fun effectsLibraryCategoriesAndValidity() {
        assertTrue(EffectPresets.all.size >= 22)
        for ((category, _) in EffectPresets.CATEGORIES) {
            assertTrue(EffectPresets.byCategory(category).isNotEmpty())
        }
        for (preset in EffectPresets.all) {
            val effect = EffectPresets.make(preset.type, "fx-${preset.type}")!!
            assertTrue(preset.type, EffectPresets.isValid(effect))
            assertTrue(preset.category in EffectPresets.CATEGORIES.map { it.first })
        }
        // Old saved types/params stay valid.
        assertTrue(EffectPresets.isValid(Effect("a", "ken-burns", mapOf("zoom" to "1.4"))))
        assertTrue(EffectPresets.isValid(Effect("b", "vignette", mapOf("strength" to "0.5"))))
        assertFalse(EffectPresets.isValid(Effect("c", "blur-approx", mapOf("amount" to "2"))))
        assertFalse(EffectPresets.isValid(Effect("d", "nope", emptyMap())))
    }

    @Test
    fun effectMathMotionPresets() {
        fun fx(type: String, value: Double? = null) =
            listOf(EffectPresets.make(type, "fx", value)!!)
        // Zoom out: big at start, normal at end.
        assertTrue(EffectMath.stateAt(fx(EffectPresets.ZOOM_OUT, 0.4), 0L, 10_000L).scale > 1.3)
        assertEquals(1.0, EffectMath.stateAt(fx(EffectPresets.ZOOM_OUT, 0.4), 10_000L, 10_000L).scale, 0.001)
        // Pan moves across the clip, opposite directions.
        val panL0 = EffectMath.stateAt(fx(EffectPresets.PAN_LEFT), 0L, 10_000L).offsetXFraction
        val panL1 = EffectMath.stateAt(fx(EffectPresets.PAN_LEFT), 10_000L, 10_000L).offsetXFraction
        assertTrue(panL0 > 0.0 && panL1 < 0.0)
        val panR1 = EffectMath.stateAt(fx(EffectPresets.PAN_RIGHT), 10_000L, 10_000L).offsetXFraction
        assertTrue(panR1 > 0.0)
        // Bounce lifts up mid-hop; spin rotates across the clip.
        assertTrue(EffectMath.stateAt(fx(EffectPresets.BOUNCE), 833L, 10_000L).offsetYFraction < 0.0)
        val spin0 = EffectMath.stateAt(fx(EffectPresets.SPIN_SLOW), 0L, 10_000L).rotationDeg
        val spin1 = EffectMath.stateAt(fx(EffectPresets.SPIN_SLOW), 10_000L, 10_000L).rotationDeg
        assertTrue(spin0 < 0.0 && spin1 > 0.0)
    }

    @Test
    fun effectMathColourOverlayAndStacking() {
        fun fx(type: String, value: Double? = null) =
            listOf(EffectPresets.make(type, "fx", value)!!)
        assertEquals(-1.0, EffectMath.stateAt(fx(EffectPresets.MONO_FX), 0L, 10_000L).saturationDelta, 0.001)
        assertTrue(EffectMath.stateAt(fx(EffectPresets.WARM_FX), 0L, 10_000L).temperatureDelta > 0.0)
        assertTrue(EffectMath.stateAt(fx(EffectPresets.COOL_FX), 0L, 10_000L).temperatureDelta < 0.0)
        assertTrue(EffectMath.stateAt(fx(EffectPresets.VIVID_FX), 0L, 10_000L).saturationDelta > 0.0)
        assertTrue(EffectMath.stateAt(fx(EffectPresets.FADED_FX), 0L, 10_000L).contrastDelta < 0.0)
        assertEquals(1.0, EffectMath.stateAt(fx(EffectPresets.INVERT), 0L, 10_000L).invertAmount, 0.001)
        assertTrue(EffectMath.stateAt(fx(EffectPresets.BLUR), 0L, 10_000L).blurAmount > 0.0)
        assertTrue(EffectMath.stateAt(fx(EffectPresets.GLOW), 0L, 10_000L).glowAmount > 0.0)
        assertTrue(EffectMath.stateAt(fx(EffectPresets.LETTERBOX), 0L, 10_000L).letterboxFraction > 0.05)
        assertTrue(EffectMath.stateAt(fx(EffectPresets.BORDER_FRAME), 0L, 10_000L).borderStrength > 0.0)
        // Flash/fades only near clip edges.
        assertTrue(EffectMath.stateAt(fx(EffectPresets.FLASH), 0L, 10_000L).flashAlpha > 0.5)
        assertEquals(0.0, EffectMath.stateAt(fx(EffectPresets.FLASH), 5_000L, 10_000L).flashAlpha, 0.001)
        assertEquals(1.0, EffectMath.stateAt(fx(EffectPresets.FADE_IN), 0L, 10_000L).blackAlpha, 0.001)
        assertEquals(0.0, EffectMath.stateAt(fx(EffectPresets.FADE_IN), 5_000L, 10_000L).blackAlpha, 0.001)
        assertEquals(0.0, EffectMath.stateAt(fx(EffectPresets.FADE_OUT), 5_000L, 10_000L).blackAlpha, 0.001)
        assertEquals(1.0, EffectMath.stateAt(fx(EffectPresets.FADE_OUT), 10_000L, 10_000L).blackAlpha, 0.001)
        // Stacking: several effects combine, deltas clamp.
        val stacked = listOf(
            EffectPresets.make(EffectPresets.VIVID_FX, "a", 1.0)!!,
            EffectPresets.make(EffectPresets.WARM_FX, "b", 1.0)!!,
            EffectPresets.make(EffectPresets.LETTERBOX, "c")!!,
            EffectPresets.make(EffectPresets.KEN_BURNS, "d", 1.5)!!,
        )
        val state = EffectMath.stateAt(stacked, 10_000L, 10_000L)
        assertTrue(state.saturationDelta in 0.0..1.0)
        assertTrue(state.temperatureDelta > 0.0)
        assertTrue(state.letterboxFraction > 0.0)
        assertTrue(state.scale > 1.4)
        // Engine accepts a stacked new-effects list.
        val engine = DefaultTimelineEngine()
        val applied = engine.apply(project(), SetEffects("c1", stacked, CreatedBy.USER), null)
        assertTrue(applied is CommandResult.Applied)
    }
}
