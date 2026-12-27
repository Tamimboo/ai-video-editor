package com.aivideoeditor.app.spikes

import android.net.Uri
import android.os.SystemClock
import android.text.SpannableString
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.TextOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun ExportSpikeScreen() {
    val context = LocalContext.current
    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var musicUri by remember { mutableStateOf<Uri?>(null) }
    var durationSec by remember { mutableStateOf(5) }
    var statusText by remember { mutableStateOf("Pick a video clip and optional music, then export 720p or 1080p.") }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            videoUri = uri
            statusText = "Video selected."
        }
    }

    val pickMusicLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            musicUri = uri
            statusText = "Music selected."
        }
    }

    fun runExport(heightPx: Int) {
        val vUri = videoUri
        if (vUri == null) {
            statusText = "Pick a video clip first."
            return
        }
        val start = SystemClock.elapsedRealtime()
        val outFile = File(context.cacheDir, "export_${heightPx}p.mp4")
        if (outFile.exists()) outFile.delete()

        val durationMs = durationSec * 1000L
        val trimmedVideo = MediaItem.Builder()
            .setUri(vUri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(0)
                    .setEndPositionMs(durationMs)
                    .build()
            )
            .build()

        val textOverlay = TextOverlay.createStaticTextOverlay(
            SpannableString("AI Video Editor ${heightPx}p")
        )
        val videoEffects = listOf(
            Presentation.createForHeight(heightPx),
            OverlayEffect(listOf(textOverlay))
        )

        val editedVideo = EditedMediaItem.Builder(trimmedVideo)
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        val sequences = mutableListOf(
            EditedMediaItemSequence.Builder(listOf(editedVideo)).build()
        )

        musicUri?.let { mUri ->
            val trimmedAudio = MediaItem.Builder()
                .setUri(mUri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(0)
                        .setEndPositionMs(durationMs)
                        .build()
                )
                .build()
            val editedAudio = EditedMediaItem.Builder(trimmedAudio).build()
            sequences.add(EditedMediaItemSequence.Builder(listOf(editedAudio)).build())
        }

        val composition = Composition.Builder(sequences).build()
        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    val elapsed = SystemClock.elapsedRealtime() - start
                    SpikeLogStore.record(
                        SpikeResult(
                            screen = "Export",
                            action = "Export ${heightPx}p (${durationSec}s, trim+text+music)",
                            success = true,
                            durationMs = elapsed,
                            ramUsedMb = SpikeLogStore.usedRamMb(),
                            details = "Output: ${outFile.length() / 1024} KB"
                        )
                    )
                    statusText = "${heightPx}p export succeeded in ${elapsed}ms (${outFile.length() / 1024} KB)"
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    val elapsed = SystemClock.elapsedRealtime() - start
                    SpikeLogStore.record(
                        SpikeResult(
                            screen = "Export",
                            action = "Export ${heightPx}p (${durationSec}s, trim+text+music)",
                            success = false,
                            durationMs = elapsed,
                            ramUsedMb = SpikeLogStore.usedRamMb(),
                            error = exportException.message ?: exportException.errorCodeName
                        )
                    )
                    statusText = "${heightPx}p export failed: ${exportException.errorCodeName}"
                }
            })
            .build()

        statusText = "Exporting ${heightPx}p..."
        transformer.start(composition, outFile.absolutePath)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("2. Export Spike (Transformer 720p & 1080p)", style = MaterialTheme.typography.titleMedium)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { pickVideoLauncher.launch(arrayOf("video/*")) }) {
                Text("Pick Video")
            }
            OutlinedButton(onClick = { pickMusicLauncher.launch(arrayOf("audio/*")) }) {
                Text("Pick Music")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { durationSec = 5 }) {
                Text(if (durationSec == 5) "Duration: 5s ✓" else "Duration: 5s")
            }
            OutlinedButton(onClick = { durationSec = 60 }) {
                Text(if (durationSec == 60) "Duration: 1 min ✓" else "Duration: 1 min")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { runExport(720) }) {
                Text("Export 720p (${durationSec}s)")
            }
            Button(onClick = { runExport(1080) }) {
                Text("Export 1080p (${durationSec}s)")
            }
        }

        Text(statusText, style = MaterialTheme.typography.bodyMedium)
    }
}
