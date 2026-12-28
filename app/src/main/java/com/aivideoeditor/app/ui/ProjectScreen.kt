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
@Composable
fun ProjectScreen() {
    val context = LocalContext.current
    val repository = remember { ProjectRepository(context) }
    var project by remember { mutableStateOf<Project?>(null) }
    var media by remember { mutableStateOf<List<MediaEntity>>(emptyList()) }
    var status by remember { mutableStateOf("Project লোড হচ্ছে…") }
    var busy by remember { mutableStateOf(false) }

    fun reload(message: String) {
        repository.loadLatest { loaded, loadedMedia ->
            project = loaded
            media = loadedMedia
            status = if (loaded != null) {
                "$message Project: ${loaded.name}, clip ${loaded.tracks.sumOf { it.clips.size }}টি, " +
                    "মোট ${(loaded.durationMs / 1000)} সেকেন্ড।"
            } else {
                "কোনো project নেই। নতুন project বানাও।"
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Project (ধাপ ৫: import ও autosave)", style = MaterialTheme.typography.titleMedium)
        Text(status, style = MaterialTheme.typography.bodyMedium)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !busy,
                onClick = {
                    busy = true
                    repository.createProject("আমার project") { reload("নতুন project তৈরি।") }
                },
            ) { Text("নতুন project") }

            Button(
                enabled = !busy && project != null,
                onClick = { importLauncher.launch(arrayOf("video/*")) },
            ) { Text("Video import") }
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

        for (item in media) {
            Card(modifier = Modifier.fillMaxWidth()) {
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

        Text(
            "পরীক্ষা: video import করে অ্যাপ পুরোপুরি বন্ধ করো, আবার খোলো। " +
                "Project, thumbnail আর clip থেকে গেলে autosave কাজ করছে।",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
