package com.aivideoeditor.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aivideoeditor.timeline.Mg2
import com.aivideoeditor.timeline.MgEvaluator
import com.aivideoeditor.timeline.MgLottieLayer
import com.aivideoeditor.timeline.MgSceneJson
import com.aivideoeditor.timeline.MgShapeLayer
import com.aivideoeditor.timeline.MgTemplates
import com.aivideoeditor.timeline.MgTextLayer
import com.aivideoeditor.timeline.RenderSegment
import com.aivideoeditor.timeline.starPoints

/**
 * MG preview renderer (step 13 MG1, step 15 MG2/MG3): evaluates
 * scene keyframes at the playhead — fade/slide/scale/rotation,
 * shape layers (rect/circle/line/triangle/star), chart bars
 * growing, rect/circle mask clip, 2.5D camera transform.
 * Bengali shaping by Compose/Android text layout, word highlight
 * switches whole words. Export burns the same scene stepped every
 * 100 ms, so preview and export match approximately.
 * Lottie layers show an honest placeholder (not rendered yet).
 */
@Composable
fun MgOverlay(segment: RenderSegment, positionMs: Long, modifier: Modifier = Modifier) {
    val decoded = remember(segment.mgSceneJson) { MgSceneJson.decode(segment.mgSceneJson) }
        ?: return
    val (scene, _) = decoded
    val localMs = (positionMs - segment.startMs).coerceIn(0L, scene.durationMs)
    val states = MgEvaluator.evaluate(scene, localMs)
    val (camScale, camX, camY) = Mg2.cameraAt(scene, localMs)

    val maskModifier = when (scene.maskKind) {
        "circle" -> Modifier.clip(CircleShape)
        "rect" -> Modifier.clip(RoundedCornerShape(24.dp))
        else -> Modifier
    }
    BoxWithConstraints(
        modifier = modifier.then(maskModifier).graphicsLayer {
            scaleX = camScale.toFloat()
            scaleY = camScale.toFloat()
            translationX = (camX * size.width).toFloat()
            translationY = (camY * size.height).toFloat()
        },
    ) {
        val frameWidth = maxWidth
        val frameHeight = maxHeight
        for (state in states) {
            if (state.opacity <= 0.01) continue
            when (val layer = state.layer) {
                is MgTextLayer -> {
                    val fontSize = (frameHeight.value * layer.sizeFraction *
                        state.scale).sp
                    val x = frameWidth * (layer.anchorXFraction + state.offsetXFraction).toFloat()
                    val y = frameHeight * (layer.anchorYFraction + state.offsetYFraction).toFloat()
                    val centered = layer.anchorXFraction > 0.3
                    Box(
                        modifier = Modifier
                            .offset(
                                x = if (centered) 0.dp else x,
                                y = y - (frameHeight * layer.sizeFraction.toFloat()) / 2,
                            )
                            .alpha(state.opacity.toFloat())
                            .graphicsLayer { rotationZ = state.rotationDegrees.toFloat() }
                            .then(
                                if (centered) {
                                    Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        if (layer.animateByWord &&
                            scene.templateId == MgTemplates.WORD_HIGHLIGHT
                        ) {
                            val words = MgEvaluator.words(layer.text)
                            val active = MgEvaluator.activeWordIndex(
                                layer.text, localMs, scene.durationMs,
                            )
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxWidth()
                                    .background(
                                        Color.Black.copy(alpha = 0.55f),
                                        RoundedCornerShape(8.dp),
                                    )
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                words.forEachIndexed { index, word ->
                                    Text(
                                        text = if (index == 0) word else " $word",
                                        color = if (index == active) {
                                            Color(0xFFFFD54F)
                                        } else {
                                            Color(layer.colorArgb)
                                        },
                                        fontSize = fontSize,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = layer.text,
                                color = Color(layer.colorArgb),
                                fontSize = fontSize,
                                fontWeight = FontWeight.Bold,
                                textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                                modifier = Modifier
                                    .background(
                                        Color.Black.copy(alpha = 0.35f),
                                        RoundedCornerShape(8.dp),
                                    )
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                is MgShapeLayer -> {
                    val grow = state.grow.toFloat()
                    val widthDp = frameWidth * layer.widthFraction.toFloat() *
                        state.scale.toFloat()
                    val heightDp = frameHeight * layer.heightFraction.toFloat() *
                        state.scale.toFloat() * grow
                    // Bars grow upward from their base.
                    val yDp = frameHeight *
                        (layer.yFraction + state.offsetYFraction).toFloat() +
                        frameHeight * layer.heightFraction.toFloat() * (1f - grow)
                    Canvas(
                        modifier = Modifier
                            .offset(
                                x = frameWidth *
                                    (layer.xFraction + state.offsetXFraction).toFloat(),
                                y = yDp,
                            )
                            .size(width = widthDp, height = heightDp)
                            .alpha(state.opacity.toFloat())
                            .graphicsLayer { rotationZ = state.rotationDegrees.toFloat() },
                    ) {
                        val color = Color(layer.colorArgb)
                        when (layer.shape) {
                            "circle" -> drawOval(color, size = size)
                            "line" -> drawRect(
                                color,
                                topLeft = Offset(0f, size.height * 0.4f),
                                size = Size(size.width, size.height * 0.2f),
                            )
                            "triangle" -> drawPath(
                                Path().apply {
                                    moveTo(size.width / 2, 0f)
                                    lineTo(size.width, size.height)
                                    lineTo(0f, size.height)
                                    close()
                                },
                                color,
                            )
                            "star" -> drawPath(
                                Path().apply {
                                    starPoints().forEachIndexed { index, point ->
                                        val px = (point.first * size.width).toFloat()
                                        val py = (point.second * size.height).toFloat()
                                        if (index == 0) moveTo(px, py) else lineTo(px, py)
                                    }
                                    close()
                                },
                                color,
                            )
                            else -> drawRoundRect(
                                color,
                                cornerRadius = CornerRadius(
                                    (size.height * layer.cornerFraction).toFloat(),
                                ),
                                size = size,
                            )
                        }
                    }
                }
                is MgLottieLayer -> {
                    // Honest placeholder: Lottie is parsed, not rendered.
                    Box(
                        modifier = Modifier
                            .offset(
                                x = frameWidth * layer.xFraction.toFloat(),
                                y = frameHeight * layer.yFraction.toFloat(),
                            )
                            .size(
                                width = frameWidth * layer.widthFraction.toFloat(),
                                height = frameHeight * layer.heightFraction.toFloat(),
                            )
                            .alpha(state.opacity.toFloat())
                            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(8.dp),
                    ) {
                        Text(
                            "Lottie: ${layer.sourceId}\n(এখনো render হয় না)",
                            color = Color.White,
                            fontSize = 12.sp,
                        )
                    }
                }
                else -> Unit
            }
        }
        // Keep the mask/camera box measurable even with no layers.
        Box(modifier = Modifier.fillMaxSize())
    }
}
