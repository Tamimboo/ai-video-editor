package com.aivideoeditor.app.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.aivideoeditor.app.data.ProjectJson
import com.aivideoeditor.app.data.ProjectRepository
import com.aivideoeditor.timeline.Project
import com.aivideoeditor.app.engine.ExoPlayerPreviewEngine
import com.aivideoeditor.timeline.RenderPlanBuilder
import com.aivideoeditor.timeline.ColorSettings
import com.aivideoeditor.timeline.EffectMath
import com.aivideoeditor.timeline.StylePackSupport
import com.aivideoeditor.timeline.TransitionMath
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush

/**
 * Step 6 preview: plays the saved project's timeline (RenderPlan),
 * not a separately picked file.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun ProjectPreviewScreen(compact: Boolean = false) {
    val context = LocalContext.current
    val repository = remember { ProjectRepository(context) }
    var status by remember { mutableStateOf("Project লোড হচ্ছে…") }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var uriBySourceId by remember { mutableStateOf<Map<String, Uri>>(emptyMap()) }
    // Step 12 before/after compare.
    var currentProject by remember { mutableStateOf<Project?>(null) }
    var showingBefore by remember { mutableStateOf(false) }
    val compareBeforeJson = AiSharedState.compareBeforeJson

    val engine = remember {
        ExoPlayerPreviewEngine(context) { sourceId -> uriBySourceId[sourceId] }
    }
    DisposableEffect(Unit) {
        onDispose { engine.release() }
    }

    LaunchedEffect(Unit) {
        repository.loadLatest { project, media ->
            if (project == null) {
                status = "কোনো project নেই। আগে Project tab-এ project বানিয়ে video import করো।"
            } else {
                currentProject = project
                uriBySourceId = media.associate { it.id to Uri.parse(it.uriString) }
                runCatching {
                    val plan = RenderPlanBuilder.build(project)
                    durationMs = plan.durationMs
                    engine.load(plan)
                    status = if (plan.durationMs <= 0L) {
                        "এখনো ভিডিও নেই। নিচে Media বোতাম চেপে ＋ ভিডিও যোগ করো।"
                    } else {
                        "Project: ${project.name}, মোট ${(plan.durationMs / 1000)} সেকেন্ড। Play চাপো।"
                    }
                }.onFailure { error ->
                    status = "Preview লোড হয়নি: ${error.message ?: "অজানা সমস্যা"}। " +
                        "Log Share দিয়ে report পাঠাও।"
                }
            }
        }
    }

    DisposableEffect(playing) {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val runnable = object : Runnable {
            override fun run() {
                if (playing) {
                    positionMs = engine.currentPositionMs()
                    val segment = engine.currentVideoSegment(positionMs)
                    if (segment != null) engine.applySpeed(segment.speed.toFloat())
                    engine.applyVolumes(positionMs)
                    handler.postDelayed(this, 250L)
                }
            }
        }
        if (playing) handler.post(runnable)
        onDispose { handler.removeCallbacks(runnable) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(if (compact) 6.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 12.dp),
    ) {
        if (!compact) {
            Text("Preview (project timeline)", style = MaterialTheme.typography.titleMedium)
        }
        if (!compact || durationMs <= 0L) {
            Text(status, style = MaterialTheme.typography.bodySmall, maxLines = 2)
        }

        if (compareBeforeJson != null && currentProject != null) {
            Text(
                "তুলনা: ${AiSharedState.compareLabel} — এখন " +
                    if (showingBefore) "\"আগে\" দেখাচ্ছে" else "\"পরে\" দেখাচ্ছে",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val before = runCatching { ProjectJson.decode(compareBeforeJson) }.getOrNull()
                    if (before != null) {
                        val plan = RenderPlanBuilder.build(before)
                        durationMs = plan.durationMs
                        positionMs = 0L
                        engine.load(plan)
                        showingBefore = true
                    }
                }) { Text("আগে") }
                OutlinedButton(onClick = {
                    val after = currentProject ?: return@OutlinedButton
                    val plan = RenderPlanBuilder.build(after)
                    durationMs = plan.durationMs
                    positionMs = 0L
                    engine.load(plan)
                    showingBefore = false
                }) { Text("পরে") }
            }
        }

        val pack = StylePackSupport.byId(currentProject?.stylePackId)
        if (pack != null && !compact) {
            Text(
                "Style Pack: ${pack.id} (${pack.aspectWidth}:${pack.aspectHeight})। " +
                    StylePackSupport.hintBn(pack),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        val currentSegment = engine.currentVideoSegment(positionMs)
        // Step 14: transition + effect state at this moment.
        val inClipMs = if (currentSegment != null) positionMs - currentSegment.startMs else 0L
        val transitionState = TransitionMath.stateAt(currentSegment?.transitionIn, inClipMs)
        val effectState = EffectMath.stateAt(
            currentSegment?.effects ?: emptyList(),
            inClipMs,
            if (currentSegment != null) currentSegment.endMs - currentSegment.startMs else 0L,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(
                    ((currentProject?.widthPx ?: 1920).coerceAtLeast(16)).toFloat() /
                        ((currentProject?.heightPx ?: 1080).coerceAtLeast(16)).toFloat(),
                )
                .background(Color.Black),
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = engine.videoPlayer
                        useController = false
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationZ =
                            ((currentSegment?.transform?.rotationDegrees ?: 0.0) +
                                effectState.rotationDeg).toFloat()
                        val scale = ((currentSegment?.transform?.scale ?: 1.0) *
                            transitionState.scale * effectState.scale).toFloat()
                        scaleX = scale
                        scaleY = scale
                        alpha = (transitionState.alpha * effectState.alpha).toFloat()
                        translationX = ((transitionState.offsetXFraction +
                            effectState.offsetXFraction) * size.width).toFloat()
                        translationY = (effectState.offsetYFraction * size.height).toFloat()
                        // Colour look + colour-FX effects in one matrix.
                        val base = currentSegment?.color ?: ColorSettings()
                        val merged = base.copy(
                            saturation = (base.saturation + effectState.saturationDelta)
                                .coerceIn(-1.0, 1.0),
                            temperature = (base.temperature + effectState.temperatureDelta)
                                .coerceIn(-1.0, 1.0),
                            contrast = (base.contrast + effectState.contrastDelta)
                                .coerceIn(-1.0, 1.0),
                            exposure = (base.exposure + effectState.brightnessDelta)
                                .coerceIn(-1.0, 1.0),
                        )
                        if (merged != ColorSettings() || effectState.invertAmount > 0.01) {
                            colorFilter = ColorFilter.colorMatrix(
                                colorMatrixFor(merged, effectState.invertAmount),
                            )
                        }
                    },
            )
            // Step 14 overlays: dip/fade black, wipe cover, vignette, grain.
            if (transitionState.blackAlpha > 0.01) {
                Box(
                    Modifier.fillMaxSize()
                        .background(Color.Black.copy(alpha = transitionState.blackAlpha.toFloat())),
                )
            }
            if (transitionState.coverLeftFraction > 0.01) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        scaleX = transitionState.coverLeftFraction.toFloat()
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                    }.background(Color.Black),
                )
            }
            if (effectState.vignetteStrength > 0.01) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(
                                    alpha = (effectState.vignetteStrength * 0.75).toFloat(),
                                ),
                            ),
                        ),
                    ),
                )
            }
            if (effectState.grainAmount > 0.01) {
                Canvas(Modifier.fillMaxSize()) {
                    // Deterministic pseudo-grain (preview only).
                    val random = kotlin.random.Random(positionMs / 80L)
                    val count = (effectState.grainAmount * 900).toInt()
                    repeat(count) {
                        drawCircle(
                            color = if (random.nextBoolean()) Color.White else Color.Black,
                            radius = 1.4f,
                            center = Offset(
                                random.nextFloat() * size.width,
                                random.nextFloat() * size.height,
                            ),
                            alpha = 0.16f,
                        )
                    }
                }
            }
            // Effects round overlays: glow, blur approx, letterbox,
            // border, flash, fade. Blur is an honest approximation
            // (soft white veil + slight scale), not a real blur.
            if (effectState.glowAmount > 0.01) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(
                                    alpha = (effectState.glowAmount * 0.35).toFloat(),
                                ),
                                Color.Transparent,
                            ),
                        ),
                    ),
                )
            }
            if (effectState.blurAmount > 0.01) {
                Box(
                    Modifier.fillMaxSize().background(
                        Color.White.copy(alpha = (effectState.blurAmount * 0.16).toFloat()),
                    ),
                )
            }
            if (effectState.letterboxFraction > 0.005) {
                Column(Modifier.fillMaxSize()) {
                    Box(
                        Modifier.fillMaxWidth()
                            .weight(effectState.letterboxFraction.toFloat())
                            .background(Color.Black),
                    )
                    Box(Modifier.fillMaxWidth().weight(1f))
                    Box(
                        Modifier.fillMaxWidth()
                            .weight(effectState.letterboxFraction.toFloat())
                            .background(Color.Black),
                    )
                }
            }
            if (effectState.borderStrength > 0.01) {
                Box(
                    Modifier.fillMaxSize().border(
                        width = (2 + effectState.borderStrength * 8).dp,
                        color = Color.White.copy(
                            alpha = (0.35 + effectState.borderStrength * 0.65).toFloat(),
                        ),
                    ),
                )
            }
            if (effectState.flashAlpha > 0.01) {
                Box(
                    Modifier.fillMaxSize().background(
                        Color.White.copy(alpha = effectState.flashAlpha.toFloat()),
                    ),
                )
            }
            if (effectState.blackAlpha > 0.01) {
                Box(
                    Modifier.fillMaxSize().background(
                        Color.Black.copy(alpha = effectState.blackAlpha.toFloat()),
                    ),
                )
            }
            // Step 13: MG1 graphics over the video.
            engine.activeMgSegments(positionMs).forEach { segment ->
                MgOverlay(segment, positionMs, Modifier.fillMaxSize())
            }
            val texts = engine.activeTexts(positionMs)
                .filter { it.mgSceneJson == null }
            if (texts.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    texts.forEach { segment ->
                        Text(
                            segment.text ?: "",
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.55f))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
        if (!compact) {
            Text(
                "Graphics Preview-তে animationসহ দেখা যায়; export-এ ধাপে ধাপে বসে।",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        if (durationMs > 0L) {
            Slider(
                value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                onValueChange = { value ->
                    positionMs = value.toLong()
                    engine.seekTo(value.toLong())
                },
                valueRange = 0f..durationMs.toFloat(),
            )
            Text(
                timecode(positionMs, currentProject?.frameRate ?: 30.0) +
                    " / " + timecode(durationMs, currentProject?.frameRate ?: 30.0),
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(onClick = {
                if (playing) {
                    engine.pause()
                    playing = false
                    positionMs = engine.currentPositionMs()
                } else {
                    runCatching { engine.play() }.onSuccess { playing = true }
                }
            }) { Text(if (playing) "❚❚ Pause" else "▶ Play") }
            OutlinedButton(onClick = {
                engine.seekTo(0L)
                positionMs = 0L
            }) { Text("↺ শুরু") }
        }
    }
}

/**
 * Step 14 preview colour: saturation, contrast, brightness
 * (exposure) and temperature in one ColorMatrix. Export uses the
 * matching Media3 effects, so preview/export agree approximately.
 */
private fun colorMatrixFor(color: ColorSettings, invertAmount: Double = 0.0): ColorMatrix {
    val saturation = (1.0 + color.saturation).toFloat()
    val sat = ColorMatrix().apply { setToSaturation(saturation) }
    val contrast = (1.0 + color.contrast).toFloat()
    val brightness = (color.exposure * 64.0).toFloat()
    val warm = (color.temperature * 24.0).toFloat()
    val adjust = ColorMatrix(
        floatArrayOf(
            contrast, 0f, 0f, 0f, brightness + warm + (1f - contrast) * 127.5f,
            0f, contrast, 0f, 0f, brightness + (1f - contrast) * 127.5f,
            0f, 0f, contrast, 0f, brightness - warm + (1f - contrast) * 127.5f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    val result = ColorMatrix().apply {
        set(adjust)
        timesAssign(sat)
    }
    if (invertAmount > 0.01) {
        // Blend towards inverted colours: diag 1-2a, offset 255a.
        val a = invertAmount.toFloat()
        val diag = 1f - 2f * a
        val offset = 255f * a
        val invert = ColorMatrix(
            floatArrayOf(
                diag, 0f, 0f, 0f, offset,
                0f, diag, 0f, 0f, offset,
                0f, 0f, diag, 0f, offset,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        return ColorMatrix().apply {
            set(invert)
            timesAssign(result)
        }
    }
    return result
}

/** Frame-accurate timecode HH:MM:SS:FF (editor convention). */
private fun timecode(ms: Long, fps: Double): String {
    val safeFps = if (fps > 0.0) fps else 30.0
    val totalSeconds = ms / 1000L
    val frames = ((ms % 1000L) * safeFps / 1000.0).toInt()
    return "%02d:%02d:%02d:%02d".format(
        totalSeconds / 3600L,
        (totalSeconds % 3600L) / 60L,
        totalSeconds % 60L,
        frames,
    )
}
