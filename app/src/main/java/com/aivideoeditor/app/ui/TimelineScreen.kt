package com.aivideoeditor.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.aivideoeditor.app.data.ProjectRepository
import com.aivideoeditor.timeline.AddClip
import com.aivideoeditor.timeline.AddTransition
import com.aivideoeditor.timeline.EffectPresets
import com.aivideoeditor.timeline.LookPresets
import com.aivideoeditor.timeline.PackRules
import com.aivideoeditor.timeline.SetEffects
import com.aivideoeditor.timeline.Transition
import com.aivideoeditor.timeline.TransitionPresets
import com.aivideoeditor.timeline.ApplyLook
import com.aivideoeditor.timeline.Clip
import com.aivideoeditor.timeline.ColorSettings
import com.aivideoeditor.timeline.DeleteClip
import com.aivideoeditor.timeline.CommandResult
import com.aivideoeditor.timeline.CreatedBy
import com.aivideoeditor.timeline.DefaultTimelineEngine
import com.aivideoeditor.timeline.BuiltInStylePacks
import com.aivideoeditor.app.analysis.FootageAnalysis
import com.aivideoeditor.app.analysis.MediaAnalysis
import com.aivideoeditor.timeline.BrandKit
import com.aivideoeditor.timeline.Mg2
import com.aivideoeditor.timeline.MgEasing
import com.aivideoeditor.timeline.MgKeyframe
import com.aivideoeditor.timeline.MgLottieLayer
import com.aivideoeditor.timeline.MgParams
import com.aivideoeditor.timeline.MgSceneJson
import com.aivideoeditor.timeline.MgTemplates
import com.aivideoeditor.timeline.MoveClip
import com.aivideoeditor.timeline.SetMgScene
import com.aivideoeditor.timeline.SetStylePack
import com.aivideoeditor.timeline.StylePackSupport
import com.aivideoeditor.timeline.Project
import com.aivideoeditor.timeline.SetAudio
import com.aivideoeditor.timeline.SetSpeed
import com.aivideoeditor.timeline.SetTransform
import com.aivideoeditor.timeline.SplitClip
import com.aivideoeditor.timeline.TimelineCommand
import com.aivideoeditor.timeline.TrackType
import com.aivideoeditor.timeline.TrimClip
import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Step 7 timeline UI: track rows with clip blocks, horizontal scroll,
 * zoom, playhead, tap-to-select, drag-to-move and trim buttons.
 * Every change goes through DefaultTimelineEngine commands (the same
 * commands the AI will use) and autosaves on success. Waveform bars
 * are a deterministic placeholder; real waveform extraction is later.
 */
@Composable
fun TimelineScreen(panel: String = "Timeline") {
    val context = LocalContext.current
    val repository = remember { ProjectRepository(context) }
    val engine = remember { DefaultTimelineEngine() }
    val density = LocalDensity.current

    var project by remember { mutableStateOf<Project?>(null) }
    var mediaNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var status by remember { mutableStateOf("Project লোড হচ্ছে…") }
    var selectedClipId by remember { mutableStateOf<String?>(null) }
    var playheadMs by remember { mutableLongStateOf(0L) }
    var pxPerSecond by remember { mutableFloatStateOf(40f) }
    var dragClipId by remember { mutableStateOf<String?>(null) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var showTextDialog by remember { mutableStateOf(false) }
    var textInput by remember { mutableStateOf("") }
    var recording by remember { mutableStateOf(false) }
    // Step 13 Graphics panel state.
    var mgTemplateId by remember { mutableStateOf(MgTemplates.TITLE) }
    var mgText by remember { mutableStateOf("") }
    var mgSubtext by remember { mutableStateOf("") }
    var mgColorArgb by remember { mutableStateOf(0xFFFFFFFFL) }
    var mgPosition by remember { mutableStateOf("center") }
    var mgDurationMs by remember { mutableLongStateOf(3_000L) }
    // Step 15 MG2/MG3 panel state.
    var mgShapeKind by remember { mutableStateOf("rect") }
    var mgShapeSize by remember { mutableFloatStateOf(0.28f) }
    var mgCorner by remember { mutableFloatStateOf(0.08f) }
    var mgChartData by remember { mutableStateOf("10,25,18,30") }
    var mgMaskKind by remember { mutableStateOf("none") }
    var kfLayerId by remember { mutableStateOf("main") }
    var kfProperty by remember { mutableStateOf("scale") }
    var kfValue by remember { mutableFloatStateOf(1.2f) }
    var kfEasing by remember { mutableStateOf(MgEasing.EASE_IN_OUT) }
    var brandLogo by remember { mutableStateOf("") }
    var trackPoints by remember { mutableStateOf<List<Mg2.TrackPoint>>(emptyList()) }
    var trackX by remember { mutableFloatStateOf(0.5f) }
    var trackY by remember { mutableFloatStateOf(0.5f) }
    var beatMarkersMs by remember { mutableStateOf<List<Long>>(emptyList()) }
    var mediaUris by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val voiceRecorder = remember { VoiceRecorderHolder() }
    // Effects round panel state.
    var effectCategory by remember { mutableStateOf<String?>(null) }
    var lastEffectType by remember { mutableStateOf<String?>(null) }

    fun applyCommand(command: TimelineCommand, successMessage: String) {
        val current = project ?: return
        when (val result = engine.apply(current, command, null)) {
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

    fun applyRound(commands: List<TimelineCommand>, successMessage: String) {
        val current = project ?: return
        when (val result = engine.applyRound(current, commands, UUID.randomUUID().toString())) {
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

    fun addOverlayText(text: String, label: String) {
        val current = project ?: return
        val overlay = current.tracks.firstOrNull { it.type == TrackType.OVERLAY }
        if (overlay == null) {
            status = "Overlay track নেই।"
            return
        }
        // Place at the playhead, shifting right past any overlap.
        var start = playheadMs
        val duration = 3_000L
        var moved = true
        while (moved) {
            moved = false
            for (clip in overlay.clips) {
                if (start < clip.endMs && start + duration > clip.startMs) {
                    start = clip.endMs
                    moved = true
                }
            }
        }
        applyCommand(
            AddClip(
                trackId = overlay.id,
                clip = Clip(
                    id = UUID.randomUUID().toString(),
                    sourceId = "text",
                    sourceInMs = 0L,
                    sourceOutMs = duration,
                    startMs = start,
                    createdBy = CreatedBy.USER,
                    text = text,
                ),
                actor = CreatedBy.USER,
                reason = "manual $label",
            ),
            "$label যোগ হয়েছে ${start / 1000.0} সেকেন্ডে (৩ সেকেন্ড)। Preview-তে দেখা যাবে।",
        )
    }

    /** Step 13: add an MG1 graphics clip at the playhead. */
    fun addGraphics() {
        val current = project ?: return
        val overlay = current.tracks.firstOrNull { it.type == TrackType.OVERLAY }
        if (overlay == null) {
            status = "Overlay track নেই।"
            return
        }
        val text = mgText.trim()
        if (text.isEmpty() && mgTemplateId != MgTemplates.SHAPE &&
            mgTemplateId != MgTemplates.CHART
        ) {
            status = "Graphics-এর লেখা আগে লেখো।"
            return
        }
        if (mgTemplateId == MgTemplates.CHART &&
            Mg2.parseChartData(mgChartData).isEmpty()
        ) {
            status = "Chart-এর সংখ্যা লেখো, যেমন 10,25,18"
            return
        }
        var start = playheadMs
        var moved = true
        while (moved) {
            moved = false
            for (clip in overlay.clips) {
                if (start < clip.endMs && start + mgDurationMs > clip.startMs) {
                    start = clip.endMs
                    moved = true
                }
            }
        }
        val params = MgParams(
            templateId = mgTemplateId, text = text, subtext = mgSubtext.trim(),
            colorArgb = mgColorArgb, position = mgPosition, durationMs = mgDurationMs,
            shapeKind = mgShapeKind, shapeSizeFraction = mgShapeSize.toDouble(),
            cornerFraction = mgCorner.toDouble(), chartData = mgChartData,
            maskKind = mgMaskKind,
        )
        val clipId = UUID.randomUUID().toString()
        val scene = MgTemplates.buildScene("scene-$clipId", params)
        applyCommand(
            AddClip(
                trackId = overlay.id,
                clip = Clip(
                    id = clipId, sourceId = "mg", sourceInMs = 0L,
                    sourceOutMs = mgDurationMs, startMs = start,
                    createdBy = CreatedBy.USER, text = text,
                    motionGraphicsSceneId = scene.id,
                    mgSceneJson = MgSceneJson.encode(scene, params),
                ),
                actor = CreatedBy.USER, reason = "manual graphics",
            ),
            "Graphics যোগ হয়েছে ${start / 1000.0} সেকেন্ডে। Preview-তে animation দেখা যাবে।",
        )
        selectedClipId = clipId
    }

    /** Step 13: write panel params back into the selected MG clip. */
    fun updateSelectedGraphics() {
        val clip = project?.let { p -> selectedClipId?.let { p.clipById(it) } }
        if (clip == null || clip.mgSceneJson == null) {
            status = "আগে timeline থেকে একটা Graphics clip বেছে নাও।"
            return
        }
        val text = mgText.trim()
        if (text.isEmpty() && mgTemplateId != MgTemplates.SHAPE &&
            mgTemplateId != MgTemplates.CHART
        ) {
            status = "Graphics-এর লেখা ফাঁকা হতে পারবে না।"
            return
        }
        val params = MgParams(
            templateId = mgTemplateId, text = text, subtext = mgSubtext.trim(),
            colorArgb = mgColorArgb, position = mgPosition,
            durationMs = clip.durationMs,
            shapeKind = mgShapeKind, shapeSizeFraction = mgShapeSize.toDouble(),
            cornerFraction = mgCorner.toDouble(), chartData = mgChartData,
            maskKind = mgMaskKind,
        )
        val scene = MgTemplates.buildScene(
            clip.motionGraphicsSceneId ?: "scene-${clip.id}", params,
        )
        applyCommand(
            SetMgScene(
                clipId = clip.id,
                mgSceneJson = MgSceneJson.encode(scene, params),
                text = text, actor = CreatedBy.USER, reason = "edit graphics",
            ),
            "Graphics বদলানো হয়েছে। Preview-তে দেখো।",
        )
    }

    /** Step 13: load selected MG clip params into the panel. */
    fun loadSelectedGraphics() {
        val clip = project?.let { p -> selectedClipId?.let { p.clipById(it) } }
        val decoded = MgSceneJson.decode(clip?.mgSceneJson)
        if (decoded == null) {
            status = "বাছাই করা clip-টা Graphics নয়।"
            return
        }
        val params = decoded.second
        mgTemplateId = params.templateId
        mgText = params.text
        mgSubtext = params.subtext
        mgColorArgb = params.colorArgb
        mgPosition = params.position
        mgDurationMs = params.durationMs
        mgShapeKind = params.shapeKind
        mgShapeSize = params.shapeSizeFraction.toFloat()
        mgCorner = params.cornerFraction.toFloat()
        mgChartData = params.chartData
        mgMaskKind = params.maskKind
        kfLayerId = decoded.first.layers.firstOrNull()?.id ?: "main"
        status = "Graphics-এর তথ্য panel-এ আনা হয়েছে। বদলে \"বদলাও\" চাপো।"
    }

    /** Step 15: apply an edited scene to the selected MG clip. */
    fun applyEditedScene(
        transform: (com.aivideoeditor.timeline.MgScene) ->
            com.aivideoeditor.timeline.MgScene,
        success: String,
    ) {
        val clip = project?.let { p -> selectedClipId?.let { p.clipById(it) } }
        val decoded = MgSceneJson.decode(clip?.mgSceneJson)
        if (clip == null || decoded == null) {
            status = "আগে timeline থেকে একটা Graphics clip বেছে নাও।"
            return
        }
        try {
            val edited = transform(decoded.first)
            applyCommand(
                SetMgScene(
                    clipId = clip.id,
                    mgSceneJson = MgSceneJson.encode(edited, decoded.second),
                    text = clip.text ?: decoded.second.text,
                    actor = CreatedBy.USER, reason = "mg2 edit",
                ),
                success,
            )
        } catch (e: IllegalArgumentException) {
            status = "হয়নি: ${e.message}"
        }
    }

    fun addKeyframeAtPlayhead() {
        val clip = project?.let { p -> selectedClipId?.let { p.clipById(it) } }
            ?: run {
                status = "আগে Graphics clip বেছে নাও।"
                return
            }
        val localMs = (playheadMs - clip.startMs).coerceIn(0L, clip.durationMs)
        applyEditedScene(
            { scene ->
                Mg2.upsertKeyframe(
                    scene, kfLayerId,
                    MgKeyframe(localMs, kfProperty, kfValue.toDouble(), kfEasing),
                )
            },
            "Keyframe যোগ হয়েছে ${localMs}ms-এ ($kfProperty=$kfValue)। Preview চালিয়ে দেখো।",
        )
    }

    fun detectBeats() {
        val current = project ?: return
        val music = current.tracks.firstOrNull { it.type == TrackType.MUSIC }
            ?.clips?.firstOrNull()
        val uriString = music?.let { mediaUris[it.sourceId] }
        if (music == null || uriString == null) {
            status = "আগে music যোগ করো, তারপর beat খোঁজো।"
            return
        }
        status = "Music বিশ্লেষণ হচ্ছে…"
        Thread {
            val decoded = MediaAnalysis.decodeAudioMono(
                context, android.net.Uri.parse(uriString),
            )
            val beats = if (decoded == null) {
                emptyList()
            } else {
                val windows = FootageAnalysis.rmsWindows(
                    decoded.samples, decoded.sampleRate, windowMs = 50L,
                )
                Mg2.detectBeats(windows, windowMs = 50L)
                    .map { it + music.startMs }
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                beatMarkersMs = beats
                status = if (beats.isEmpty()) {
                    "Beat পাওয়া যায়নি (music খুব শান্ত হতে পারে)।"
                } else {
                    "${beats.size}টা beat marker ruler-এ দেখা যাচ্ছে (লাল দাগ)।"
                }
            }
        }.start()
    }

    fun onAudioAdded(
        updated: Project?,
        mediaName: String?,
        error: String?,
        label: String,
    ) {
        // Repository callbacks arrive on its IO thread; post to main.
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            if (updated != null) {
                project = updated
                if (mediaName != null) {
                    val clip = updated.tracks.flatMap { it.clips }
                        .maxByOrNull { it.startMs }
                    if (clip != null) {
                        mediaNames = mediaNames + (clip.sourceId to mediaName)
                        selectedClipId = clip.id
                    }
                }
                status = "$label যোগ হয়েছে। Preview-তে শুনতে পাবে।"
            } else {
                status = "হয়নি: ${error ?: "অজানা সমস্যা"}"
            }
        }
    }

    fun startRecording() {
        val current = project
        if (current == null) {
            status = "আগে project বানাও।"
            return
        }
        try {
            val dir = File(context.filesDir, "voiceover").apply { mkdirs() }
            val file = File(dir, "voice-${System.currentTimeMillis()}.m4a")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioSamplingRate(44100)
            recorder.setAudioEncodingBitRate(128000)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
            voiceRecorder.recorder = recorder
            voiceRecorder.file = file
            voiceRecorder.startPlayheadMs = playheadMs
            recording = true
            status = "Recording চলছে… শেষ হলে থামাও চাপো।"
        } catch (e: Exception) {
            recording = false
            status = "Recording শুরু হয়নি: ${e.message ?: "অজানা সমস্যা"}"
        }
    }

    fun stopRecording() {
        val current = project
        val recorder = voiceRecorder.recorder
        val file = voiceRecorder.file
        recording = false
        voiceRecorder.recorder = null
        voiceRecorder.file = null
        if (recorder == null || file == null || current == null) return
        try {
            recorder.stop()
        } catch (e: Exception) {
            status = "Recording খুব ছোট ছিল, যোগ হয়নি। আবার চেষ্টা করো।"
            runCatching { recorder.release() }
            return
        }
        runCatching { recorder.release() }
        status = "Voice-over যোগ হচ্ছে…"
        repository.addRecordedVoice(current, file, voiceRecorder.startPlayheadMs) { updated, media, error ->
            onAudioAdded(updated, media?.displayName, error, "Voice-over")
        }
    }

    val musicLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val current = project
        if (uri != null && current != null) {
            status = "Music যোগ হচ্ছে…"
            repository.importMusic(current, uri, playheadMs) { updated, media, error ->
                onAudioAdded(updated, media?.displayName, error, "Music")
            }
        }
    }

    val mediaImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val current = project
        if (uri != null && current != null) {
            status = "ভিডিও import হচ্ছে…"
            repository.importVideo(current, uri) { updated, media, error ->
                if (updated != null) {
                    project = updated
                    if (media != null) {
                        mediaNames = mediaNames + (media.id to media.displayName)
                        mediaUris = mediaUris + (media.id to media.uriString)
                    }
                    status = "ভিডিও যোগ হয়েছে। Timeline-এ clip দেখো।"
                } else {
                    status = "ভিডিও যোগ ব্যর্থ: ${error ?: "অজানা সমস্যা"}"
                }
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startRecording()
        } else {
            status = "Microphone-এর অনুমতি না দিলে voice-over record করা যাবে না।"
        }
    }

    val lottieLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        Thread {
            val json = try {
                context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()?.readText()
            } catch (e: Exception) {
                null
            }
            val info = json?.let { Mg2.parseLottieInfo(it) }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (info == null) {
                    status = "এটা ঠিক Lottie JSON নয়।"
                } else {
                    val current = project
                    val overlay = current?.tracks
                        ?.firstOrNull { it.type == TrackType.OVERLAY }
                    if (current == null || overlay == null) {
                        status = "আগে project বানাও।"
                    } else {
                        val duration = info.durationMs.coerceIn(1_000L, 15_000L)
                        var start = playheadMs
                        var moved = true
                        while (moved) {
                            moved = false
                            for (clip in overlay.clips) {
                                if (start < clip.endMs &&
                                    start + duration > clip.startMs
                                ) {
                                    start = clip.endMs
                                    moved = true
                                }
                            }
                        }
                        val params = MgParams(
                            templateId = MgTemplates.TITLE, text = info.name,
                            durationMs = duration,
                        )
                        val scene = com.aivideoeditor.timeline.MgScene(
                            id = "lottie-${System.nanoTime()}",
                            templateId = "lottie-placeholder",
                            durationMs = duration,
                            layers = listOf(
                                MgLottieLayer(
                                    id = "lottie", sourceId = info.name,
                                    xFraction = 0.25, yFraction = 0.25,
                                    widthFraction = 0.5, heightFraction = 0.5,
                                ),
                            ),
                        )
                        val clipId = UUID.randomUUID().toString()
                        applyCommand(
                            AddClip(
                                trackId = overlay.id,
                                clip = Clip(
                                    id = clipId, sourceId = "lottie",
                                    sourceInMs = 0L, sourceOutMs = duration,
                                    startMs = start, createdBy = CreatedBy.USER,
                                    text = info.name,
                                    motionGraphicsSceneId = scene.id,
                                    mgSceneJson = MgSceneJson.encode(scene, params),
                                ),
                                actor = CreatedBy.USER, reason = "lottie placeholder",
                            ),
                            "Lottie \"${info.name}\" যোগ হয়েছে: ${info.layerCount} layer, " +
                                "${info.frameRate}fps। এখন placeholder দেখাবে, " +
                                "আসল render পরে।",
                        )
                        selectedClipId = clipId
                    }
                }
            }
        }.start()
    }

    LaunchedEffect(Unit) {
        repository.loadLatest { loaded, media ->
            project = loaded
            // Step 12: show where the AI last changed something.
            if (AiSharedState.lastChangedClipId != null &&
                loaded?.clipById(AiSharedState.lastChangedClipId!!) != null
            ) {
                selectedClipId = AiSharedState.lastChangedClipId
                playheadMs = AiSharedState.playheadMs
            }
            mediaNames = media.associate { it.id to it.displayName }
            mediaUris = media.associate { it.id to it.uriString }
            status = if (loaded != null) {
                "Project: ${loaded.name}। Clip-এ tap করে বেছে নাও, টেনে সরাও।"
            } else {
                "কোনো project নেই। আগে Project tab-এ video import করো।"
            }
        }
    }

    val currentProject = project
    val selectedClip = currentProject?.let { p -> selectedClipId?.let { p.clipById(it) } }
    val timelineDurationMs = maxOf(currentProject?.durationMs ?: 0L, 10_000L) + 5_000L
    val timelineWidthDp = (timelineDurationMs / 1000f * pxPerSecond)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when (panel) {
                    "Media" -> "Media"
                    "Audio" -> "Audio"
                    "Text" -> "Text"
                    "Graphics" -> "Graphics"
                    "Effects" -> "Effects ✦"
                    "Transition" -> "Transition"
                    "Colour" -> "Colour"
                    else -> "Timeline"
                },
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
            )
            Text(
                "▶ ${"%.1f".format(playheadMs / 1000.0)}s",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF94A3B8),
            )
        }
        Text(
            status,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFCBD5E1),
            maxLines = 2,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = {
                pxPerSecond = (pxPerSecond / 1.5f).coerceAtLeast(8f)
            }) { Text("−") }
            OutlinedButton(onClick = {
                pxPerSecond = (pxPerSecond * 1.5f).coerceAtMost(240f)
            }) { Text("+") }
            OutlinedButton(
                enabled = currentProject != null,
                onClick = {
                    val p = currentProject ?: return@OutlinedButton
                    val undone = engine.undo(p)
                    if (undone != null) {
                        project = undone
                        repository.save(undone)
                        status = "Undo হয়েছে।"
                    } else {
                        status = "Undo করার কিছু নেই।"
                    }
                },
            ) { Text("Undo") }
            OutlinedButton(
                enabled = currentProject != null,
                onClick = {
                    val p = currentProject ?: return@OutlinedButton
                    val redone = engine.redo(p)
                    if (redone != null) {
                        project = redone
                        repository.save(redone)
                        status = "Redo হয়েছে।"
                    } else {
                        status = "Redo করার কিছু নেই।"
                    }
                },
            ) { Text("Redo") }
        }

        if (currentProject == null) {
            Text("আগে Project tab থেকে video import করো, তারপর এখানে timeline দেখা যাবে।")
            return@Column
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.width(64.dp)) {
                Box(modifier = Modifier.height(28.dp)) {
                    Text("সময়", style = MaterialTheme.typography.bodySmall)
                }
                currentProject.tracks.forEach { track ->
                    Box(
                        modifier = Modifier.height(44.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            trackLabel(track.type),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
            ) {
                val totalHeightDp = 28 + currentProject.tracks.size * 44
                Box(
                    modifier = Modifier
                        .width(timelineWidthDp.dp)
                        .height(totalHeightDp.dp),
                ) {
                    Column {
                        // Ruler: tap or drag to move the playhead.
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .pointerInput(pxPerSecond) {
                                    detectTapGestures { offset ->
                                        playheadMs = (offset.x / density.density /
                                            pxPerSecond * 1000f).roundToLong().coerceAtLeast(0L)
                                    }
                                }
                                .pointerInput(pxPerSecond) {
                                    detectHorizontalDragGestures { change, _ ->
                                        change.consume()
                                        playheadMs = (change.position.x / density.density /
                                            pxPerSecond * 1000f).roundToLong().coerceAtLeast(0L)
                                    }
                                },
                        ) {
                            val stepSec = when {
                                pxPerSecond >= 80f -> 1
                                pxPerSecond >= 30f -> 5
                                else -> 10
                            }
                            var sec = 0
                            while (sec * 1000L <= timelineDurationMs) {
                                Text(
                                    "${sec}s",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.offset(x = (sec * pxPerSecond).dp),
                                )
                                sec += stepSec
                            }
                            // Step 15 beat markers (red ticks).
                            for (beatMs in beatMarkersMs) {
                                Box(
                                    modifier = Modifier
                                        .offset(x = (beatMs / 1000f * pxPerSecond).dp)
                                        .width(2.dp)
                                        .height(28.dp)
                                        .background(Color.Red),
                                )
                            }
                        }

                        currentProject.tracks.forEachIndexed { trackIndex, track ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .background(
                                        if (trackIndex % 2 == 0) {
                                            MaterialTheme.colorScheme.surface
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        },
                                    ),
                            ) {
                                track.clips.forEach { clip ->
                                    val clipWidthDp =
                                        (clip.durationMs / 1000f * pxPerSecond).coerceAtLeast(28f)
                                    val isSelected = clip.id == selectedClipId
                                    val isAiChanged = clip.id == AiSharedState.lastChangedClipId
                                    val dragPx =
                                        if (clip.id == dragClipId) dragOffsetPx else 0f
                                    Box(
                                        modifier = Modifier
                                            .offset {
                                                IntOffset(
                                                    x = ((clip.startMs / 1000f * pxPerSecond) *
                                                        density.density + dragPx).roundToInt(),
                                                    y = 4,
                                                )
                                            }
                                            .width(clipWidthDp.dp)
                                            .height(36.dp)
                                            .background(clipColor(track.type))
                                            .border(
                                                width = if (isSelected || isAiChanged) 3.dp else 1.dp,
                                                color = when {
                                                    isAiChanged -> Color.Red
                                                    isSelected -> MaterialTheme.colorScheme.primary
                                                    else -> Color.DarkGray
                                                },
                                            )
                                            .clickable { selectedClipId = clip.id }
                                            .pointerInput(clip.id, pxPerSecond) {
                                                detectHorizontalDragGestures(
                                                    onDragStart = {
                                                        selectedClipId = clip.id
                                                        dragClipId = clip.id
                                                        dragOffsetPx = 0f
                                                    },
                                                    onDragEnd = {
                                                        val deltaMs = (dragOffsetPx /
                                                            density.density / pxPerSecond *
                                                            1000f).roundToLong()
                                                        dragClipId = null
                                                        dragOffsetPx = 0f
                                                        if (abs(deltaMs) >= 100L) {
                                                            val latest = project
                                                            val latestClip =
                                                                latest?.clipById(clip.id)
                                                            val latestTrack =
                                                                latest?.trackOf(clip.id)
                                                            if (latestClip != null &&
                                                                latestTrack != null
                                                            ) {
                                                                applyCommand(
                                                                    MoveClip(
                                                                        clipId = clip.id,
                                                                        toTrackId = latestTrack.id,
                                                                        toStartMs = (latestClip
                                                                            .startMs + deltaMs)
                                                                            .coerceAtLeast(0L),
                                                                        actor = CreatedBy.USER,
                                                                        reason = "timeline drag",
                                                                    ),
                                                                    "Clip সরানো হয়েছে।",
                                                                )
                                                            }
                                                        }
                                                    },
                                                    onDragCancel = {
                                                        dragClipId = null
                                                        dragOffsetPx = 0f
                                                    },
                                                ) { change, dragAmount ->
                                                    change.consume()
                                                    dragOffsetPx += dragAmount
                                                }
                                            }
                                            .padding(2.dp),
                                    ) {
                                        Column {
                                            Text(
                                                clip.text
                                                    ?: mediaNames[clip.sourceId]
                                                    ?: trackLabel(track.type),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            WaveformPlaceholder(clip, clipWidthDp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Playhead line over ruler + tracks.
                    Box(
                        modifier = Modifier
                            .offset(x = (playheadMs / 1000f * pxPerSecond).dp)
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(Color.Red),
                    )
                }
            }
        }


        if (panel == "Media") {
            Button(
                onClick = { mediaImportLauncher.launch(arrayOf("video/*")) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("＋ ভিডিও যোগ করো")
            }
            val allClips = currentProject.tracks.flatMap { it.clips }
            if (allClips.isEmpty()) {
                Text("এখনো কোনো clip নেই। প্রথমে ভিডিও যোগ করো।")
            } else {
                Text("Clip (${allClips.size}টি) — tap করে বেছে নাও:", style = MaterialTheme.typography.labelMedium)
                for (clip in allClips) {
                    OutlinedButton(onClick = {
                        selectedClipId = clip.id
                        playheadMs = clip.startMs
                    }) {
                        Text(
                            (mediaNames[clip.sourceId] ?: clip.text ?: clip.sourceId) +
                                " • ${clip.durationMs / 1000.0}s",
                        )
                    }
                }
            }
        }

        if (selectedClip == null && panel != "Media" && panel != "Timeline") {
            Text(
                "আগে উপরে timeline-এ একটা clip-এ tap করে বেছে নাও।",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF94A3B8),
            )
        }
        if (selectedClip != null) {
            Text(
                "Clip ${selectedClip.startMs / 1000.0}s–${selectedClip.endMs / 1000.0}s" +
                    " (${selectedClip.durationMs / 1000.0}s)" +
                    if (selectedClip.locked) " 🔒" else "" +
                    if (selectedClip.effects.isNotEmpty()) {
                        " • ✦ ${selectedClip.effects.size} effect"
                    } else {
                        ""
                    },
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF93C5FD),
            )
            if (panel == "Timeline") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    trimStart(selectedClip, -500L) { cmd -> applyCommand(cmd, "শুরু trim হয়েছে।") }
                }) { Text("শুরু −0.5s") }
                Button(onClick = {
                    trimStart(selectedClip, 500L) { cmd -> applyCommand(cmd, "শুরু বাড়ানো হয়েছে।") }
                }) { Text("শুরু +0.5s") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    trimEnd(selectedClip, -500L) { cmd -> applyCommand(cmd, "শেষ trim হয়েছে।") }
                }) { Text("শেষ −0.5s") }
                Button(onClick = {
                    trimEnd(selectedClip, 500L) { cmd -> applyCommand(cmd, "শেষ বাড়ানো হয়েছে।") }
                }) { Text("শেষ +0.5s") }
            }

            Text(
                "Speed: ${selectedClip.speed}x, ঘূর্ণন: ${selectedClip.transform.rotationDegrees}°, " +
                    "filter: ${selectedClip.color.lookId ?: "স্বাভাবিক"}",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    applyCommand(
                        SplitClip(selectedClip.id, playheadMs, CreatedBy.USER, "manual split"),
                        "Playhead-এ clip কাটা হয়েছে।",
                    )
                }) { Text("কাটো (split)") }
                OutlinedButton(onClick = {
                    applyCommand(
                        DeleteClip(selectedClip.id, CreatedBy.USER, "manual delete"),
                        "Clip মুছে ফেলা হয়েছে। Undo দিয়ে ফেরানো যাবে।",
                    )
                    selectedClipId = null
                }) { Text("মুছো") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    swapWithNeighbor(currentProject, selectedClip, -1) { cmds ->
                        applyRound(cmds, "Clip আগেরটার সঙ্গে জায়গা বদলেছে।")
                    }
                }) { Text("◀ আগে") }
                OutlinedButton(onClick = {
                    swapWithNeighbor(currentProject, selectedClip, 1) { cmds ->
                        applyRound(cmds, "Clip পরেরটার সঙ্গে জায়গা বদলেছে।")
                    }
                }) { Text("পরে ▶") }
            }
            Text("Speed বেছে নাও:", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.5, 1.0, 1.5, 2.0).forEach { speed ->
                    OutlinedButton(onClick = {
                        applyCommand(
                            SetSpeed(selectedClip.id, speed, CreatedBy.USER, "manual speed"),
                            "Speed ${speed}x করা হয়েছে।",
                        )
                    }) { Text("${speed}x") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val rotated = selectedClip.transform.copy(
                        rotationDegrees = (selectedClip.transform.rotationDegrees + 90.0) % 360.0,
                    )
                    applyCommand(
                        SetTransform(selectedClip.id, rotated, CreatedBy.USER, "manual rotate"),
                        "Clip ৯০° ঘোরানো হয়েছে। Preview-তে দেখা যাবে।",
                    )
                }) { Text("ঘোরাও ৯০°") }
                OutlinedButton(onClick = {
                    val next = nextCrop(selectedClip)
                    applyCommand(
                        SetTransform(selectedClip.id, next, CreatedBy.USER, "manual crop"),
                        "Crop বদলানো হয়েছে (export-এ crop এখনো আসে না)।",
                    )
                }) { Text("Crop বদলাও") }
            }
            }
            if (panel == "Colour") {
            // ---- Step 14: colour looks + sliders ----
            Text("রঙের Look বেছে নাও:", style = MaterialTheme.typography.bodySmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LookPresets.all.forEach { preset ->
                    OutlinedButton(onClick = {
                        applyCommand(
                            ApplyLook(selectedClip.id, preset.color, CreatedBy.USER, "manual look"),
                            "Look: ${preset.nameBn} লাগানো হয়েছে।",
                        )
                    }) { Text(preset.nameBn) }
                }
            }
            val colorDraft = remember(selectedClip.id, selectedClip.color) {
                mutableStateOf(selectedClip.color)
            }
            Text("উজ্জ্বলতা: ${(colorDraft.value.exposure * 100).toInt()}", style = MaterialTheme.typography.bodySmall)
            Slider(
                value = colorDraft.value.exposure.toFloat(),
                onValueChange = { colorDraft.value = colorDraft.value.copy(exposure = it.toDouble()) },
                onValueChangeFinished = {
                    applyCommand(
                        ApplyLook(selectedClip.id, colorDraft.value, CreatedBy.USER, "manual colour"),
                        "রঙ বদলানো হয়েছে।",
                    )
                },
                valueRange = -1f..1f,
            )
            Text("Contrast: ${(colorDraft.value.contrast * 100).toInt()}", style = MaterialTheme.typography.bodySmall)
            Slider(
                value = colorDraft.value.contrast.toFloat(),
                onValueChange = { colorDraft.value = colorDraft.value.copy(contrast = it.toDouble()) },
                onValueChangeFinished = {
                    applyCommand(
                        ApplyLook(selectedClip.id, colorDraft.value, CreatedBy.USER, "manual colour"),
                        "রঙ বদলানো হয়েছে।",
                    )
                },
                valueRange = -1f..1f,
            )
            Text("Saturation: ${(colorDraft.value.saturation * 100).toInt()}", style = MaterialTheme.typography.bodySmall)
            Slider(
                value = colorDraft.value.saturation.toFloat(),
                onValueChange = { colorDraft.value = colorDraft.value.copy(saturation = it.toDouble()) },
                onValueChangeFinished = {
                    applyCommand(
                        ApplyLook(selectedClip.id, colorDraft.value, CreatedBy.USER, "manual colour"),
                        "রঙ বদলানো হয়েছে।",
                    )
                },
                valueRange = -1f..1f,
            )
            Text("Temperature (ঠান্ডা ←→ উষ্ণ): ${(colorDraft.value.temperature * 100).toInt()}", style = MaterialTheme.typography.bodySmall)
            Slider(
                value = colorDraft.value.temperature.toFloat(),
                onValueChange = { colorDraft.value = colorDraft.value.copy(temperature = it.toDouble()) },
                onValueChangeFinished = {
                    applyCommand(
                        ApplyLook(selectedClip.id, colorDraft.value, CreatedBy.USER, "manual colour"),
                        "রঙ বদলানো হয়েছে।",
                    )
                },
                valueRange = -1f..1f,
            )

            }
            if (panel == "Transition") {
            // ---- Step 14: transition panel (preset + duration) ----
            Text(
                "Transition (এই clip শুরুর সময়): " +
                    (selectedClip.transitionIn?.let { "${it.type}, ${it.durationMs / 1000.0}s" }
                        ?: "নেই"),
                style = MaterialTheme.typography.bodySmall,
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TransitionPresets.all.forEach { preset ->
                    OutlinedButton(onClick = {
                        applyCommand(
                            AddTransition(
                                selectedClip.id,
                                Transition(
                                    preset.type,
                                    minOf(preset.defaultDurationMs, selectedClip.durationMs),
                                ),
                                CreatedBy.USER, "manual transition",
                            ),
                            "Transition: ${preset.nameBn} লাগানো হয়েছে। Preview-তে দেখো।",
                        )
                    }) { Text(preset.nameBn) }
                }
            }
            Text("Transition-এর সময়:", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(300L, 500L, 800L, 1200L).forEach { durationMs ->
                    OutlinedButton(onClick = {
                        val type = selectedClip.transitionIn?.type ?: TransitionPresets.FADE
                        applyCommand(
                            AddTransition(
                                selectedClip.id,
                                Transition(type, minOf(durationMs, selectedClip.durationMs)),
                                CreatedBy.USER, "manual transition duration",
                            ),
                            "Transition ${durationMs / 1000.0}s করা হয়েছে।",
                        )
                    }) { Text("${durationMs / 1000.0}s") }
                }
            }

            }
            if (panel == "Effects") {
            // ---- Effects round: category chips + gradient tile grid ----
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val chips = listOf<Pair<String?, String>>(null to "সব") +
                    EffectPresets.CATEGORIES.map { it.first to it.second }
                for ((category, label) in chips) {
                    val selected = effectCategory == category
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (selected) Color(0xFF2563EB) else Color(0xFF1E293B),
                            )
                            .border(
                                1.dp,
                                if (selected) Color(0xFF60A5FA) else Color(0x22FFFFFF),
                                RoundedCornerShape(999.dp),
                            )
                            .clickable { effectCategory = category }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            label,
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                if (selectedClip.effects.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFF7F1D1D))
                            .clickable {
                                applyCommand(
                                    SetEffects(
                                        selectedClip.id, emptyList(),
                                        CreatedBy.USER, "effects off",
                                    ),
                                    "সব effect বন্ধ করা হয়েছে।",
                                )
                                lastEffectType = null
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            "সব বন্ধ ✕",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
            val visiblePresets = EffectPresets.byCategory(effectCategory)
            for (rowPresets in visiblePresets.chunked(4)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (preset in rowPresets) {
                        val active = selectedClip.effects
                            .firstOrNull { it.type == preset.type }
                        val gradient = when (preset.category) {
                            EffectPresets.CAT_MOTION -> listOf(
                                Color(0xFF1D4ED8), Color(0xFF0EA5E9),
                            )
                            EffectPresets.CAT_BLUR_GLOW -> listOf(
                                Color(0xFF7C3AED), Color(0xFFEC4899),
                            )
                            EffectPresets.CAT_COLOUR -> listOf(
                                Color(0xFFF59E0B), Color(0xFFEF4444),
                            )
                            else -> listOf(Color(0xFF059669), Color(0xFF14B8A6))
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.linearGradient(gradient))
                                .border(
                                    if (active != null) 2.dp else 1.dp,
                                    if (active != null) {
                                        Color.White
                                    } else {
                                        Color(0x33FFFFFF)
                                    },
                                    RoundedCornerShape(14.dp),
                                )
                                .clickable {
                                    if (active != null) {
                                        applyCommand(
                                            SetEffects(
                                                selectedClip.id,
                                                selectedClip.effects
                                                    .filter { it.type != preset.type },
                                                CreatedBy.USER, "effect off",
                                            ),
                                            "${preset.nameBn} বন্ধ।",
                                        )
                                        if (lastEffectType == preset.type) {
                                            lastEffectType = null
                                        }
                                    } else {
                                        val effect = EffectPresets.make(
                                            preset.type, "fx-${System.nanoTime()}",
                                        )
                                        if (effect != null) {
                                            applyCommand(
                                                SetEffects(
                                                    selectedClip.id,
                                                    selectedClip.effects + effect,
                                                    CreatedBy.USER, "effect on",
                                                ),
                                                "${preset.nameBn} চালু ✓ Preview-তে দেখো।",
                                            )
                                            lastEffectType = preset.type
                                        }
                                    }
                                }
                                .padding(6.dp),
                        ) {
                            Column {
                                Text(
                                    if (active != null) "✓" else "✦",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                                Text(
                                    preset.nameBn,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    // Keep tile widths even on a short last row.
                    repeat(4 - rowPresets.size) {
                        Box(modifier = Modifier.weight(1f).height(58.dp))
                    }
                }
            }
            // Intensity slider for the last touched / last active effect.
            val focusEffect = selectedClip.effects
                .firstOrNull { it.type == lastEffectType }
                ?: selectedClip.effects.lastOrNull()
            if (focusEffect != null) {
                val preset = EffectPresets.byType(focusEffect.type)
                if (preset != null) {
                    val paramName = preset.params.keys.first()
                    val range = preset.params.getValue(paramName)
                    val paramDraft = remember(selectedClip.id, focusEffect) {
                        mutableFloatStateOf(
                            EffectPresets.param(focusEffect, paramName).toFloat(),
                        )
                    }
                    Text(
                        "${preset.nameBn} • শক্তি ${"%.2f".format(paramDraft.floatValue)}" +
                            " — ${preset.descriptionBn}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCBD5E1),
                    )
                    Slider(
                        value = paramDraft.floatValue,
                        onValueChange = { paramDraft.floatValue = it },
                        onValueChangeFinished = {
                            val updated = EffectPresets.make(
                                preset.type, focusEffect.id,
                                paramDraft.floatValue.toDouble(),
                            )
                            if (updated != null) {
                                applyCommand(
                                    SetEffects(
                                        selectedClip.id,
                                        selectedClip.effects.map {
                                            if (it.type == preset.type) updated else it
                                        },
                                        CreatedBy.USER, "effect param",
                                    ),
                                    "${preset.nameBn} বদলানো হয়েছে।",
                                )
                            }
                        },
                        valueRange = range.first.toFloat()..range.second.toFloat(),
                    )
                }
            } else {
                Text(
                    "Tile-এ tap করলেই effect চালু। একসঙ্গে অনেকগুলো চলবে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8),
                )
            }
            }
            if (panel == "Audio") {
            Text(
                "শব্দ (ধাপ ৯): volume ${(selectedClip.audio.volume * 100).toInt()}%, " +
                    "fade in ${selectedClip.audio.fadeInMs / 1000.0}s, " +
                    "fade out ${selectedClip.audio.fadeOutMs / 1000.0}s" +
                    if (selectedClip.audio.duckUnderVoice) ", ducking চালু" else "",
                style = MaterialTheme.typography.bodySmall,
            )
            val volumeDraft = remember(selectedClip.id, selectedClip.audio.volume) {
                mutableFloatStateOf(selectedClip.audio.volume.toFloat())
            }
            Text("Volume: ${(volumeDraft.floatValue * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
            Slider(
                value = volumeDraft.floatValue,
                onValueChange = { volumeDraft.floatValue = it },
                onValueChangeFinished = {
                    applyCommand(
                        SetAudio(
                            selectedClip.id,
                            selectedClip.audio.copy(volume = volumeDraft.floatValue.toDouble()),
                            CreatedBy.USER,
                            "manual volume",
                        ),
                        "Volume ${(volumeDraft.floatValue * 100).toInt()}% করা হয়েছে।",
                    )
                },
                valueRange = 0f..1.5f,
            )
            Text("Fade in বেছে নাও:", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0L, 500L, 1000L, 2000L).forEach { fadeMs ->
                    OutlinedButton(onClick = {
                        applyCommand(
                            SetAudio(
                                selectedClip.id,
                                selectedClip.audio.copy(fadeInMs = fadeMs),
                                CreatedBy.USER,
                                "manual fade in",
                            ),
                            "Fade in ${fadeMs / 1000.0}s করা হয়েছে।",
                        )
                    }) { Text("${fadeMs / 1000.0}s") }
                }
            }
            Text("Fade out বেছে নাও:", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0L, 500L, 1000L, 2000L).forEach { fadeMs ->
                    OutlinedButton(onClick = {
                        applyCommand(
                            SetAudio(
                                selectedClip.id,
                                selectedClip.audio.copy(fadeOutMs = fadeMs),
                                CreatedBy.USER,
                                "manual fade out",
                            ),
                            "Fade out ${fadeMs / 1000.0}s করা হয়েছে।",
                        )
                    }) { Text("${fadeMs / 1000.0}s") }
                }
            }
            OutlinedButton(onClick = {
                val next = !selectedClip.audio.duckUnderVoice
                applyCommand(
                    SetAudio(
                        selectedClip.id,
                        selectedClip.audio.copy(duckUnderVoice = next),
                        CreatedBy.USER,
                        "manual ducking",
                    ),
                    if (next) {
                        "Ducking চালু: কথা থাকলে এই clip-এর শব্দ কমে যাবে।"
                    } else {
                        "Ducking বন্ধ করা হয়েছে।"
                    },
                )
            }) {
                Text(
                    if (selectedClip.audio.duckUnderVoice) {
                        "Ducking বন্ধ করো"
                    } else {
                        "Ducking চালু করো (কথার সময় শব্দ কমবে)"
                    },
                )
            }
            }
        } else {
            if (panel in listOf("Timeline", "Colour", "Transition", "Effects", "Audio")) {
                Text("কোনো clip বাছাই করা হয়নি। উপরের timeline-এ clip-এ tap করো।")
            }
        }

        if (panel == "Text") {
        Text("Text ও sticker (playhead-এর জায়গায়, ৩ সেকেন্ড):", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { showTextDialog = true }) { Text("Text যোগ করো") }
            listOf("⭐", "❤️", "🔥", "👍").forEach { sticker ->
                OutlinedButton(onClick = { addOverlayText(sticker, "Sticker") }) {
                    Text(sticker)
                }
            }
        }
        Text(
            "Text/sticker Preview ও export দুটোতেই দেখা যাবে (export-এ স্থির)।",
            style = MaterialTheme.typography.bodySmall,
        )
        }
        if (panel == "Timeline") {
        // ---- Step 13: Style Packs ----
        Text("Style Pack (ভিডিওর ধরন):", style = MaterialTheme.typography.bodyMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (pack in BuiltInStylePacks.allWithVariants) {
                val enabled = true
                val label = when (pack.id) {
                    "youtube-v1" -> "YouTube 16:9"
                    "shorts-v1" -> "Shorts 9:16"
                    "documentary-v1" -> "Documentary 16:9"
                    "cinematic-v1" -> "Cinematic 2.39:1"
                    "cinematic-169-v1" -> "Cinematic 16:9"
                    "advertisement-v1" -> "Ad 16:9"
                    "advertisement-square-v1" -> "Ad 1:1"
                    else -> "Ad 9:16"
                }
                if (currentProject?.stylePackId == pack.id) {
                    Button(onClick = {}, enabled = enabled) { Text("✓ $label") }
                } else {
                    OutlinedButton(
                        enabled = enabled && currentProject != null,
                        onClick = {
                            applyCommand(
                                SetStylePack(pack.id, CreatedBy.USER, "choose style pack"),
                                "$label বেছে নেওয়া হয়েছে। ${StylePackSupport.hintBn(pack)}",
                            )
                        },
                    ) { Text(label) }
                }
            }
        }
        val chosenPack = StylePackSupport.byId(currentProject?.stylePackId)
        Text(
            if (chosenPack != null) {
                StylePackSupport.hintBn(chosenPack) +
                    " Subtitle-এর মাপ এই pack অনুযায়ী হবে।"
            } else {
                "ভিডিওর ধরন বেছে নাও—Preview ও Export-এর আকার সেই অনুযায়ী হবে।"
            },
            style = MaterialTheme.typography.bodySmall,
        )
        if (chosenPack?.type?.name == "YOUTUBE") {
            OutlinedButton(onClick = {
                mgTemplateId = MgTemplates.TITLE
                mgPosition = "center"
                status = "Chapter title-এর জন্য নিচের Graphics panel-এ অধ্যায়ের নাম লিখে যোগ করো।"
            }) { Text("Chapter title যোগ করো") }
        }
        if (chosenPack?.type?.name == "SHORTS") {
            Text(
                "মনে রাখো: প্রথম ২ সেকেন্ডেই hook, নইলে দর্শক সরে যাবে।",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        if (chosenPack != null && currentProject != null) {
            val hasCta = currentProject.tracks.flatMap { it.clips }.any { clip ->
                clip.mgSceneJson?.contains("mg1-ad-cta") == true
            }
            for (warning in PackRules.warnings(chosenPack, currentProject.durationMs, hasCta)) {
                Text("⚠ $warning", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (chosenPack?.type?.name == "ADVERTISEMENT") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    mgTemplateId = MgTemplates.AD_PROBLEM; mgPosition = "center"
                    status = "Graphics panel-এ সমস্যার লেখা দিয়ে যোগ করো (তোমার নিজের লেখা)।"
                }) { Text("Ad: সমস্যা") }
                OutlinedButton(onClick = {
                    mgTemplateId = MgTemplates.AD_SOLUTION; mgPosition = "center"
                    status = "Graphics panel-এ সমাধানের লেখা দিয়ে যোগ করো।"
                }) { Text("Ad: সমাধান") }
                OutlinedButton(onClick = {
                    mgTemplateId = MgTemplates.AD_CTA; mgPosition = "center"
                    status = "শেষের দিকে playhead রেখে call to action লিখে যোগ করো।"
                }) { Text("Ad: CTA") }
            }
        }
        if (chosenPack?.type?.name == "DOCUMENTARY") {
            OutlinedButton(onClick = {
                mgTemplateId = MgTemplates.LOWER_THIRD; mgPosition = "lower"
                status = "সাক্ষাৎকারের নাম ও পরিচিতি Graphics panel-এ লিখে যোগ করো।"
            }) { Text("সাক্ষাৎকারের নাম (Lower Third)") }
        }
        if (chosenPack?.type?.name == "CINEMATIC") {
            Text(
                "Cinematic: সব clip-এ একই Look দাও (clip বেছে Look panel), " +
                    "আর music-এর beat-এ cut রাখো।",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        }
        if (panel == "Graphics") {
        // ---- Step 13: Graphics panel (bottom property-panel style) ----
        Text(
            "Graphics (Title / Lower Third / Subtitle style, playhead-এর জায়গায়):",
            style = MaterialTheme.typography.bodyMedium,
        )
        for (template in MgTemplates.all) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (mgTemplateId == template.id) {
                    Button(onClick = {}) { Text("✓ ${template.nameBn}") }
                } else {
                    OutlinedButton(onClick = {
                        mgTemplateId = template.id
                        mgPosition = template.defaultPosition
                        mgDurationMs = template.defaultDurationMs
                    }) { Text(template.nameBn) }
                }
                Text(template.descriptionBn, style = MaterialTheme.typography.bodySmall)
            }
        }
        OutlinedTextField(
            value = mgText, onValueChange = { mgText = it },
            label = { Text("মূল লেখা (title / নাম / subtitle)") },
            modifier = Modifier.fillMaxWidth(), singleLine = false,
        )
        OutlinedTextField(
            value = mgSubtext, onValueChange = { mgSubtext = it },
            label = { Text("ছোট লেখা (পরিচিতি, ঐচ্ছিক)") },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
        )
        Text("রং বেছে নাও:", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val colors = listOf(
                "সাদা" to 0xFFFFFFFFL, "হলুদ" to 0xFFFFD54FL,
                "লাল" to 0xFFFF5252L, "সবুজ" to 0xFF69F0AEL,
                "নীল" to 0xFF40C4FFL, "কালো" to 0xFF000000L,
            )
            for ((label, argb) in colors) {
                if (mgColorArgb == argb) {
                    Button(onClick = {}) { Text("✓ $label") }
                } else {
                    OutlinedButton(onClick = { mgColorArgb = argb }) { Text(label) }
                }
            }
        }
        Text("জায়গা বেছে নাও:", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val positions = listOf(
                "top" to "উপরে", "center" to "মাঝে",
                "lower" to "নিচের দিকে", "bottom" to "একদম নিচে",
            )
            for ((value, label) in positions) {
                if (mgPosition == value) {
                    Button(onClick = {}) { Text("✓ $label") }
                } else {
                    OutlinedButton(onClick = { mgPosition = value }) { Text(label) }
                }
            }
        }
        Text("কতক্ষণ থাকবে:", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (seconds in listOf(2L, 3L, 4L, 5L)) {
                if (mgDurationMs == seconds * 1000L) {
                    Button(onClick = {}) { Text("✓ ${seconds}s") }
                } else {
                    OutlinedButton(onClick = { mgDurationMs = seconds * 1000L }) {
                        Text("${seconds}s")
                    }
                }
            }
        }
        if (mgTemplateId == MgTemplates.SHAPE) {
            Text("আকৃতি বেছে নাও:", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val shapes = listOf(
                    "rect" to "আয়ত", "circle" to "বৃত্ত", "line" to "লাইন",
                    "triangle" to "ত্রিভুজ", "star" to "তারা",
                )
                for ((value, label) in shapes) {
                    if (mgShapeKind == value) {
                        Button(onClick = {}) { Text("✓ $label") }
                    } else {
                        OutlinedButton(onClick = { mgShapeKind = value }) {
                            Text(label)
                        }
                    }
                }
            }
            Text(
                "মাপ: ${(mgShapeSize * 100).roundToInt()}%",
                style = MaterialTheme.typography.bodySmall,
            )
            Slider(
                value = mgShapeSize, onValueChange = { mgShapeSize = it },
                valueRange = 0.05f..0.9f,
            )
            Text(
                "কোণ গোল: ${(mgCorner * 100).roundToInt()}%",
                style = MaterialTheme.typography.bodySmall,
            )
            Slider(
                value = mgCorner, onValueChange = { mgCorner = it },
                valueRange = 0f..0.5f,
            )
        }
        if (mgTemplateId == MgTemplates.CHART) {
            OutlinedTextField(
                value = mgChartData, onValueChange = { mgChartData = it },
                label = { Text("Chart-এর সংখ্যা (যেমন 10,25,18,30)") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
        }
        Text("Mask (scene কেটে দেখানো):", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val masks = listOf("none" to "নেই", "rect" to "আয়ত", "circle" to "বৃত্ত")
            for ((value, label) in masks) {
                if (mgMaskKind == value) {
                    Button(onClick = {}) { Text("✓ $label") }
                } else {
                    OutlinedButton(onClick = { mgMaskKind = value }) { Text(label) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { addGraphics() }) { Text("Graphics যোগ করো") }
            OutlinedButton(onClick = { loadSelectedGraphics() }) {
                Text("বাছাই করা Graphics আনো")
            }
            OutlinedButton(onClick = { updateSelectedGraphics() }) { Text("বদলাও") }
        }
        Text(
            "Preview-তে animation দেখা যাবে; export-এও প্রতি 100ms-এ " +
                "ধাপে ধাপে animation বসবে, তাই দুটো প্রায় মিলবে।",
            style = MaterialTheme.typography.bodySmall,
        )

        // ---- Step 15: keyframe / camera / tracking / brand / beat ----
        Text(
            "Keyframe editor (বাছাই করা Graphics clip-এর জন্য):",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "আগে Graphics clip বেছে \"বাছাই করা Graphics আনো\" চাপো, " +
                "playhead যেখানে keyframe চাও সেখানে রাখো।",
            style = MaterialTheme.typography.bodySmall,
        )
        val selectedScene = MgSceneJson.decode(selectedClip?.mgSceneJson)?.first
        if (selectedScene != null) {
            Text("Layer বেছে নাও:", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (layer in selectedScene.layers) {
                    if (kfLayerId == layer.id) {
                        Button(onClick = {}) { Text("✓ ${layer.id}") }
                    } else {
                        OutlinedButton(onClick = { kfLayerId = layer.id }) {
                            Text(layer.id)
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val props = listOf(
                "offsetX" to "X সরানো", "offsetY" to "Y সরানো",
                "scale" to "মাপ", "rotation" to "ঘোরানো", "opacity" to "স্বচ্ছতা",
            )
            for ((value, label) in props) {
                if (kfProperty == value) {
                    Button(onClick = {}) { Text("✓ $label") }
                } else {
                    OutlinedButton(onClick = {
                        kfProperty = value
                        kfValue = when (value) {
                            "scale", "opacity" -> 1f
                            "rotation" -> 45f
                            else -> 0.2f
                        }
                    }) { Text(label) }
                }
            }
        }
        val kfRange = when (kfProperty) {
            "scale" -> 0.05f..3f
            "rotation" -> -360f..360f
            "opacity" -> 0f..1f
            else -> -1f..1f
        }
        Text("মান: $kfValue", style = MaterialTheme.typography.bodySmall)
        Slider(
            value = kfValue.coerceIn(kfRange.start, kfRange.endInclusive),
            onValueChange = { kfValue = it },
            valueRange = kfRange,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val easings = listOf(
                MgEasing.LINEAR to "Linear", MgEasing.EASE_IN to "Ease-in",
                MgEasing.EASE_OUT to "Ease-out",
                MgEasing.EASE_IN_OUT to "Ease-in-out", MgEasing.BOUNCE to "Bounce",
            )
            for ((value, label) in easings) {
                if (kfEasing == value) {
                    Button(onClick = {}) { Text("✓ $label") }
                } else {
                    OutlinedButton(onClick = { kfEasing = value }) { Text(label) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { addKeyframeAtPlayhead() }) {
                Text("Playhead-এ keyframe দাও")
            }
            OutlinedButton(onClick = {
                applyEditedScene(
                    { scene ->
                        Mg2.withCamera(
                            scene,
                            listOf(
                                MgKeyframe(0L, "scale", 1.0, MgEasing.EASE_IN_OUT),
                                MgKeyframe(
                                    scene.durationMs, "scale", 1.25,
                                    MgEasing.EASE_IN_OUT,
                                ),
                                MgKeyframe(0L, "offsetX", 0.0, MgEasing.EASE_IN_OUT),
                                MgKeyframe(
                                    scene.durationMs, "offsetX", -0.05,
                                    MgEasing.EASE_IN_OUT,
                                ),
                            ),
                        )
                    },
                    "2.5D camera zoom বসেছে। Preview চালিয়ে দেখো।",
                )
            }) { Text("2.5D camera zoom") }
        }
        if (selectedScene != null) {
            val layerFrames = selectedScene.layers
                .firstOrNull { it.id == kfLayerId }?.keyframes ?: emptyList()
            if (layerFrames.isEmpty()) {
                Text("এই layer-এ keyframe নেই।", style = MaterialTheme.typography.bodySmall)
            }
            for (frame in layerFrames.sortedBy { it.atMs }) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${frame.atMs}ms ${frame.property}=${frame.value} ${frame.easing}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedButton(onClick = {
                        applyEditedScene(
                            { scene ->
                                Mg2.removeKeyframe(
                                    scene, kfLayerId, frame.property, frame.atMs,
                                )
                            },
                            "Keyframe মুছে গেছে।",
                        )
                    }) { Text("মুছো") }
                }
            }
        }

        Text(
            "Manual tracking (নিজে point দাও, ML নয়):",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "Playhead রেখে X/Y ঠিক করে point যোগ করো; Graphics ওই পথে চলবে। " +
                "Point: ${trackPoints.size}টা",
            style = MaterialTheme.typography.bodySmall,
        )
        Text("X: ${(trackX * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall)
        Slider(value = trackX, onValueChange = { trackX = it }, valueRange = 0f..1f)
        Text("Y: ${(trackY * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall)
        Slider(value = trackY, onValueChange = { trackY = it }, valueRange = 0f..1f)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val clip = selectedClip
                if (clip == null) {
                    status = "আগে Graphics clip বেছে নাও।"
                } else {
                    val localMs = (playheadMs - clip.startMs)
                        .coerceIn(0L, clip.durationMs)
                    trackPoints = trackPoints + Mg2.TrackPoint(
                        localMs, trackX.toDouble(), trackY.toDouble(),
                    )
                    status = "Tracking point যোগ হয়েছে ${localMs}ms-এ।"
                }
            }) { Text("Point যোগ করো") }
            Button(onClick = {
                applyEditedScene(
                    { scene ->
                        Mg2.applyManualTrack(scene, kfLayerId, trackPoints, 0.5, 0.5)
                    },
                    "Manual tracking বসেছে। Preview চালিয়ে দেখো।",
                )
            }) { Text("Tracking বসাও") }
            OutlinedButton(onClick = { trackPoints = emptyList() }) {
                Text("Point মুছো")
            }
        }

        Text("Brand kit:", style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            value = brandLogo, onValueChange = { brandLogo = it },
            label = { Text("Logo / channel-এর নাম") },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val kit = BrandKit(
                    primaryColorArgb = mgColorArgb, logoText = brandLogo.trim(),
                )
                context.getSharedPreferences("brand_kit", android.content.Context.MODE_PRIVATE)
                    .edit().putString("kit", kit.toJson()).apply()
                status = "Brand kit save হয়েছে (রং + logo নাম)।"
            }) { Text("Brand kit save") }
            OutlinedButton(onClick = {
                val saved = context.getSharedPreferences(
                    "brand_kit", android.content.Context.MODE_PRIVATE,
                ).getString("kit", null)
                val kit = BrandKit.fromJson(saved)
                if (kit == null) {
                    status = "Save করা brand kit নেই।"
                } else {
                    mgColorArgb = kit.primaryColorArgb
                    brandLogo = kit.logoText
                    mgText = kit.logoText
                    status = "Brand kit panel-এ বসেছে। Graphics যোগ করলেই ব্যবহার হবে।"
                }
            }) { Text("Brand kit ব্যবহার") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { detectBeats() }) {
                Text("Music-এর beat খোঁজো")
            }
            OutlinedButton(onClick = { lottieLauncher.launch(arrayOf("*/*")) }) {
                Text("Lottie JSON আনো")
            }
        }
        Text(
            "Beat marker ruler-এ লাল দাগ; cut ওই জায়গায় রাখলে তালে মিলবে। " +
                "Lottie এখন শুধু তথ্য পড়ে placeholder দেখায়, render হয় না।",
            style = MaterialTheme.typography.bodySmall,
        )

        }
        if (panel == "Audio") {
        Text("Music ও voice-over (playhead-এর জায়গায়):", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { musicLauncher.launch(arrayOf("audio/*")) }) {
                Text("Music যোগ করো")
            }
            if (recording) {
                Button(onClick = { stopRecording() }) { Text("⏹ Recording থামাও") }
            } else {
                OutlinedButton(onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        startRecording()
                    } else {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }) { Text("🎙 Voice-over record") }
            }
        }
        Text(
            "Music যোগ করলে ducking চালু থাকে: কথা থাকলে music নিজে কমে যাবে, " +
                "যাতে কথা পরিষ্কার শোনা যায়। Volume ১০০%-এর বেশি preview-তে " +
                "১০০%-এ আটকে থাকে, export-এ পুরোটা যায়।",
            style = MaterialTheme.typography.bodySmall,
        )
        }
    }

    if (showTextDialog) {
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("Text লেখো") },
            text = {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    label = { Text("তোমার লেখা") },
                    singleLine = false,
                )
            },
            confirmButton = {
                Button(onClick = {
                    val value = textInput.trim()
                    showTextDialog = false
                    if (value.isNotEmpty()) {
                        addOverlayText(value, "Text")
                        textInput = ""
                    }
                }) { Text("যোগ করো") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showTextDialog = false }) { Text("বাতিল") }
            },
        )
    }
}

/** deltaMs negative trims the head, positive extends it (if source allows). */
private fun trimStart(clip: Clip, deltaMs: Long, apply: (TimelineCommand) -> Unit) {
    val newSourceIn: Long
    val newStart: Long
    if (deltaMs < 0) {
        newSourceIn = clip.sourceInMs - deltaMs
        newStart = clip.startMs - deltaMs
    } else {
        val extend = minOf(deltaMs, clip.sourceInMs, clip.startMs)
        if (extend <= 0L) return
        newSourceIn = clip.sourceInMs - extend
        newStart = clip.startMs - extend
    }
    if (clip.sourceOutMs - newSourceIn < 200L) return
    apply(
        TrimClip(
            clipId = clip.id,
            newSourceInMs = newSourceIn,
            newSourceOutMs = clip.sourceOutMs,
            newStartMs = newStart,
            actor = CreatedBy.USER,
            reason = "timeline trim start",
        ),
    )
}

private fun trimEnd(clip: Clip, deltaMs: Long, apply: (TimelineCommand) -> Unit) {
    val newSourceOut = clip.sourceOutMs + deltaMs
    if (newSourceOut - clip.sourceInMs < 200L) return
    apply(
        TrimClip(
            clipId = clip.id,
            newSourceInMs = clip.sourceInMs,
            newSourceOutMs = newSourceOut,
            newStartMs = clip.startMs,
            actor = CreatedBy.USER,
            reason = "timeline trim end",
        ),
    )
}

@Composable
private fun WaveformPlaceholder(clip: Clip, widthDp: Float) {
    val barCount = (widthDp / 6f).toInt().coerceIn(0, 48)
    if (barCount == 0) return
    Row(
        modifier = Modifier.height(12.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(barCount) { index ->
            val seed = abs((clip.id.hashCode() * 31 + index * 17) % 10)
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height((3 + seed).dp)
                    .background(Color.White.copy(alpha = 0.7f)),
            )
        }
    }
}

private fun trackLabel(type: TrackType): String = when (type) {
    TrackType.VIDEO -> "Video"
    TrackType.OVERLAY -> "Overlay"
    TrackType.VOICE -> "Voice"
    TrackType.MUSIC -> "Music"
    TrackType.SUBTITLE -> "Subtitle"
    TrackType.EFFECT -> "Effect"
}

private fun clipColor(type: TrackType): Color = when (type) {
    TrackType.VIDEO -> Color(0xFF37474F)
    TrackType.OVERLAY -> Color(0xFF6A1B9A)
    TrackType.VOICE -> Color(0xFF2E7D32)
    TrackType.MUSIC -> Color(0xFF1565C0)
    TrackType.SUBTITLE -> Color(0xFFEF6C00)
    TrackType.EFFECT -> Color(0xFFAD1457)
}



/** Cycles crop presets: none -> 10% all sides -> 25% left/right -> none. */
private fun nextCrop(clip: Clip): com.aivideoeditor.timeline.Transform {
    val tr = clip.transform
    return when {
        tr.cropLeftFraction == 0.0 && tr.cropTopFraction == 0.0 ->
            tr.copy(
                cropLeftFraction = 0.1, cropRightFraction = 0.1,
                cropTopFraction = 0.1, cropBottomFraction = 0.1,
            )
        tr.cropTopFraction > 0.0 ->
            tr.copy(
                cropLeftFraction = 0.25, cropRightFraction = 0.25,
                cropTopFraction = 0.0, cropBottomFraction = 0.0,
            )
        else -> tr.copy(
            cropLeftFraction = 0.0, cropRightFraction = 0.0,
            cropTopFraction = 0.0, cropBottomFraction = 0.0,
        )
    }
}

/**
 * Reorder: swap the clip with its neighbour on the same track.
 * Three moves in one atomic round (via a far temporary slot) so the
 * engine's overlap validation passes at every intermediate step.
 */
private fun swapWithNeighbor(
    project: Project?,
    clip: Clip,
    direction: Int,
    apply: (List<TimelineCommand>) -> Unit,
) {
    if (project == null) return
    val track = project.trackOf(clip.id) ?: return
    val sorted = track.clips.sortedBy { it.startMs }
    val index = sorted.indexOfFirst { it.id == clip.id }
    val neighborIndex = index + direction
    if (index < 0 || neighborIndex !in sorted.indices) return
    val neighbor = sorted[neighborIndex]
    val left = if (direction < 0) neighbor else clip
    val right = if (direction < 0) clip else neighbor
    val tempStart = project.durationMs + clip.durationMs + neighbor.durationMs + 10_000L
    apply(
        listOf(
            MoveClip(left.id, track.id, tempStart, CreatedBy.USER, "reorder temp"),
            MoveClip(right.id, track.id, left.startMs, CreatedBy.USER, "reorder"),
            MoveClip(
                left.id, track.id, left.startMs + right.durationMs,
                CreatedBy.USER, "reorder",
            ),
        ),
    )
}

/** Holds the in-progress voice-over recorder across recompositions. */
private class VoiceRecorderHolder {
    var recorder: MediaRecorder? = null
    var file: File? = null
    var startPlayheadMs: Long = 0L
}
