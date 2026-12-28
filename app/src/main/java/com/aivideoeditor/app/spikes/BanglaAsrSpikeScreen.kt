package com.aivideoeditor.app.spikes

import android.net.Uri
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
import androidx.compose.ui.unit.dp

@Composable
fun BanglaAsrSpikeScreen() {
    var modelUri by remember { mutableStateOf<Uri?>(null) }
    var audioUri by remember { mutableStateOf<Uri?>(null) }
    var statusText by remember { mutableStateOf("Select model & audio, or check status below.") }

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
            statusText = "Audio/Video file selected."
        }
    }

    fun markNotTested(engineName: String) {
        SpikeLogStore.record(
            SpikeResult(
                screen = "Bangla ASR",
                action = "$engineName Inference",
                success = false,
                durationMs = 0,
                ramUsedMb = SpikeLogStore.usedRamMb(),
                error = "পরীক্ষা হয়নি ($engineName native AAR/JNI যুক্ত করা হয়নি)"
            )
        )
        statusText = "$engineName: পরীক্ষা হয়নি"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("3. Bangla ASR Spike (whisper.cpp & sherpa-onnx)", style = MaterialTheme.typography.titleMedium)

        Card {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Model Info (License & Size):", style = MaterialTheme.typography.titleSmall)
                Text("• whisper.cpp: tiny ~75 MiB (Q5 ~31 MiB), base ~142 MiB (Q5 ~57 MiB), small ~466 MiB (Q5 ~181 MiB) | License: MIT")
                Text("• sherpa-onnx (bangla-zipformer-onnx): int8 ~71 MB, fp16 ~129 MB, fp32 ~254 MB | License: CC BY-SA 4.0")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { pickModelLauncher.launch(arrayOf("*/*")) }) {
                Text("Pick Model")
            }
            OutlinedButton(onClick = { pickAudioLauncher.launch(arrayOf("audio/*", "video/*")) }) {
                Text("Pick Audio/Video")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { markNotTested("whisper.cpp") }) {
                Text("whisper.cpp (পরীক্ষা হয়নি)")
            }
            OutlinedButton(onClick = { markNotTested("sherpa-onnx") }) {
                Text("sherpa-onnx (পরীক্ষা হয়নি)")
            }
        }

        Text(statusText, style = MaterialTheme.typography.bodyMedium)
    }
}
