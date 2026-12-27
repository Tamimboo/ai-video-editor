package com.aivideoeditor.app.spikes

import android.content.Context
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.ffmpegkit.whisper.Whisper
import dev.ffmpegkit.whisper.WhisperConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun BanglaAsrSpikeScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var modelUri by remember { mutableStateOf<Uri?>(null) }
    var audioUri by remember { mutableStateOf<Uri?>(null) }
    var statusText by remember { mutableStateOf("Whisper GGML model (.bin) ও audio/video ফাইল বেছে নিন।") }
    var transcriptText by remember { mutableStateOf("") }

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

    fun copyUriToCache(ctx: Context, uri: Uri, filename: String): File {
        val outFile = File(ctx.cacheDir, filename)
        ctx.contentResolver.openInputStream(uri)?.use { input ->
            outFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        return outFile
    }

    fun runWhisperInference() {
        val mUri = modelUri
        val aUri = audioUri
        if (mUri == null || aUri == null) {
            statusText = "Model (.bin) এবং Audio/Video দুটোই বেছে নিন।"
            return
        }
        statusText = "Running whisper.cpp inference..."
        transcriptText = ""
        scope.launch {
            val start = SystemClock.elapsedRealtime()
            try {
                val result = withContext<String>(Dispatchers.IO) {
                    val modelFile = copyUriToCache(context, mUri, "whisper_model.bin")
                    val audioFile = copyUriToCache(context, aUri, "asr_input_media")
                    val model = Whisper.loadModel(context, modelFile.absolutePath)
                    val config = WhisperConfig().apply {
                        language = "bn"
                        isTranslate = false
                    }
                    try {
                        model.transcribe(audioFile.absolutePath, config).text
                    } finally {
                        model.close()
                    }
                }
                val elapsed = SystemClock.elapsedRealtime() - start
                val ramMb = SpikeLogStore.usedRamMb()
                SpikeLogStore.record(
                    SpikeResult(
                        screen = "Bangla ASR",
                        action = "whisper.cpp Inference",
                        success = true,
                        durationMs = elapsed,
                        ramUsedMb = ramMb,
                        details = "Chars: ${result.length}"
                    )
                )
                transcriptText = result
                statusText = "whisper.cpp সম্পন্ন (${elapsed}ms, RAM: ${ramMb}MB)"
            } catch (e: Exception) {
                val elapsed = SystemClock.elapsedRealtime() - start
                val ramMb = SpikeLogStore.usedRamMb()
                SpikeLogStore.record(
                    SpikeResult(
                        screen = "Bangla ASR",
                        action = "whisper.cpp Inference",
                        success = false,
                        durationMs = elapsed,
                        ramUsedMb = ramMb,
                        error = e.message ?: "Unknown error"
                    )
                )
                statusText = "whisper.cpp ব্যর্থ: ${e.message}"
            }
        }
    }

    fun markSherpaNotTested() {
        SpikeLogStore.record(
            SpikeResult(
                screen = "Bangla ASR",
                action = "sherpa-onnx Inference",
                success = false,
                durationMs = 0,
                ramUsedMb = SpikeLogStore.usedRamMb(),
                error = "পরীক্ষা হয়নি (sherpa-onnx AAR যুক্ত করা হয়নি)"
            )
        )
        statusText = "sherpa-onnx: পরীক্ষা হয়নি"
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
                Text("Pick Model (.bin)")
            }
            OutlinedButton(onClick = { pickAudioLauncher.launch(arrayOf("audio/*", "video/*")) }) {
                Text("Pick Audio/Video")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { runWhisperInference() }) {
                Text("Run whisper.cpp")
            }
            OutlinedButton(onClick = { markSherpaNotTested() }) {
                Text("sherpa-onnx (পরীক্ষা হয়নি)")
            }
        }

        Text(statusText, style = MaterialTheme.typography.bodyMedium)

        if (transcriptText.isNotBlank()) {
            Card {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("বাংলা ট্রান্সক্রিপশন:", style = MaterialTheme.typography.titleSmall)
                    Text(transcriptText, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
