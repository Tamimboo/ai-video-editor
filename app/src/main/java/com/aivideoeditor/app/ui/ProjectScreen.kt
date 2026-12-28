package com.aivideoeditor.app.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aivideoeditor.app.data.MediaEntity
import com.aivideoeditor.app.data.ProjectRepository
import com.aivideoeditor.timeline.Project

/**
 * Step 5 screen: create a project, import videos, see metadata and
 * thumbnails. Everything autosaves to Room; close and reopen the
 * app and the project should still be here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectScreen(onOpenEditor: () -> Unit = {}) {
    val context = LocalContext.current
    val repository = remember { ProjectRepository(context) }
    var project by remember { mutableStateOf<Project?>(null) }
    var media by remember { mutableStateOf<List<MediaEntity>>(emptyList()) }
    var status by remember { mutableStateOf("Project লোড হচ্ছে…") }
    var busy by remember { mutableStateOf(false) }
    var showNewSheet by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("আমার project") }
    var newRatio by remember { mutableStateOf("16:9") }
    var newResolution by remember { mutableStateOf("1080p") }
    var newFps by remember { mutableStateOf("30") }

    fun reload(message: String) {
        repository.loadLatest { loaded, loadedMedia ->
            project = loaded
            media = loadedMedia
            status = if (loaded != null) {
                "$message Project: ${loaded.name}, clip ${loaded.tracks.sumOf { it.clips.size }}টি, " +
                    "মোট ${(loaded.durationMs / 1000)} সেকেন্ড।"
            } else {
                "কোনো project নেই। উপরের ＋ বোতামে নতুন Project তৈরি করো।"
            }
            busy = false
        }
    }

    LaunchedEffect(Unit) { reload("আগের project পাওয়া গেছে।") }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val current = project
        if (uri != null && current != null) {
            busy = true
            status = "Video import হচ্ছে…"
            repository.importVideo(current, uri) { updated, _, error ->
                if (updated != null) {
                    reload("Import সফল, autosave হয়েছে।")
                } else {
                    status = "Import ব্যর্থ: ${error ?: "অজানা সমস্যা"}"
                    busy = false
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            "Projects",
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
        )
        Text(
            status,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF94A3B8),
            maxLines = 2,
        )

        // UI fix round: creating a project must be impossible to miss.
        Button(
            enabled = !busy,
            onClick = { showNewSheet = true },
            modifier = Modifier.fillMaxWidth().height(64.dp),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        ) {
            Text(
                "＋  নতুন Project তৈরি করো",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !busy && project != null,
                onClick = onOpenEditor,
            ) { Text("Editor খোলো") }

            Button(
                enabled = !busy && project != null,
                onClick = { importLauncher.launch(arrayOf("video/*")) },
            ) { Text("Video import") }
        }

        if (project == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF192134))
                    .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(20.dp))
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("🎬", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "এখনো কোনো project নেই",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "উপরের ＋ বোতামে প্রথম ভিডিও শুরু করো",
                        color = Color(0xFF94A3B8),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        if (project != null) {
            OutlinedButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    repository.deleteProject(project!!.id) { reload("Project মুছে ফেলা হয়েছে।") }
                },
            ) { Text("Project মুছে ফেলো") }
        }

        if (project != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                onClick = onOpenEditor,
                shape = RoundedCornerShape(20.dp),
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(96.dp)
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF1D4ED8), Color(0xFF7C3AED)),
                                ),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "▶",
                            color = Color.White,
                            style = MaterialTheme.typography.headlineMedium,
                        )
                    }
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(project!!.name, style = MaterialTheme.typography.titleLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (chip in listOf(
                                "${project!!.widthPx}×${project!!.heightPx}",
                                "${project!!.frameRate.toInt()}fps",
                                "${project!!.durationMs / 1000}s",
                                "${project!!.tracks.sumOf { it.clips.size }} clip",
                            )) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color(0xFF1E293B))
                                        .border(
                                            1.dp, Color(0x22FFFFFF),
                                            RoundedCornerShape(999.dp),
                                        )
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        chip,
                                        color = Color(0xFFCBD5E1),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                        Text(
                            "Tap করে Editor খোলো →",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF60A5FA),
                        )
                    }
                }
            }
        }
        for (item in media) {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val bitmap = remember(item.thumbnailPath) {
                        item.thumbnailPath?.let { BitmapFactory.decodeFile(it) }
                    }
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = item.displayName,
                            modifier = Modifier
                                .width(96.dp)
                                .height(64.dp),
                            contentScale = ContentScale.Crop,
                        )
                    }
                    Column {
                        Text(item.displayName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${item.widthPx}×${item.heightPx}, ${(item.durationMs / 1000)} সেকেন্ড" +
                                if (item.rotationDegrees != 0) ", rotation ${item.rotationDegrees}°" else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(item.mimeType ?: "", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

    }

        if (showNewSheet) {
            AlertDialog(
                onDismissRequest = { showNewSheet = false },
                title = { Text("নতুন Project তৈরি করো") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            label = { Text("Project-এর নাম") },
                            singleLine = true,
                        )
                        Text("Ratio", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (ratio in listOf("16:9", "9:16", "1:1", "4:5")) {
                                FilterChip(
                                    selected = newRatio == ratio,
                                    onClick = { newRatio = ratio },
                                    label = { Text(ratio) },
                                )
                            }
                        }
                        Text("Resolution", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (res in listOf("720p", "1080p", "4K")) {
                                FilterChip(
                                    selected = newResolution == res,
                                    onClick = { newResolution = res },
                                    label = { Text(res) },
                                )
                            }
                        }
                        Text("Frame rate", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (fps in listOf("24", "30", "60")) {
                                FilterChip(
                                    selected = newFps == fps,
                                    onClick = { newFps = fps },
                                    label = { Text(fps + "fps") },
                                )
                            }
                        }
                        Text(
                            "Background: কালো (transparent পরে)",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val base = when (newResolution) {
                            "720p" -> 720
                            "4K" -> 2160
                            else -> 1080
                        }
                        val (w, h) = when (newRatio) {
                            "9:16" -> (base * 9 / 16) to base
                            "1:1" -> base to base
                            "4:5" -> (base * 4 / 5) to base
                            else -> (base * 16 / 9) to base
                        }
                        showNewSheet = false
                        busy = true
                        repository.createProject(
                            newName.ifBlank { "আমার project" },
                            w, h, newFps.toDouble(),
                        ) {
                            reload("নতুন project তৈরি।")
                            onOpenEditor()
                        }
                    }) { Text("Project তৈরি করো") }
                },
                dismissButton = {
                    OutlinedButton(onClick = { showNewSheet = false }) { Text("বাতিল") }
                },
            )
        }
}
