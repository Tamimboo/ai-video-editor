package com.aivideoeditor.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step 13 MG1 + Style Pack tests (pure Kotlin). */
class Mg1Test {

    @Test
    fun easingEndpointsAndMidpoint() {
        assertEquals(0.0, MgEvaluator.easingValue(MgEasing.EASE_IN_OUT, 0.0), 0.001)
        assertEquals(1.0, MgEvaluator.easingValue(MgEasing.EASE_IN_OUT, 1.0), 0.001)
        assertEquals(0.5, MgEvaluator.easingValue(MgEasing.EASE_IN_OUT, 0.5), 0.001)
        assertTrue(
            MgEvaluator.easingValue(MgEasing.EASE_OUT, 0.5) >
                MgEvaluator.easingValue(MgEasing.EASE_IN, 0.5),
        )
    }

    @Test
    fun titleFadesInAndOut() {
        val params = MgParams(
            templateId = MgTemplates.TITLE, text = "আমার ভিডিও", durationMs = 3_000L,
        )
        val scene = MgTemplates.buildScene("s1", params)
        val start = MgEvaluator.evaluate(scene, 0L).first()
        val middle = MgEvaluator.evaluate(scene, 1_500L).first()
        val end = MgEvaluator.evaluate(scene, 3_000L).first()
        assertEquals(0.0, start.opacity, 0.01)
        assertEquals(1.0, middle.opacity, 0.01)
        assertEquals(0.0, end.opacity, 0.01)
        // Slide drift settles by the middle.
        assertEquals(0.0, middle.offsetYFraction, 0.01)
        assertTrue(start.offsetYFraction > 0.0)
    }

    @Test
    fun lowerThirdSlidesFromLeftWithBarAndSubtext() {
        val params = MgParams(
            templateId = MgTemplates.LOWER_THIRD, text = "তামিম",
            subtext = "Video Editor", position = "lower", durationMs = 4_000L,
        )
        val scene = MgTemplates.buildScene("s2", params)
        assertEquals(3, scene.layers.size)
        val start = MgEvaluator.evaluate(scene, 0L)
        val settled = MgEvaluator.evaluate(scene, 1_000L)
        assertTrue(start.all { it.offsetXFraction < 0.0 })
        assertTrue(settled.all { it.offsetXFraction == 0.0 && it.opacity == 1.0 })
    }

    @Test
    fun wordHighlightPicksWholeWords() {
        val text = "আজকে আমরা ভিডিও বানাবো"
        assertEquals(4, MgEvaluator.words(text).size)
        assertEquals(0, MgEvaluator.activeWordIndex(text, 0L, 4_000L))
        assertEquals(2, MgEvaluator.activeWordIndex(text, 2_100L, 4_000L))
        assertEquals(3, MgEvaluator.activeWordIndex(text, 3_999L, 4_000L))
        assertEquals(-1, MgEvaluator.activeWordIndex("", 0L, 4_000L))
    }

    @Test
    fun sceneJsonRoundTripKeepsBengaliAndParams() {
        val params = MgParams(
            templateId = MgTemplates.LOWER_THIRD, text = "তামিম \"এডিটর\"",
            subtext = "ঢাকা, বাংলাদেশ", colorArgb = 0xFFFFD54F,
            position = "lower", durationMs = 4_000L,
        )
        val scene = MgTemplates.buildScene("scene-1", params)
        val json = MgSceneJson.encode(scene, params)
        val decoded = MgSceneJson.decode(json)
        assertNotNull(decoded)
        val (decodedScene, decodedParams) = decoded!!
        assertEquals(params, decodedParams)
        assertEquals(scene.templateId, decodedScene.templateId)
        assertEquals(scene.layers.size, decodedScene.layers.size)
        val name = decodedScene.layers.filterIsInstance<MgTextLayer>().first()
        assertEquals(params.text, name.text)
        assertEquals(0xFFFFD54F, name.colorArgb)
        assertNull(MgSceneJson.decode("not json"))
        assertNull(MgSceneJson.decode(null))
    }

    @Test
    fun stylePackSizesAndEnabled() {
        assertEquals(1280 to 720, StylePackSupport.exportSize(BuiltInStylePacks.youtube, 720))
        assertEquals(1920 to 1080, StylePackSupport.exportSize(BuiltInStylePacks.youtube, 1080))
        assertEquals(720 to 1280, StylePackSupport.exportSize(BuiltInStylePacks.shorts, 720))
        assertEquals(1080 to 1920, StylePackSupport.exportSize(BuiltInStylePacks.shorts, 1080))
        assertTrue(StylePackSupport.isEnabledInStep13(BuiltInStylePacks.youtube))
        assertTrue(StylePackSupport.isEnabledInStep13(BuiltInStylePacks.shorts))
        assertTrue(StylePackSupport.isEnabledInStep13(BuiltInStylePacks.documentary)) // step 14: all packs on
        assertTrue(
            StylePackSupport.captionSizeFraction(BuiltInStylePacks.shorts) >
                StylePackSupport.captionSizeFraction(BuiltInStylePacks.youtube),
        )
    }

    @Test
    fun setStylePackAndMgSceneCommandsValidate() {
        val engine = DefaultTimelineEngine()
        val overlayClip = Clip(
            id = "mg1", sourceId = "mg", sourceInMs = 0L, sourceOutMs = 3_000L,
            startMs = 0L, text = "Title",
        )
        val project = Project(
            id = "p1", name = "Test",
            tracks = listOf(
                Track(id = "t-video", type = TrackType.VIDEO),
                Track(id = "t-overlay", type = TrackType.OVERLAY, clips = listOf(overlayClip)),
            ),
        )
        val packed = engine.apply(
            project,
            SetStylePack(BuiltInStylePacks.shorts.id, CreatedBy.USER),
            null,
        )
        assertTrue(packed is CommandResult.Applied)
        val packedProject = (packed as CommandResult.Applied).project
        assertEquals(1080, packedProject.widthPx)
        assertEquals(1920, packedProject.heightPx)
        assertEquals("shorts-v1", packedProject.stylePackId)

        val badPack = engine.apply(project, SetStylePack("nope", CreatedBy.USER), null)
        assertTrue(badPack is CommandResult.Rejected)

        val params = MgParams(text = "হ্যালো", durationMs = 3_000L)
        val scene = MgTemplates.buildScene("scene-mg1", params)
        val withMg = engine.apply(
            packedProject,
            SetMgScene("mg1", MgSceneJson.encode(scene, params), "হ্যালো", CreatedBy.USER),
            null,
        )
        assertTrue(withMg is CommandResult.Applied)
        val clip = (withMg as CommandResult.Applied).project.clipById("mg1")!!
        assertNotNull(clip.mgSceneJson)
        assertEquals("scene-mg1", clip.motionGraphicsSceneId)

        val badMg = engine.apply(
            packedProject,
            SetMgScene("mg1", "{broken", "x", CreatedBy.USER),
            null,
        )
        assertTrue(badMg is CommandResult.Rejected)

        // RenderPlan carries pack + scene to preview/export.
        val plan = RenderPlanBuilder.build((withMg as CommandResult.Applied).project)
        assertEquals("shorts-v1", plan.stylePackId)
        val segment = plan.layers.flatMap { it.segments }.first { it.clipId == "mg1" }
        assertNotNull(segment.mgSceneJson)
    }
}
