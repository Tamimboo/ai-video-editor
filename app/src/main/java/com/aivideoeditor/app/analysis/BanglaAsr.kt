package com.aivideoeditor.app.analysis

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig

/**
 * Step 10 Bangla ASR via sherpa-onnx v2.0.4 (Apache 2.0, AAR
 * fetched and checksum-verified in CI, not committed) and the
 * SayedShaun/bangla-zipformer-onnx int8 model (CC BY-SA 4.0,
 * downloaded by the user, never in the APK).
 *
 * The model is non-streaming and takes ~20s per call, so audio
 * is chunked at silence boundaries into <=18s pieces. Desktop
 * WER was ~14.4%; on-phone accuracy/speed is untested until
 * Tamim runs it. Subtitles are editable for that reason.
 */
object BanglaAsr {

    /**
     * Blocking; call from a background thread. Returns timed
     * segments, or null with [error] set via the pair.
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
        var recognizer: OfflineRecognizer? = null
        try {
            val config = OfflineRecognizerConfig(
                modelConfig = OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig(
                        encoder = BanglaModelManager
                            .localFile(context, "encoder.onnx").absolutePath,
                        decoder = BanglaModelManager
                            .localFile(context, "decoder.onnx").absolutePath,
                        joiner = BanglaModelManager
                            .localFile(context, "joiner.onnx").absolutePath,
                    ),
                    tokens = BanglaModelManager
                        .localFile(context, "tokens.txt").absolutePath,
                    numThreads = 4,
                    provider = "cpu",
                    modelType = "transducer",
                ),
                decodingMethod = "modified_beam_search",
                maxActivePaths = 4,
            )
            recognizer = OfflineRecognizer(null, config)
            val chunks = FootageAnalysis.asrChunks(audio.durationMs, silence)
            val segments = mutableListOf<TranscriptSegment>()
            for ((index, chunk) in chunks.withIndex()) {
                if (isCancelled()) return null to "ASR বাতিল করা হয়েছে"
                val startSample = (chunk.startMs * audio.sampleRate / 1000L).toInt()
                val endSample = minOf(
                    audio.samples.size,
                    (chunk.endMs * audio.sampleRate / 1000L).toInt(),
                )
                if (endSample <= startSample) continue
                val chunkSamples = audio.samples.copyOfRange(startSample, endSample)
                val stream = recognizer.createStream()
                try {
                    stream.acceptWaveform(chunkSamples, audio.sampleRate)
                    recognizer.decode(stream)
                    val text = recognizer.getResult(stream).text.trim()
                    if (text.isNotEmpty()) {
                        segments += TranscriptSegment(chunk.startMs, chunk.endMs, text)
                    }
                } finally {
                    stream.release()
                }
                onProgress((index + 1).toDouble() / chunks.size)
            }
            return segments to null
        } catch (e: Throwable) {
            // Native load/inference failures must not crash the app.
            return null to "ASR চালানো যায়নি: ${e.message ?: e.javaClass.simpleName}"
        } finally {
            try {
                recognizer?.release()
            } catch (e: Throwable) {
                // Ignore.
            }
        }
    }
}
