package com.aivideoeditor.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemotionAndEffectsTest {

    @Test
    fun interpolateClampsAndInterpolatesPiecewise() {
        val vStart = RemotionMath.interpolate(
            frame = -5.0,
            inputRange = listOf(0.0, 30.0),
            outputRange = listOf(0.0, 100.0),
        )
        assertEquals(0.0, vStart, 0.001)

        val vMid = RemotionMath.interpolate(
            frame = 15.0,
            inputRange = listOf(0.0, 30.0),
            outputRange = listOf(0.0, 100.0),
            easing = MgEasing.LINEAR,
        )
        assertEquals(50.0, vMid, 0.001)

        val vEnd = RemotionMath.interpolate(
            frame = 45.0,
            inputRange = listOf(0.0, 30.0),
            outputRange = listOf(0.0, 100.0),
        )
        assertEquals(100.0, vEnd, 0.001)
    }

    @Test
    fun springSettlesNearOne() {
        val atZero = RemotionMath.spring(0.0, fps = 30)
        val atMid = RemotionMath.spring(10.0, fps = 30)
        val atEnd = RemotionMath.spring(60.0, fps = 30)
        assertEquals(0.0, atZero, 0.001)
        assertTrue(atMid > 0.2)
        assertEquals(1.0, atEnd, 0.05)
    }

    @Test
    fun dslRoundTripAndCompileToMgScene() {
        val original = RemotionTemplates.springTitlePop
        val json = RemotionCompiler.toDslJson(original)
        val parsed = RemotionCompiler.parseDslJson(json)
        assertEquals(original.id, parsed.id)
        assertEquals(original.fps, parsed.fps)
        assertEquals(original.sequences.size, parsed.sequences.size)

        val scene = RemotionCompiler.compileToMgScene(parsed)
        assertEquals(original.durationMs, scene.durationMs)
        assertEquals(2, scene.layers.size)
        assertTrue(scene.layers.first().keyframes.isNotEmpty())
    }

    @Test
    fun effectCatalogEvaluatesBeatShake() {
        val spec = EffectCatalog.byId("beatshake")!!
        val fx = spec.createEffect("fx-1")
        val stateAtBeat = EffectCatalog.evaluatePreview(fx, timeMs = 500L, beatTimesMs = listOf(500L))
        val stateLater = EffectCatalog.evaluatePreview(fx, timeMs = 2000L, beatTimesMs = listOf(500L))
        assertTrue(kotlin.math.abs(stateLater.offsetXFraction) <= kotlin.math.abs(stateAtBeat.offsetXFraction) + 0.001)
    }
}
