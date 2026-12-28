package com.aivideoeditor.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step 15 MG2/MG3: keyframes, shapes, chart, tracking, beats. */
class Mg2Test {

    private fun shapeScene(): Pair<MgScene, MgParams> {
        val params = MgParams(
            templateId = MgTemplates.SHAPE, text = "নতুন", shapeKind = "star",
            shapeSizeFraction = 0.4, maskKind = "circle", durationMs = 4_000L,
        )
        return MgTemplates.buildScene("s1", params) to params
    }

    @Test
    fun bounceEasingEndsAtOneAndOvershootsMidway() {
        assertEquals(0.0, Mg2.bounce(0.0), 0.001)
        assertEquals(1.0, Mg2.bounce(1.0), 0.001)
        assertTrue(MgEvaluator.easingValue(MgEasing.BOUNCE, 0.5) > 0.7)
    }

    @Test
    fun keyframeUpsertInterpolatesAndRemoveWorks() {
        val (scene, _) = shapeScene()
        var edited = Mg2.upsertKeyframe(
            scene, "shape", MgKeyframe(0L, "scale", 0.5, MgEasing.LINEAR),
        )
        edited = Mg2.upsertKeyframe(
            edited, "shape", MgKeyframe(2_000L, "scale", 1.5, MgEasing.LINEAR),
        )
        edited = Mg2.upsertKeyframe(
            edited, "shape", MgKeyframe(1_000L, "rotation", 90.0, MgEasing.LINEAR),
        )
        val mid = MgEvaluator.evaluate(edited, 1_000L).first { it.layer.id == "shape" }
        assertEquals(1.0, mid.scale, 0.001)
        assertEquals(90.0, mid.rotationDegrees, 0.001)
        // Replace same property+time instead of duplicating.
        edited = Mg2.upsertKeyframe(
            edited, "shape", MgKeyframe(2_000L, "scale", 2.0, MgEasing.LINEAR),
        )
        val frames = edited.layers.first().keyframes.filter { it.property == "scale" }
        assertEquals(2, frames.size)
        edited = Mg2.removeKeyframe(edited, "shape", "scale", 2_000L)
        assertEquals(
            1, edited.layers.first().keyframes.count { it.property == "scale" },
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidKeyframeRejected() {
        val (scene, _) = shapeScene()
        Mg2.upsertKeyframe(scene, "shape", MgKeyframe(0L, "opacity", 2.0))
    }

    @Test
    fun shapeAndMaskSurviveJsonRoundTrip() {
        val (scene, params) = shapeScene()
        val decoded = MgSceneJson.decode(MgSceneJson.encode(scene, params))
        assertNotNull(decoded)
        assertEquals("circle", decoded!!.first.maskKind)
        assertEquals("star", decoded.second.shapeKind)
        val shape = decoded.first.layers.filterIsInstance<MgShapeLayer>().first()
        assertEquals("star", shape.shape)
    }

    @Test
    fun chartBarsGrowAndParseData() {
        assertEquals(listOf(10.0, 25.0, 18.0), Mg2.parseChartData("10, 25,18"))
        assertEquals(emptyList<Double>(), Mg2.parseChartData("abc,-5"))
        val params = MgParams(
            templateId = MgTemplates.CHART, text = "বিক্রি",
            chartData = "10,20", durationMs = 4_000L,
        )
        val scene = MgTemplates.buildScene("c1", params)
        val bars = scene.layers.filterIsInstance<MgShapeLayer>()
        assertEquals(2, bars.size)
        assertTrue(bars[1].heightFraction > bars[0].heightFraction)
        val early = MgEvaluator.evaluate(scene, 0L).first { it.layer.id == "bar-0" }
        val late = MgEvaluator.evaluate(scene, 2_000L).first { it.layer.id == "bar-0" }
        assertEquals(0.0, early.grow, 0.001)
        assertEquals(1.0, late.grow, 0.001)
    }

    @Test
    fun cameraKeyframesInterpolate() {
        val (scene, _) = shapeScene()
        val withCam = Mg2.withCamera(
            scene,
            listOf(
                MgKeyframe(0L, "scale", 1.0, MgEasing.LINEAR),
                MgKeyframe(4_000L, "scale", 1.4, MgEasing.LINEAR),
                MgKeyframe(0L, "offsetX", 0.0, MgEasing.LINEAR),
                MgKeyframe(4_000L, "offsetX", 0.1, MgEasing.LINEAR),
            ),
        )
        val (scale, offsetX, _) = Mg2.cameraAt(withCam, 2_000L)
        assertEquals(1.2, scale, 0.001)
        assertEquals(0.05, offsetX, 0.001)
        val decoded = MgSceneJson.decode(
            MgSceneJson.encode(withCam, MgParams(templateId = MgTemplates.SHAPE)),
        )
        assertEquals(4, decoded!!.first.cameraKeyframes.size)
    }

    @Test
    fun manualTrackInterpolatesAndApplies() {
        val points = listOf(
            Mg2.TrackPoint(0L, 0.2, 0.5),
            Mg2.TrackPoint(2_000L, 0.8, 0.5),
        )
        val mid = Mg2.trackAt(points, 1_000L)!!
        assertEquals(0.5, mid.first, 0.001)
        val (scene, _) = shapeScene()
        val tracked = Mg2.applyManualTrack(scene, "shape", points, 0.5, 0.5)
        val state = MgEvaluator.evaluate(tracked, 1_000L).first { it.layer.id == "shape" }
        assertEquals(0.0, state.offsetXFraction, 0.01)
    }

    @Test
    fun beatDetectionFindsOnsets() {
        val amplitudes = MutableList(60) { 0.05 }
        amplitudes[10] = 0.6
        amplitudes[30] = 0.7
        amplitudes[50] = 0.65
        val beats = Mg2.detectBeats(amplitudes, windowMs = 50L)
        assertEquals(listOf(500L, 1_500L, 2_500L), beats)
        assertTrue(Mg2.detectBeats(listOf(0.1, 0.2)).isEmpty())
    }

    @Test
    fun brandKitAndLottieInfoParse() {
        val kit = BrandKit(0xFF112233, 0xFFFFFFFF, "Tamim \"Studio\"", 0.08)
        val back = BrandKit.fromJson(kit.toJson())!!
        assertEquals(kit.primaryColorArgb, back.primaryColorArgb)
        assertEquals(kit.logoText, back.logoText)
        val info = Mg2.parseLottieInfo(
            """{"nm":"logo","fr":30,"ip":0,"op":90,"layers":[{},{},{}]}""",
        )!!
        assertEquals("logo", info.name)
        assertEquals(3, info.layerCount)
        assertEquals(3_000L, info.durationMs)
        assertNull(Mg2.parseLottieInfo("not json"))
    }

    @Test
    fun starPointsAreInsideUnitBox() {
        val points = starPoints()
        assertEquals(10, points.size)
        assertTrue(points.all { it.first in 0.0..1.0 && it.second in 0.0..1.0 })
    }
}
