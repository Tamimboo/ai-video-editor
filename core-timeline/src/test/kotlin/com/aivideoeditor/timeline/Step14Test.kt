package com.aivideoeditor.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
}
