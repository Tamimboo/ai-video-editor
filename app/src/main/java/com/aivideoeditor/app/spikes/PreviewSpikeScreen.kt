package com.aivideoeditor.app.spikes

import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.ui.PlayerView
import java.io.File

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PreviewSpikeScreen() {
    val context = LocalContext.current
    var clipUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var musicUri by remember { mutableStateOf<Uri?>(null) }
    var statusText by remember { mutableStateOf("Pick 2–3 video clips and optional music.") }

    val videoPlayer = remember { ExoPlayer.Builder(context).build() }
    val musicPlayer = remember { ExoPlayer.Builder(context).build() }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                SpikeLogStore.record(
                    SpikeResult(
                        screen = "Preview",
                        action = "ExoPlayer Playback",
                        success = false,
                        durationMs = 0,
                        ramUsedMb = SpikeLogStore.usedRamMb(),
                        error = error.message ?: error.errorCodeName
                    )
                )
                statusText = "Playback error: ${error.errorCodeName}"
            }
        }
        videoPlayer.addListener(listener)
        onDispose {
            videoPlayer.removeListener(listener)
            videoPlayer.release()
            musicPlayer.release()
        }
    }

    val pickVideosLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            clipUris = uris.take(3)
            val start = SystemClock.elapsedRealtime()
            videoPlayer.setMediaItems(clipUris.map { MediaItem.fromUri(it) })
            videoPlayer.prepare()
            videoPlayer.playWhenReady = true
            val elapsed = SystemClock.elapsedRealtime() - start
            SpikeLogStore.record(
                SpikeResult(
                    screen = "Preview",
                    action = "Load ${clipUris.size} clips",
                    success = true,
                    durationMs = elapsed,
                    ramUsedMb = SpikeLogStore.usedRamMb(),
                    details = "Clips: ${clipUris.size}"
                )
            )
            statusText = "Playing ${clipUris.size} clip(s) with text overlay."
        }
    }

    val pickMusicLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            musicUri = uri
            musicPlayer.setMediaItem(MediaItem.fromUri(uri))
            musicPlayer.prepare()
            musicPlayer.playWhenReady = videoPlayer.isPlaying
            statusText = "Music attached."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("1. Preview Spike (ExoPlayer + Transformer)", style = MaterialTheme.typography.titleMedium)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = videoPlayer
                        useController = true
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            Text(
                text = "Sample Text Overlay",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { pickVideosLauncher.launch(arrayOf("video/*")) }) {
                Text("Pick 2–3 Clips")
            }
            OutlinedButton(onClick = { pickMusicLauncher.launch(arrayOf("audio/*")) }) {
                Text("Pick Music")
            }
        }

        Button(
            onClick = {
                val firstClip = clipUris.firstOrNull()
                if (firstClip == null) {
                    statusText = "Pick at least 1 video clip first."
                    return@Button
                }
                val start = SystemClock.elapsedRealtime()
                val outFile = File(context.cacheDir, "prerender_preview.mp4")
                if (outFile.exists()) outFile.delete()

                val mediaItem = MediaItem.Builder()
                    .setUri(firstClip)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(0)
                            .setEndPositionMs(5000)
                            .build()
                    )
                    .build()

                val transformer = Transformer.Builder(context)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            val elapsed = SystemClock.elapsedRealtime() - start
                            SpikeLogStore.record(
                                SpikeResult(
                                    screen = "Preview",
                                    action = "Partial Pre-render (5s)",
                                    success = true,
                                    durationMs = elapsed,
                                    ramUsedMb = SpikeLogStore.usedRamMb(),
                                    details = "Size: ${outFile.length() / 1024} KB"
                                )
                            )
                            statusText = "Pre-render done in ${elapsed}ms"
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            val elapsed = SystemClock.elapsedRealtime() - start
                            SpikeLogStore.record(
                                SpikeResult(
                                    screen = "Preview",
                                    action = "Partial Pre-render (5s)",
                                    success = false,
                                    durationMs = elapsed,
                                    ramUsedMb = SpikeLogStore.usedRamMb(),
                                    error = exportException.message ?: exportException.errorCodeName
                                )
                            )
                            statusText = "Pre-render failed: ${exportException.errorCodeName}"
                        }
                    })
                    .build()

                statusText = "Pre-rendering 5s..."
                transformer.start(mediaItem, outFile.absolutePath)
            }
        ) {
            Text("Test Partial Pre-render (5s)")
        }

        Text(statusText, style = MaterialTheme.typography.bodyMedium)
    }
}
