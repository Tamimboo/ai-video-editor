package com.aivideoeditor.app.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import com.aivideoeditor.app.BuildConfig
import com.aivideoeditor.app.spikes.SpikeLogStore
import java.io.File

/**
 * Step 16: optimization settings, diagnostics and cache tools.
 * Everything stays on the phone; no API key is ever included
 * in a shared report.
 */
object AppSettings {
    private const val PREFS = "app_settings"
    const val KEY_LOW_RAM = "low_ram_mode"
    const val KEY_PREVIEW_CAP = "preview_cap_px"
    const val KEY_EXPORT_QUALITY = "export_quality"
    const val KEY_HELP_SEEN = "help_seen"

    fun lowRamMode(context: Context): Boolean =
        prefs(context).getBoolean(KEY_LOW_RAM, totalRamGb(context) <= 4.5)

    fun setLowRamMode(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_LOW_RAM, value).apply()
    }

    /** Preview short-side cap in px (proxy-style limit). */
    fun previewCapPx(context: Context): Int {
        val stored = prefs(context).getInt(KEY_PREVIEW_CAP, 0)
        if (stored > 0) return stored
        return if (lowRamMode(context)) 540 else 1080
    }

    fun setPreviewCapPx(context: Context, value: Int) {
        prefs(context).edit().putInt(KEY_PREVIEW_CAP, value).apply()
    }

    /** Export quality: "kom" (small file), "majhari", "beshi". */
    fun exportQuality(context: Context): String =
        prefs(context).getString(KEY_EXPORT_QUALITY, "majhari") ?: "majhari"

    fun setExportQuality(context: Context, value: String) {
        prefs(context).edit().putString(KEY_EXPORT_QUALITY, value).apply()
    }

    /** Suggested video bitrate for a frame size and quality choice. */
    fun exportBitrateBps(context: Context, widthPx: Int, heightPx: Int): Int {
        val coefficient = when (exportQuality(context)) {
            "kom" -> 0.05
            "beshi" -> 0.16
            else -> 0.10
        }
        val bitrate = (widthPx.toDouble() * heightPx * 30.0 * coefficient).toInt()
        return bitrate.coerceIn(800_000, 24_000_000)
    }

    fun helpSeen(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HELP_SEEN, false)

    fun markHelpSeen(context: Context) {
        prefs(context).edit().putBoolean(KEY_HELP_SEEN, true).apply()
    }

    fun totalRamGb(context: Context): Double {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.totalMem / (1024.0 * 1024.0 * 1024.0)
    }

    fun dirSizeMb(dir: File?): Double {
        if (dir == null || !dir.exists()) return 0.0
        var total = 0L
        dir.walkTopDown().forEach { if (it.isFile) total += it.length() }
        return total / (1024.0 * 1024.0)
    }

    /** Deletes export/cache temp files only; projects and models stay. */
    fun clearCache(context: Context): Double {
        val before = dirSizeMb(context.cacheDir)
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        return before
    }

    fun diagnosticsReport(context: Context): String = buildString {
        appendLine("=== AI Video Editor v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ===")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("RAM: %.1f GB total, app using ${SpikeLogStore.usedRamMb()} MB".format(totalRamGb(context)))
        appendLine("Low-RAM mode: ${lowRamMode(context)}, preview cap: ${previewCapPx(context)}px")
        appendLine("Export quality: ${exportQuality(context)}")
        appendLine("Cache: %.1f MB".format(dirSizeMb(context.cacheDir)))
        appendLine("--- Log ---")
        appendLine(SpikeLogStore.buildReport(context))
        appendLine("(কোনো API key এই report-এ নেই / No API key is included.)")
    }

    fun shareDiagnostics(context: Context) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "AI Video Editor - Log")
            putExtra(Intent.EXTRA_TEXT, diagnosticsReport(context))
        }
        context.startActivity(Intent.createChooser(intent, "Log Share করো"))
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
