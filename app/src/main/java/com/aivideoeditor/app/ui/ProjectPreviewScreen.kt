package com.aivideoeditor.app.ui

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.aivideoeditor.app.data.ProjectRepository
import com.aivideoeditor.app.engine.ExoPlayerPreviewEngine
import com.aivideoeditor.timeline.RenderPlanBuilder

/**
 * Step 6 preview: plays the saved project's timeline (RenderPlan),
 * not a separately picked file.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun ProjectPreviewScreen() {
    val context = LocalContext.current
    val repository = remember { ProjectRepository(context) }
    var status by remember { mutableStateOf("Project লোড হচ্ছে…") }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var uriBySourceId by remember { mutableStateOf<Map<String, Uri>>(emptyMap()) }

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
                uriBySourceId = media.associate { it.id to Uri.parse(it.uriString) }
                val plan = RenderPlanBuilder.build(project)
                durationMs = plan.durationMs
                // Resolver reads the state map, so load after setting it.
                engine.load(plan)
                status = "Project: ${project.name}, মোট ${(plan.durationMs / 1000)} সেকেন্ড। Play চাপো।"
            }
        }
    }

    DisposableEffect(playing) {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val runnable = object : Runnable {
            override fun run() {
                if (playing) {
                    positionMs = engine.currentPositionMs()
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Preview (ধাপ ৬: project timeline)", style = MaterialTheme.typography.titleMedium)
        Text(status, style = MaterialTheme.typography.bodyMedium)

        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = engine.videoPlayer
                    useController = false
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        )

        if (durationMs > 0L) {
            Slider(
                value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                onValueChange = { value ->
                    positionMs = value.toLong()
                    engine.seekTo(value.toLong())
                },
                valueRange = 0f..durationMs.toFloat(),
            )
            Text("${positionMs / 1000} / ${durationMs / 1000} সেকেন্ড")
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                engine.play()
                playing = true
            }) { Text("Play") }
            OutlinedButton(onClick = {
                engine.pause()
                playing = false
                positionMs = engine.currentPositionMs()
            }) { Text("Pause") }
            OutlinedButton(onClick = {
                engine.seekTo(0L)
                positionMs = 0L
            }) { Text("শুরুতে যাও") }
        }
    }
}
