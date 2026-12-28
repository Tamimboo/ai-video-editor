package com.aivideoeditor.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aivideoeditor.timeline.MgEvaluator
import com.aivideoeditor.timeline.MgSceneJson
import com.aivideoeditor.timeline.MgShapeLayer
import com.aivideoeditor.timeline.MgTemplates
import com.aivideoeditor.timeline.MgTextLayer
import com.aivideoeditor.timeline.RenderSegment

/**
 * Step 13 MG1 preview renderer: evaluates the scene keyframes at
 * the playhead and draws text/shape layers over the video.
 * Bengali shaping is done by Compose/Android text layout; word
 * highlight switches whole words so conjuncts stay intact.
 * Export burns a static frame of the same scene (step 15 animates).
 */
@Composable
fun MgOverlay(segment: RenderSegment, positionMs: Long, modifier: Modifier = Modifier) {
    val decoded = remember(segment.mgSceneJson) { MgSceneJson.decode(segment.mgSceneJson) }
        ?: return
    val (scene, _) = decoded
    val localMs = (positionMs - segment.startMs).coerceIn(0L, scene.durationMs)
    val states = MgEvaluator.evaluate(scene, localMs)

    BoxWithConstraints(modifier = modifier) {
        val frameWidth = maxWidth
        val frameHeight = maxHeight
        for (state in states) {
            if (state.opacity <= 0.01) continue
            when (val layer = state.layer) {
                is MgTextLayer -> {
                    val fontSize = (frameHeight.value * layer.sizeFraction).sp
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
                    Box(
                        modifier = Modifier
                            .offset(
                                x = frameWidth *
                                    (layer.xFraction + state.offsetXFraction).toFloat(),
                                y = frameHeight *
                                    (layer.yFraction + state.offsetYFraction).toFloat(),
                            )
                            .size(
                                width = frameWidth * layer.widthFraction.toFloat(),
                                height = frameHeight * layer.heightFraction.toFloat(),
                            )
                            .alpha(state.opacity.toFloat())
                            .background(Color(layer.colorArgb), RoundedCornerShape(4.dp)),
                    )
                }
                else -> Unit // image/lottie layers: step 15
            }
        }
    }
}
