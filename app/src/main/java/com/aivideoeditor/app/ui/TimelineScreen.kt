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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.aivideoeditor.app.data.ProjectRepository
import com.aivideoeditor.timeline.Clip
import com.aivideoeditor.timeline.CommandResult
import com.aivideoeditor.timeline.CreatedBy
import com.aivideoeditor.timeline.DefaultTimelineEngine
import com.aivideoeditor.timeline.MoveClip
import com.aivideoeditor.timeline.Project
import com.aivideoeditor.timeline.TimelineCommand
import com.aivideoeditor.timeline.TrackType
import com.aivideoeditor.timeline.TrimClip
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
fun TimelineScreen() {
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

    LaunchedEffect(Unit) {
        repository.loadLatest { loaded, media ->
            project = loaded
            mediaNames = media.associate { it.id to it.displayName }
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
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Timeline (ধাপ ৭)", style = MaterialTheme.typography.titleMedium)
        Text(status, style = MaterialTheme.typography.bodyMedium)
        Text(
            "Playhead: ${playheadMs / 1000.0} সেকেন্ড",
            style = MaterialTheme.typography.bodySmall,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                pxPerSecond = (pxPerSecond / 1.5f).coerceAtLeast(8f)
            }) { Text("Zoom −") }
            OutlinedButton(onClick = {
                pxPerSecond = (pxPerSecond * 1.5f).coerceAtMost(240f)
            }) { Text("Zoom +") }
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
                                                width = if (isSelected) 3.dp else 1.dp,
                                                color = if (isSelected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    Color.DarkGray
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

        Text(
            "Waveform এখন placeholder (আসল waveform পরে আসবে)।",
            style = MaterialTheme.typography.bodySmall,
        )

        if (selectedClip != null) {
            Text(
                "বাছাই করা clip: শুরু ${selectedClip.startMs / 1000.0}s, " +
                    "শেষ ${selectedClip.endMs / 1000.0}s, " +
                    "দৈর্ঘ্য ${selectedClip.durationMs / 1000.0}s" +
                    if (selectedClip.locked) ", locked" else "",
                style = MaterialTheme.typography.bodyMedium,
            )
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
        } else {
            Text("কোনো clip বাছাই করা হয়নি। Clip-এ tap করো।")
        }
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
