package com.aivideoeditor.app.spikes

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.mutableStateListOf

data class SpikeResult(
    val screen: String,
    val action: String,
    val success: Boolean,
    val durationMs: Long,
    val ramUsedMb: Long,
    val details: String = "",
    val error: String? = null
)

object SpikeLogStore {
    val results = mutableStateListOf<SpikeResult>()

    fun record(result: SpikeResult) {
        results.add(0, result)
    }

    fun usedRamMb(): Long {
        val rt = Runtime.getRuntime()
        return (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
    }

    fun buildReport(context: Context): String {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024 * 1024)
        val availRamMb = memInfo.availMem / (1024 * 1024)

        return buildString {
            appendLine("=== AI Video Editor - Risk Spike Report ===")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("RAM: ${availRamMb} MB free / ${totalRamMb} MB total")
            appendLine("===========================================")
            if (results.isEmpty()) {
                appendLine("No tests run yet.")
            } else {
                results.forEachIndexed { index, r ->
                    appendLine("${index + 1}. [${r.screen}] ${r.action}")
                    appendLine("   Status: ${if (r.success) "SUCCESS" else "FAILED"}")
                    appendLine("   Time: ${r.durationMs} ms | App RAM: ${r.ramUsedMb} MB")
                    if (r.details.isNotBlank()) appendLine("   Details: ${r.details}")
                    if (!r.error.isNullOrBlank()) appendLine("   Error: ${r.error}")
                }
            }
        }
    }

    fun shareReport(context: Context) {
        val report = buildReport(context)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "AI Video Editor - Spike Log")
            putExtra(Intent.EXTRA_TEXT, report)
        }
        context.startActivity(Intent.createChooser(intent, "Share Spike Log"))
    }
}
