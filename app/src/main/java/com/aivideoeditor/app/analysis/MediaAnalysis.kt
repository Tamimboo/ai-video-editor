package com.aivideoeditor.app.analysis

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Step 10 on-phone extraction. No FFmpeg: MediaExtractor +
 * MediaCodec decode to mono float PCM; MediaMetadataRetriever
 * frames for shot histograms. Everything is capped and failure
 * returns null/empty instead of crashing.
 */
object MediaAnalysis {

    data class DecodedAudio(val samples: FloatArray, val sampleRate: Int) {
        val durationMs: Long
            get() = if (sampleRate > 0) samples.size * 1000L / sampleRate else 0L
    }

    /** Decode first audio track to mono float PCM, capped. */
    fun decodeAudioMono(
        context: Context,
        uri: Uri,
        maxDurationMs: Long = 600_000L,
        isCancelled: () -> Boolean = { false },
    ): DecodedAudio? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(i)
                val mime = candidate.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = candidate
                    break
                }
            }
            val audioFormat = format ?: return null
            if (trackIndex < 0) return null
            extractor.selectTrack(trackIndex)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return null
            val sampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                1
            }
            val maxSamples = (sampleRate * maxDurationMs / 1000L).toInt()
            val output = ArrayList<Float>(minOf(maxSamples, sampleRate * 60))

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(audioFormat, null, null, 0)
            codec.start()
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone && output.size < maxSamples) {
                if (isCancelled()) return null
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(10_000L)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                        if (inputBuffer == null) {
                            inputDone = true
                        } else {
                            val size = extractor.readSampleData(inputBuffer, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(
                                    inputIndex, 0, 0, 0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(
                                    inputIndex, 0, size,
                                    extractor.sampleTime, 0,
                                )
                                extractor.advance()
                            }
                        }
                    }
                }
                val outputIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                if (outputIndex >= 0) {
                    val outputBuffer = codec.getOutputBuffer(outputIndex)
                    if (outputBuffer != null && bufferInfo.size > 0) {
                        appendMono(outputBuffer, bufferInfo, channels, output, maxSamples)
                    }
                    codec.releaseOutputBuffer(outputIndex, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        outputDone = true
                    }
                }
            }
            if (output.isEmpty()) return null
            val samples = FloatArray(output.size) { output[it] }
            return DecodedAudio(samples, sampleRate)
        } catch (e: Exception) {
            return null
        } finally {
            try {
                codec?.stop()
            } catch (e: Exception) {
                // Already stopped.
            }
            codec?.release()
            extractor.release()
        }
    }

    private fun appendMono(
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
        channels: Int,
        output: ArrayList<Float>,
        maxSamples: Int,
    ) {
        // MediaCodec PCM output is 16-bit little-endian by default.
        val duplicate = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        duplicate.position(info.offset)
        duplicate.limit(info.offset + info.size)
        val shorts = duplicate.asShortBuffer()
        val channelCount = maxOf(1, channels)
        var index = 0
        while (index + channelCount <= shorts.remaining() && output.size < maxSamples) {
            var sum = 0f
            for (channel in 0 until channelCount) {
                sum += shorts.get(index + channel) / 32768f
            }
            output.add(sum / channelCount)
            index += channelCount
        }
    }

    /** 16-bin luminance histograms at 1 fps, capped at 10 minutes. */
    fun frameHistograms(
        context: Context,
        uri: Uri,
        durationMs: Long,
        isCancelled: () -> Boolean = { false },
    ): Pair<List<DoubleArray>, List<Long>> {
        val retriever = MediaMetadataRetriever()
        val histograms = mutableListOf<DoubleArray>()
        val times = mutableListOf<Long>()
        try {
            retriever.setDataSource(context, uri)
            val cappedDuration = minOf(durationMs, 600_000L)
            var timeMs = 0L
            while (timeMs < cappedDuration) {
                if (isCancelled()) break
                val frame: Bitmap? = retriever.getFrameAtTime(
                    timeMs * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                )
                if (frame != null) {
                    histograms += histogram(frame)
                    times += timeMs
                    frame.recycle()
                }
                timeMs += 1000L
            }
        } catch (e: Exception) {
            // Return whatever was collected.
        } finally {
            try {
                retriever.release()
            } catch (e: Exception) {
                // Ignore.
            }
        }
        return histograms to times
    }

    private fun histogram(bitmap: Bitmap): DoubleArray {
        val bins = DoubleArray(16)
        val stepX = maxOf(1, bitmap.width / 64)
        val stepY = maxOf(1, bitmap.height / 64)
        var count = 0
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                val red = (pixel shr 16) and 0xFF
                val green = (pixel shr 8) and 0xFF
                val blue = pixel and 0xFF
                val luminance = (red * 299 + green * 587 + blue * 114) / 1000
                bins[minOf(15, luminance / 16)] += 1.0
                count++
                x += stepX
            }
            y += stepY
        }
        if (count > 0) {
            for (i in bins.indices) bins[i] /= count
        }
        return bins
    }
}
