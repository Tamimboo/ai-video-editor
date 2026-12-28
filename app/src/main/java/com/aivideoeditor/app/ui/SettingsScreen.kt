package com.aivideoeditor.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aivideoeditor.app.BuildConfig
import java.io.File

/**
 * Step 16 "আরও" tab: optimization settings, cache, log share,
 * help, privacy and licence list. Simple Bengali first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    var lowRam by remember { mutableStateOf(AppSettings.lowRamMode(context)) }
    var previewCap by remember { mutableIntStateOf(AppSettings.previewCapPx(context)) }
    var quality by remember { mutableStateOf(AppSettings.exportQuality(context)) }
    var cacheMb by remember { mutableDoubleStateOf(AppSettings.dirSizeMb(context.cacheDir)) }
    var status by remember { mutableStateOf("") }
    val ramGb = remember { AppSettings.totalRamGb(context) }
    val thumbsMb = remember {
        AppSettings.dirSizeMb(File(context.filesDir, "thumbnails"))
    }
    val modelsMb = remember {
        AppSettings.dirSizeMb(File(context.filesDir, "models"))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("AI Video Editor v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLarge)
        Text(
            "ফোনের RAM প্রায় %.1f GB।".format(ramGb) +
                if (ramGb <= 4.5) {
                    " এই ফোনে Low-RAM mode চালু রাখা ভালো: preview ছোট হবে, export 720p রাখো।"
                } else {
                    " এই ফোনে সাধারণ mode-ই চলবে।"
                },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Low-RAM / Proxy mode")
            Switch(
                checked = lowRam,
                onCheckedChange = {
                    lowRam = it
                    AppSettings.setLowRamMode(context, it)
                    status = if (it) "Low-RAM mode চালু।" else "Low-RAM mode বন্ধ।"
                },
            )
        }

        Text("Preview সর্বোচ্চ মাপ (ছোট হলে মসৃণ চলবে)", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(480, 540, 720, 1080).forEach { cap ->
                FilterChip(
                    selected = previewCap == cap,
                    onClick = {
                        previewCap = cap
                        AppSettings.setPreviewCapPx(context, cap)
                        status = "Preview মাপ ${cap}px রাখা হলো। Preview tab আবার খুললে কাজ করবে।"
                    },
                    label = { Text("${cap}p") },
                )
            }
        }

        Text("Export মান (file-এর মাপ)", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("kom" to "কম (ছোট file)", "majhari" to "মাঝারি", "beshi" to "বেশি (বড় file)")
                .forEach { (value, label) ->
                    FilterChip(
                        selected = quality == value,
                        onClick = {
                            quality = value
                            AppSettings.setExportQuality(context, value)
                            status = "Export মান: $label"
                        },
                        label = { Text(label) },
                    )
                }
        }

        Text("জায়গা (Storage)", style = MaterialTheme.typography.titleMedium)
        Text(
            "Cache (অস্থায়ী export file): %.1f MB\nThumbnail: %.1f MB\nModel: %.1f MB"
                .format(cacheMb, thumbsMb, modelsMb),
        )
        OutlinedButton(onClick = {
            val freed = AppSettings.clearCache(context)
            cacheMb = AppSettings.dirSizeMb(context.cacheDir)
            status = "Cache পরিষ্কার হয়েছে (প্রায় %.1f MB)। Project ও model মোছা হয়নি।".format(freed)
        }) { Text("Cache পরিষ্কার করো") }

        Button(onClick = { AppSettings.shareDiagnostics(context) }) {
            Text("Log Share করো (সমস্যা জানাতে)")
        }
        Text("Log-এ ফোনের তথ্য ও শেষ কাজের বিবরণ থাকে, কোনো API key থাকে না।")

        if (status.isNotBlank()) Text(status)

        Text("কীভাবে ব্যবহার করবে", style = MaterialTheme.typography.titleMedium)
        Text(HELP_TEXT)

        Text("গোপনীয়তা (Privacy)", style = MaterialTheme.typography.titleMedium)
        Text(PRIVACY_TEXT)

        Text("Licence তালিকা", style = MaterialTheme.typography.titleMedium)
        Text(LICENCE_TEXT)
    }
}

const val HELP_TEXT = """
• Project: video import করো, project নিজে নিজে save হয়।
• Timeline: clip কাটা, সরানো, গতি, লেখা, Graphics, রঙ, transition, music, voice-over — সব manual edit এখানে।
• Preview: edit করা video চালিয়ে দেখো; AI-এর আগে/পরের তুলনাও এখানে।
• Export: 720p/1080p (style অনুযায়ী মাপ) gallery-তে save হয়।
• Subtitle: নীরব অংশ ও shot খোঁজা, subtitle লেখা/ঠিক করা, বাংলা model download।
• AI: Gemini/OpenRouter/Custom API key দিয়ে নির্দেশ লিখলে AI plan বানায়; তুমি Accept করলেই edit হয়। Key ছাড়া offline test mode-ও আছে।
• আরও: এই পাতা — সেটিংস, cache, log, privacy, licence।
""".trimIndent()

const val PRIVACY_TEXT = """
• Edit-এর কাজ ফোনেই হয়। তোমার video ফাইল কোথাও পাঠানো হয় না।
• AI ব্যবহার করলে, তোমার সম্মতির পর শুধু project-এর সারাংশ (clip-এর সময়, subtitle লেখা) তুমি যে provider বেছে নিয়েছ সেখানে যায়।
• API key ফোনে encrypted হয়ে থাকে; code, APK বা log-এ থাকে না।
• বাংলা model তুমি চাইলে download হয় (প্রায় 74 MB); model-এর কৃতিত্ব নিচে আছে।
• App-এ কোনো analytics বা বিজ্ঞাপন নেই।

English: Editing happens on your phone. Video files are never uploaded. With your consent, only a project summary (clip timings, subtitle text) goes to the AI provider you chose. API keys are stored encrypted on the phone and never appear in code, the APK, or logs. The Bangla model downloads only if you ask. No analytics, no ads.
""".trimIndent()

const val LICENCE_TEXT = """
• AndroidX Media3 / Room / Compose / Core, Kotlin, KSP — Apache 2.0
• JUnit 4 (শুধু test-এ) — EPL 1.0
• বাংলা model: SayedShaun/bangla-zipformer-onnx — CC BY-SA 4.0 (কৃতিত্ব: SayedShaun; বদলানো model ছড়ালে একই licence রাখতে হবে)। Model APK-তে থাকে না, তুমি download করো।
• sherpa-onnx (পরিকল্পিত ASR engine, এখনো যুক্ত হয়নি) — Apache 2.0
• AbsentMotion থেকে শুধু আইডিয়া নেওয়া হয়েছে (keyframe/shape/preset panel-এর ধারণা); ওর code, effect file, font বা model নেওয়া হয়নি। সব code নিজের লেখা।
• Music শুধু নিজের বা স্পষ্ট licence-ওয়ালা (যেমন CC0) ব্যবহার করো।
বিস্তারিত: repo-র docs/LICENSES.md
""".trimIndent()
