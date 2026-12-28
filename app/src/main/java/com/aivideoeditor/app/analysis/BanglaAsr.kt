package com.aivideoeditor.app.analysis

import android.content.Context

/**
 * Step 10 Bangla ASR — STUB (fallback taken 2026-12-28).
 *
 * The verified engine path is sherpa-onnx v2.0.4 (Apache 2.0)
 * with the SayedShaun/bangla-zipformer-onnx int8 model
 * (CC BY-SA 4.0, user-downloaded, never in the APK). Fetching
 * the sherpa-onnx AAR at build time failed CI four times, so
 * inference is NOT wired yet and this object must not claim
 * otherwise. Model download (BanglaModelManager), silence/shot
 * analysis, Footage Index and the subtitle editor all work;
 * only transcription waits for a working engine integration
 * (e.g. AAR via a proper Maven coordinate or workflow change,
 * which the GitHub integration cannot edit).
 */
object BanglaAsr {

    const val ENGINE_READY = false

    /**
     * Blocking signature kept for the UI; currently always
     * returns the honest not-yet-wired error.
     */
    fun transcribe(
        context: Context,
        audio: MediaAnalysis.DecodedAudio,
        silence: List<TimeRange>,
        isCancelled: () -> Boolean = { false },
        onProgress: (Double) -> Unit = {},
    ): Pair<List<TranscriptSegment>?, String?> {
        if (!BanglaModelManager.isDownloaded(context)) {
            return null to "আগে বাংলা model download করো"
        }
        return null to "ASR engine এখনো যুক্ত হয়নি। Model download হয়ে আছে, " +
            "কিন্তু লেখা বানানোর engine পরের ধাপে যুক্ত হবে। " +
            "ততদিন subtitle নিজে লিখে যোগ/ঠিক করা যাবে।"
    }
}
