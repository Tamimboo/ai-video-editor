package com.aivideoeditor.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.aivideoeditor.app.data.ProjectRepository
import com.aivideoeditor.timeline.AddClip
import com.aivideoeditor.timeline.Clip
import com.aivideoeditor.timeline.CommandResult
import com.aivideoeditor.timeline.CreatedBy
import com.aivideoeditor.timeline.DefaultTimelineEngine
import com.aivideoeditor.timeline.MgEvaluator
import com.aivideoeditor.timeline.MgParams
import com.aivideoeditor.timeline.MgSceneJson
import com.aivideoeditor.timeline.Project
import com.aivideoeditor.timeline.RemotionCompiler
import com.aivideoeditor.timeline.RemotionComposition
import com.aivideoeditor.timeline.RemotionTemplates
import com.aivideoeditor.timeline.TrackType
import java.util.UUID

/**
 * Remotion-inspired Code/DSL Composition Studio.
 * Lets the user pick or edit a declarative frame-based composition
 * (interpolate, spring, sequences), scrub frames, and compile it
 * directly into an MgScene overlay clip on the active timeline.
 */
@Composable
fun CodeCompositionScreen() {
    val context = LocalContext.current
    val repository = remember { ProjectRepository(context) }
    val engine = remember { DefaultTimelineEngine() }

    var project by remember { mutableStateOf<Project?>(null) }
    var selectedTemplate by remember { mutableStateOf(RemotionTemplates.springTitlePop) }
    var dslText by remember { mutableStateOf(RemotionCompiler.toDslJson(RemotionTemplates.springTitlePop)) }
    var scrubFrame by remember { mutableFloatStateOf(15f) }
    var status by remember { mutableStateOf("Remotion-style DSL কোড এডিট করো বা টেমপ্লেট বেছে নাও।") }

    LaunchedEffect(Unit) {
        repository.loadLatest { loaded, _ ->
            project = loaded
        }
    }

    val parsedComp: RemotionComposition? = remember(dslText) {
        runCatching { RemotionCompiler.parseDslJson(dslText) }.getOrNull()
    }
    val compiledScene = remember(parsedComp) {
        parsedComp?.let { RemotionCompiler.compileToMgScene(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            "Code Composition (Remotion DSL)",
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            status,
            color = Color(0xFF93C5FD),
            style = MaterialTheme.typography.bodySmall,
        )

        // Template selector chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (tpl in RemotionTemplates.all) {
                FilterChip(
                    selected = selectedTemplate.id == tpl.id,
                    onClick = {
                        selectedTemplate = tpl
                        dslText = RemotionCompiler.toDslJson(tpl)
                        scrubFrame = 15f
                        status = "টেমপ্লেট লোড হয়েছে: ${tpl.name}"
                    },
                    label = { Text(tpl.name) },
                )
            }
        }

        // Frame scrubber & live evaluation readout
        val maxFrame = (parsedComp?.durationInFrames ?: 90).coerceAtLeast(1)
        val currentFrame = scrubFrame.toInt().coerceIn(0, maxFrame)
        val currentMs = if (parsedComp != null) {
            ((currentFrame * 1000L) / parsedComp.fps.coerceAtLeast(1))
        } else {
            0L
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0F172A))
                .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(10.dp))
                .padding(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Frame $currentFrame / $maxFrame (${currentMs}ms)",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    if (parsedComp != null) "${parsedComp.fps} FPS • ${parsedComp.sequences.size} layers"
                    else "JSON ত্রুটি",
                    color = if (parsedComp != null) Color(0xFF4ADE80) else Color(0xFFF87171),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Slider(
                value = scrubFrame.coerceIn(0f, maxFrame.toFloat()),
                onValueChange = { scrubFrame = it },
                valueRange = 0f..maxFrame.toFloat(),
            )
            if (compiledScene != null) {
                val firstLayer = compiledScene.layers.firstOrNull()
                if (firstLayer != null) {
                    val eval = MgEvaluator.evaluate(firstLayer, currentMs)
                    Text(
                        "Preview State → opacity=${"%.2f".format(eval.opacity)}, " +
                            "scale=${"%.2f".format(eval.scale)}, " +
                            "x=${"%.2f".format(eval.offsetXFraction)}, " +
                            "rot=${"%.1f".format(eval.rotationDegrees)}°",
                        color = Color(0xFFCBD5E1),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }

        // Editable DSL JSON editor
        OutlinedTextField(
            value = dslText,
            onValueChange = { dslText = it },
            label = { Text("Composition JSON (Sequences, interpolate, spring)") },
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp),
            textStyle = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace,
                color = Color(0xFFE2E8F0),
            ),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    dslText = RemotionCompiler.toDslJson(selectedTemplate)
                    status = "ডিফল্ট কোডে রিসেট হয়েছে।"
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("Reset Code")
            }

            Button(
                onClick = {
                    val current = project
                    val comp = parsedComp
                    val scene = compiledScene
                    if (current == null) {
                        status = "কোনো সক্রিয় প্রজেক্ট পাওয়া যায়নি।"
                        return@Button
                    }
                    if (comp == null || scene == null) {
                        status = "JSON সিনট্যাক্স ঠিক নেই।"
                        return@Button
                    }
                    val overlayTrack = current.tracks.firstOrNull { it.type == TrackType.OVERLAY }
                    if (overlayTrack == null) {
                        status = "Timeline-এ কোনো Overlay track নেই।"
                        return@Button
                    }
                    val clipId = UUID.randomUUID().toString()
                    val startMs = 0L
                    val params = MgParams(
                        templateId = "remotion-dsl",
                        text = comp.name,
                        durationMs = comp.durationMs,
                    )
                    val cmd = AddClip(
                        trackId = overlayTrack.id,
                        clip = Clip(
                            id = clipId,
                            sourceId = "mg",
                            sourceInMs = 0L,
                            sourceOutMs = comp.durationMs,
                            startMs = startMs,
                            createdBy = CreatedBy.USER,
                            text = comp.name,
                            motionGraphicsSceneId = scene.id,
                            mgSceneJson = MgSceneJson.encode(scene, params),
                        ),
                        actor = CreatedBy.USER,
                        reason = "remotion code composition",
                    )
                    when (val res = engine.apply(current, cmd, roundId = null)) {
                        is CommandResult.Applied -> {
                            project = res.project
                            repository.save(res.project) {
                                status = "Timeline-এ '${comp.name}' (${comp.durationMs}ms) যোগ হয়েছে!"
                            }
                        }
                        is CommandResult.Rejected -> {
                            status = res.errors.firstOrNull()?.message ?: "যোগ করা যায়নি।"
                        }
                    }
                },
                modifier = Modifier.weight(1.3f),
            ) {
                Text("Timeline-এ যোগ করো")
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}
