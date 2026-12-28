package com.aivideoeditor.app.ui

import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aivideoeditor.app.data.ProjectRepository
import com.aivideoeditor.app.engine.TransformerExportEngine
import com.aivideoeditor.timeline.ExportSettings
import com.aivideoeditor.timeline.Project
import com.aivideoeditor.timeline.RenderPlanBuilder
import com.aivideoeditor.timeline.StylePackSupport
import java.io.File

/**
 * Step 6 export: exports the saved project's timeline (same
 * RenderPlan as preview) with progress and cancel. The finished
 * file is copied into Movies/AIVideoEditor so it shows in gallery.
 */
@Composable
fun ProjectExportScreen() {
    val context = LocalContext.current
    val repository = remember { ProjectRepository(context) }
    var project by remember { mutableStateOf<Project?>(null) }
    var uriBySourceId by remember { mutableStateOf<Map<String, Uri>>(emptyMap()) }
    var status by remember { mutableStateOf("Project লোড হচ্ছে…") }
    var exporting by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    val engine = remember {
        TransformerExportEngine(context) { sourceId -> uriBySourceId[sourceId] }
    }

    DisposableEffect(exporting) {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val runnable = object : Runnable {
            override fun run() {
                if (exporting) {
                    engine.progress()?.let { progress = it.fraction.toFloat() }
                    handler.postDelayed(this, 500L)
                }
            }
        }
        if (exporting) handler.post(runnable)
        onDispose { handler.removeCallbacks(runnable) }
    }

    LaunchedEffect(Unit) {
        repository.loadLatest { loaded, media ->
            project = loaded
            uriBySourceId = media.associate { it.id to Uri.parse(it.uriString) }
            status = if (loaded != null) {
                "Project: ${loaded.name}, মোট ${(loaded.durationMs / 1000)} সেকেন্ড। Export বেছে নাও।"
            } else {
                "কোনো project নেই। আগে Project tab-এ video import করো।"
            }
        }
    }

    fun saveToGallery(file: File, heightPx: Int): Boolean {
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "ai-video-editor-${heightPx}p-${System.currentTimeMillis()}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/AIVideoEditor")
                }
            }
            val uri = context.contentResolver.insert(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                values,
            ) ?: return false
            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: return false
            true
        } catch (e: Exception) {
            false
        }
    }

    fun runExport(shortSidePx: Int) {
        val current = project ?: return
        if (current.durationMs <= 0L) {
            status = "Project খালি। আগে Media থেকে video যোগ করো, তারপর Export।"
            return
        }
        val plan = RenderPlanBuilder.build(current)
        val pack = StylePackSupport.byId(current.stylePackId)
        val (widthPx, heightPx) = if (pack != null) {
            StylePackSupport.exportSize(pack, shortSidePx)
        } else {
            (shortSidePx * 16 / 9) to shortSidePx
        }
        val outFile = File(context.cacheDir, "project_export_${widthPx}x${heightPx}.mp4")
        exporting = true
        progress = 0f
        status = "${widthPx}×${heightPx} export চলছে…"
        engine.start(
            plan = plan,
            settings = ExportSettings(
                heightPx = heightPx,
                widthPx = widthPx,
                videoBitrateBps = AppSettings.exportBitrateBps(context, widthPx, heightPx),
            ),
            outputFile = outFile,
            onCompleted = { file ->
                val saved = saveToGallery(file, heightPx)
                exporting = false
                progress = 1f
                status = if (saved) {
                    "${widthPx}×${heightPx} export সফল। Gallery-র Movies/AIVideoEditor ফোল্ডারে পাবে।"
                } else {
                    "${widthPx}×${heightPx} export সফল, কিন্তু gallery-তে copy হয়নি। ফাইল: ${file.length() / 1024} KB"
                }
            },
            onError = { message ->
                exporting = false
                status = "Export ব্যর্থ: $message"
            },
        )
    }


    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Export (project timeline)", style = MaterialTheme.typography.titleMedium)
        Text(status, style = MaterialTheme.typography.bodyMedium)

        if (exporting) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(),
            )
            Text("${(progress * 100).toInt()}%")
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val pack = StylePackSupport.byId(project?.stylePackId)
            for (shortSide in listOf(720, 1080)) {
                val (w, h) = if (pack != null) {
                    StylePackSupport.exportSize(pack, shortSide)
                } else {
                    (shortSide * 16 / 9) to shortSide
                }
                Button(
                    enabled = !exporting && project != null,
                    onClick = { runExport(shortSide) },
                ) { Text("${w}×${h} export") }
            }
            if (exporting) {
                OutlinedButton(onClick = {
                    engine.cancel()
                    exporting = false
                    status = "Export বাতিল করা হয়েছে।"
                }) { Text("বাতিল") }
            }
        }

        Text(
            "Style Pack অনুযায়ী আকার বদলায় (YouTube 16:9, Shorts 9:16)। " +
                "Graphics/title export-এ স্থির ছবি হিসেবে বসে; animation export ধাপ ১৫-তে। " +
                "ছবি মাঝখান থেকে crop হয়ে frame ভরবে।",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
