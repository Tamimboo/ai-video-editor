package com.aivideoeditor.app.ui

import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aivideoeditor.app.analysis.BanglaAsr
import com.aivideoeditor.app.analysis.BanglaModelManager
import com.aivideoeditor.app.analysis.FootageAnalysis
import com.aivideoeditor.app.analysis.FootageIndex
import com.aivideoeditor.app.analysis.MediaAnalysis
import com.aivideoeditor.app.data.MediaEntity
import com.aivideoeditor.app.data.ProjectRepository
import com.aivideoeditor.timeline.AddCaptions
import com.aivideoeditor.timeline.Clip
import com.aivideoeditor.timeline.CommandResult
import com.aivideoeditor.timeline.CreatedBy
import com.aivideoeditor.timeline.CutRange
import com.aivideoeditor.timeline.DefaultTimelineEngine
import com.aivideoeditor.timeline.DeleteClip
import com.aivideoeditor.timeline.Project
import com.aivideoeditor.timeline.SetCaptionText
import com.aivideoeditor.timeline.TrackType
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Step 10: silence/shot analysis, Bangla model download, ASR
 * subtitles and subtitle correction. Replaces the step 2 spike.
 * Phone behaviour is untested until Tamim runs it; failures show
 * a Bengali message instead of crashing.
 */
@Composable
fun AnalysisScreen() {
    val context = LocalContext.current
    val repository = remember { ProjectRepository(context) }
    val engine = remember { DefaultTimelineEngine() }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val cancelled = remember { AtomicBoolean(false) }

    var project by remember { mutableStateOf<Project?>(null) }
    var media by remember { mutableStateOf<List<MediaEntity>>(emptyList()) }
    var status by remember { mutableStateOf("Project লোড হচ্ছে…") }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var index by remember { mutableStateOf<FootageIndex?>(null) }
    var modelReady by remember { mutableStateOf(BanglaModelManager.isDownloaded(context)) }
    var showDownloadConsent by remember { mutableStateOf(false) }
    var showSilenceCutConfirm by remember { mutableStateOf(false) }
    var editingClip by remember { mutableStateOf<Clip?>(null) }
    var editingText by remember { mutableStateOf("") }

    fun onMain(block: () -> Unit) {
        mainHandler.post(block)
    }

    fun reload() {
        repository.loadLatest { loaded, loadedMedia ->
            onMain {
                project = loaded
                media = loadedMedia
                status = if (loaded == null) {
                    "কোনো project নেই। আগে Project tab-এ video import করো।"
                } else {
                    "Project: ${loaded.name}। প্রথমে \"বিশ্লেষণ করো\" চাপো।"
                }
            }
        }
    }

    LaunchedEffect(Unit) { reload() }

    fun firstVideoClip(): Clip? = project?.tracks
        ?.firstOrNull { it.type == TrackType.VIDEO }
        ?.clips?.minByOrNull { it.startMs }

    fun uriFor(clip: Clip): Uri? =
        media.firstOrNull { it.id == clip.sourceId }?.let { Uri.parse(it.uriString) }

    fun applyAndSave(result: CommandResult, successMessage: String) {
        when (result) {
            is CommandResult.Applied -> {
                project = result.project
                repository.save(result.project)
                status = successMessage
            }
            is CommandResult.Rejected -> {
                status = "হয়নি: " + result.errors.joinToString { it.message }
            }
        }
    }

    fun runAnalysis() {
        val current = project ?: return
        val clip = firstVideoClip()
        val uri = clip?.let { uriFor(it) }
        if (clip == null || uri == null) {
            status = "Video clip পাওয়া যায়নি। Project tab-এ video import করো।"
            return
        }
        busy = true
        progress = 0f
        cancelled.set(false)
        status = "বিশ্লেষণ চলছে: শব্দ পড়া হচ্ছে…"
        executor.execute {
            val audio = MediaAnalysis.decodeAudioMono(
                context, uri, isCancelled = { cancelled.get() },
            )
            if (audio == null) {
                onMain {
                    busy = false
                    status = "শব্দ পড়া যায়নি। এই video-র audio format সমর্থিত নাও হতে পারে।"
                }
                return@execute
            }
            val rms = FootageAnalysis.rmsWindows(audio.samples, audio.sampleRate)
            val silence = FootageAnalysis.silenceRanges(rms)
            val speech = FootageAnalysis.speechRanges(silence, audio.durationMs)
            onMain {
                progress = 0.5f
                status = "বিশ্লেষণ চলছে: shot খোঁজা হচ্ছে…"
            }
            val (histograms, times) = MediaAnalysis.frameHistograms(
                context, uri, audio.durationMs, isCancelled = { cancelled.get() },
            )
            val shots = FootageAnalysis.shotCandidates(histograms, times)
            val footageIndex = FootageIndex(
                sourceId = clip.sourceId,
                durationMs = audio.durationMs,
                speechRanges = speech,
                silenceRanges = silence,
                shotTimesMs = shots,
            )
            try {
                File(context.filesDir, "footage-index-${current.id}.json")
                    .writeText(footageIndex.toJson())
            } catch (e: Exception) {
                // Index file is best-effort; results still shown.
            }
            onMain {
                index = footageIndex
                busy = false
                progress = 1f
                status = "বিশ্লেষণ শেষ: নীরব অংশ ${silence.size}টি, " +
                    "কথার অংশ ${speech.size}টি, shot বদলের সম্ভাব্য জায়গা ${shots.size}টি।"
            }
        }
    }

    fun runDownload() {
        busy = true
        progress = 0f
        cancelled.set(false)
        status = "বাংলা model download হচ্ছে (প্রায় 74 MB)…"
        executor.execute {
            val error = BanglaModelManager.download(
                context,
                isCancelled = { cancelled.get() },
                onProgress = { value -> onMain { progress = value.toFloat() } },
            )
            onMain {
                busy = false
                modelReady = BanglaModelManager.isDownloaded(context)
                status = error ?: "Model download শেষ, checksum মিলেছে। এখন subtitle বানানো যাবে।"
            }
        }
    }

    fun runAsr() {
        val current = project ?: return
        val clip = firstVideoClip()
        val uri = clip?.let { uriFor(it) }
        if (clip == null || uri == null) {
            status = "Video clip পাওয়া যায়নি।"
            return
        }
        val subtitleTrack = current.tracks.firstOrNull { it.type == TrackType.SUBTITLE }
        if (subtitleTrack == null) {
            status = "Subtitle track নেই।"
            return
        }
        busy = true
        progress = 0f
        cancelled.set(false)
        status = "বাংলা subtitle বানানো হচ্ছে, সময় লাগতে পারে…"
        executor.execute {
            val audio = MediaAnalysis.decodeAudioMono(
                context, uri, isCancelled = { cancelled.get() },
            )
            if (audio == null) {
                onMain {
                    busy = false
                    status = "শব্দ পড়া যায়নি, subtitle হয়নি।"
                }
                return@execute
            }
            val silence = index?.silenceRanges ?: FootageAnalysis.silenceRanges(
                FootageAnalysis.rmsWindows(audio.samples, audio.sampleRate),
            )
            val (segments, error) = BanglaAsr.transcribe(
                context, audio, silence,
                isCancelled = { cancelled.get() },
                onProgress = { value -> onMain { progress = value.toFloat() } },
            )
            onMain {
                busy = false
                if (segments == null) {
                    status = error ?: "Subtitle হয়নি।"
                } else if (segments.isEmpty()) {
                    status = "কোনো কথা শনাক্ত হয়নি।"
                } else {
                    val captionClips = segments.map { segment ->
                        val start = clip.startMs +
                            (segment.startMs - clip.sourceInMs).coerceAtLeast(0L)
                        val duration = (segment.endMs - segment.startMs)
                            .coerceAtLeast(500L)
                        Clip(
                            id = "caption-" + UUID.randomUUID().toString(),
                            sourceId = "caption",
                            sourceInMs = 0L,
                            sourceOutMs = duration,
                            startMs = start,
                            createdBy = CreatedBy.AI,
                            text = segment.text,
                        )
                    }
                    applyAndSave(
                        engine.apply(
                            current,
                            AddCaptions(
                                trackId = subtitleTrack.id,
                                captionClips = captionClips,
                                actor = CreatedBy.AI,
                                reason = "Bangla ASR (step 10)",
                            ),
                            roundId = "asr-" + System.currentTimeMillis(),
                        ),
                        "${captionClips.size}টি subtitle যোগ হয়েছে। " +
                            "ভুল থাকলে নিচে tap করে ঠিক করো।",
                    )
                }
            }
        }
    }

    fun cutSilence() {
        val current = project ?: return
        val clip = firstVideoClip() ?: return
        val footageIndex = index ?: return
        val videoTrack = current.tracks.firstOrNull { it.type == TrackType.VIDEO }
            ?: return
        // Map source silence to timeline, cut from the end backwards
        // so earlier ranges do not shift; one atomic round = one undo.
        val commands = footageIndex.silenceRanges
            .map { range ->
                val from = clip.startMs + (range.startMs - clip.sourceInMs)
                val to = clip.startMs + (range.endMs - clip.sourceInMs)
                from.coerceAtLeast(clip.startMs) to to.coerceAtMost(clip.endMs)
            }
            .filter { (from, to) -> to - from >= 300L }
            .sortedByDescending { it.first }
            .map { (from, to) ->
                CutRange(
                    trackId = videoTrack.id,
                    fromMs = from,
                    toMs = to,
                    actor = CreatedBy.USER,
                    reason = "Silence cut (step 10)",
                )
            }
        if (commands.isEmpty()) {
            status = "কাটার মতো নীরব অংশ নেই।"
            return
        }
        applyAndSave(
            engine.applyRound(current, commands, "silence-" + System.currentTimeMillis()),
            "${commands.size}টি নীরব অংশ কাটা হয়েছে। Undo চাপলে ফিরে আসবে।",
        )
    }

    val subtitleClips = project?.tracks
        ?.firstOrNull { it.type == TrackType.SUBTITLE }
        ?.clips?.sortedBy { it.startMs }
        ?: emptyList()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "বিশ্লেষণ ও বাংলা subtitle (ধাপ ১০)",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(status, style = MaterialTheme.typography.bodyMedium)
        if (busy) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = { cancelled.set(true) }) { Text("বাতিল") }
        }

        Button(enabled = !busy && project != null, onClick = { runAnalysis() }) {
            Text("বিশ্লেষণ করো (নীরবতা + shot)")
        }
        index?.let { footageIndex ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Footage Index", style = MaterialTheme.typography.titleSmall)
                    Text("নীরব অংশ: ${footageIndex.silenceRanges.size}টি")
                    Text("কথার অংশ: ${footageIndex.speechRanges.size}টি")
                    Text(
                        "Shot বদলের সম্ভাব্য সময় (সেকেন্ড): " +
                            footageIndex.shotTimesMs.joinToString { "${it / 1000}" }
                                .ifEmpty { "নেই" },
                    )
                }
            }
            if (footageIndex.silenceRanges.isNotEmpty()) {
                Button(enabled = !busy, onClick = { showSilenceCutConfirm = true }) {
                    Text("নীরব অংশ কাটো")
                }
            }
        }

        Text("বাংলা ASR model", style = MaterialTheme.typography.titleSmall)
        Text(
            "Model: SayedShaun/bangla-zipformer-onnx (int8, প্রায় 74 MB), " +
                "licence CC BY-SA 4.0, কৃতিত্ব SayedShaun-এর। " +
                "Model APK-তে নেই, একবার download হবে। " +
                "সৎ কথা: লেখা বানানোর ASR engine এখনো যুক্ত হয়নি " +
                "(build সমস্যায় আটকে আছে), তাই model download হলেও " +
                "auto subtitle এখনই হবে না; subtitle নিজে লিখে " +
                "যোগ/ঠিক করা যাবে।",
            style = MaterialTheme.typography.bodySmall,
        )
        if (modelReady) {
            Text("Model তৈরি আছে।")
            Button(enabled = !busy && project != null, onClick = { runAsr() }) {
                Text("বাংলা subtitle বানাও (engine বাকি)")
            }
        } else {
            Button(enabled = !busy, onClick = { showDownloadConsent = true }) {
                Text("Model download করো")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                enabled = !busy && project != null,
                onClick = {
                    val current = project ?: return@OutlinedButton
                    val previous = engine.undo(current)
                    if (previous != null) {
                        project = previous
                        repository.save(previous)
                        status = "Undo হয়েছে।"
                    } else {
                        status = "Undo করার কিছু নেই।"
                    }
                },
            ) { Text("Undo") }
            OutlinedButton(enabled = !busy, onClick = { reload() }) {
                Text("আবার লোড করো")
            }
        }

        if (subtitleClips.isNotEmpty()) {
            Text("Subtitle (${subtitleClips.size}টি)", style = MaterialTheme.typography.titleSmall)
            subtitleClips.forEach { clip ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            "${clip.startMs / 1000}–${clip.endMs / 1000} সেকেন্ড",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(clip.text ?: "")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                editingClip = clip
                                editingText = clip.text ?: ""
                            }) { Text("ঠিক করো") }
                            OutlinedButton(onClick = {
                                val current = project ?: return@OutlinedButton
                                applyAndSave(
                                    engine.apply(
                                        current,
                                        DeleteClip(clip.id, CreatedBy.USER),
                                        roundId = null,
                                    ),
                                    "Subtitle মুছে ফেলা হয়েছে।",
                                )
                            }) { Text("মুছো") }
                        }
                    }
                }
            }
        }
    }

    if (showDownloadConsent) {
        AlertDialog(
            onDismissRequest = { showDownloadConsent = false },
            title = { Text("Model download") },
            text = {
                Text(
                    "প্রায় 74 MB download হবে Hugging Face থেকে " +
                        "(SayedShaun/bangla-zipformer-onnx, CC BY-SA 4.0)। " +
                        "Wi-Fi থাকলে ভালো। রাজি?",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDownloadConsent = false
                    runDownload()
                }) { Text("হ্যাঁ, download করো") }
            },
            dismissButton = {
                TextButton(onClick = { showDownloadConsent = false }) { Text("না") }
            },
        )
    }

    if (showSilenceCutConfirm) {
        AlertDialog(
            onDismissRequest = { showSilenceCutConfirm = false },
            title = { Text("নীরব অংশ কাটা") },
            text = {
                Text(
                    "${index?.silenceRanges?.size ?: 0}টি নীরব অংশ timeline থেকে " +
                        "কাটা হবে। আসল video ফাইল বদলাবে না, Undo দিয়ে ফেরত আনা যাবে।",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showSilenceCutConfirm = false
                    cutSilence()
                }) { Text("হ্যাঁ, কাটো") }
            },
            dismissButton = {
                TextButton(onClick = { showSilenceCutConfirm = false }) { Text("না") }
            },
        )
    }

    editingClip?.let { clip ->
        AlertDialog(
            onDismissRequest = { editingClip = null },
            title = { Text("Subtitle ঠিক করো") },
            text = {
                OutlinedTextField(
                    value = editingText,
                    onValueChange = { editingText = it },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val current = project
                    editingClip = null
                    if (current != null && editingText.isNotBlank()) {
                        applyAndSave(
                            engine.apply(
                                current,
                                SetCaptionText(clip.id, editingText.trim(), CreatedBy.USER),
                                roundId = null,
                            ),
                            "Subtitle ঠিক করা হয়েছে।",
                        )
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingClip = null }) { Text("বাতিল") }
            },
        )
    }
}
