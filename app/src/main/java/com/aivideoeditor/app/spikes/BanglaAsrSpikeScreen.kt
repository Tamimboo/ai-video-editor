package com.aivideoeditor.app.spikes

import android.net.Uri
import android.os.SystemClock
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
import androidx.compose.material3.Card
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

@Composable
fun BanglaAsrSpikeScreen() {
    val context = LocalContext.current
    var modelUri by remember { mutableStateOf<Uri?>(null) }
    var audioUri by remember { mutableStateOf<Uri?>(null) }
    var statusText by remember { mutableStateOf("Select a local model file (.onnx / .bin) and audio file to benchmark.") }

    val pickModelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            modelUri = uri
            statusText = "Model file selected."
        }
    }

    val pickAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            audioUri = uri
            statusText = "Audio file selected."
        }
    }

    fun runAsrSpike(engineName: String) {
        val mUri = modelUri
        val aUri = audioUri
        if (mUri == null || aUri == null) {
            statusText = "Please select both a model file and an audio file."
            return
        }
        val start = SystemClock.elapsedRealtime()
        try {
            val modelBytes = context.contentResolver.openInputStream(mUri)?.use { it.available() } ?: 0
            val elapsed = SystemClock.elapsedRealtime() - start
            val errorMsg = "$engineName native AAR/JNI not yet linked in Step 2 spike; model stream opened (${modelBytes / 1024} KB)."
            SpikeLogStore.record(
                SpikeResult(
                    screen = "Bangla ASR",
                    action = "$engineName Benchmark",
                    success = false,
                    durationMs = elapsed,
                    ramUsedMb = SpikeLogStore.usedRamMb(),
                    error = errorMsg
                )
            )
            statusText = errorMsg
        } catch (e: Exception) {
            val elapsed = SystemClock.elapsedRealtime() - start
            SpikeLogStore.record(
                SpikeResult(
                    screen = "Bangla ASR",
                    action = "$engineName Benchmark",
                    success = false,
                    durationMs = elapsed,
                    ramUsedMb = SpikeLogStore.usedRamMb(),
                    error = e.message ?: "Unknown error"
                )
            )
            statusText = "Error: ${e.message}"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("3. Bangla ASR Spike (sherpa-onnx & whisper.cpp)", style = MaterialTheme.typography.titleMedium)

        Card {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Model Info (License & Size):", style = MaterialTheme.typography.titleSmall)
                Text("• sherpa-onnx (bangla-zipformer-onnx): int8 ~71 MB, fp16 ~129 MB, fp32 ~254 MB | License: CC BY-SA 4.0 (framework: Apache-2.0)")
                Text("• whisper.cpp: tiny ~75 MiB (Q5 ~31 MiB), base ~142 MiB (Q5 ~57 MiB), small ~466 MiB (Q5 ~181 MiB) | License: MIT")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { pickModelLauncher.launch(arrayOf("*/*")) }) {
                Text("Pick Model")
            }
            OutlinedButton(onClick = { pickAudioLauncher.launch(arrayOf("audio/*")) }) {
                Text("Pick Audio")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { runAsrSpike("sherpa-onnx") }) {
                Text("Test sherpa-onnx")
            }
            Button(onClick = { runAsrSpike("whisper.cpp") }) {
                Text("Test whisper.cpp")
            }
        }

        Text(statusText, style = MaterialTheme.typography.bodyMedium)
    }
}
