package com.aivideoeditor.app.analysis

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Step 10 model manager. The Bangla ASR model is NOT in the repo
 * or APK: the user downloads it once, with consent, from the
 * pinned Hugging Face revision. SHA-256 of the three ONNX files
 * was verified from the Hugging Face API (LFS oid) on 2026-12-28;
 * tokens.txt has no LFS hash, so its size is checked and its
 * computed hash is stored after download.
 *
 * Model: SayedShaun/bangla-zipformer-onnx, CC BY-SA 4.0
 * (attribution required, share-alike for adapted models).
 * Engine: sherpa-onnx v2.0.4, Apache 2.0 (AAR fetched in CI).
 */
object BanglaModelManager {

    const val REVISION = "d3698b7410692c27d99592235fca2bfa824d0940"
    const val TOTAL_BYTES = 73_635_073L

    data class ModelFile(
        val remotePath: String,
        val localName: String,
        val sizeBytes: Long,
        val sha256: String?,
    )

    val files = listOf(
        ModelFile(
            "int8/encoder.onnx", "encoder.onnx", 72_828_389L,
            "43d5bdfc8e956c8137b8652fca347a4deb8ae6742cc0a2840db47c02a5c4cd4a",
        ),
        ModelFile(
            "int8/decoder.onnx", "decoder.onnx", 540_689L,
            "a183a765346a050c8577dc947cb96e69beecb8a83a73ebef48ad0cdd387e18df",
        ),
        ModelFile(
            "int8/joiner.onnx", "joiner.onnx", 259_417L,
            "bd9d5b3a02b0550fc09e55f222dce6ac72d38396b5c5087c462d67d0cb840fb4",
        ),
        // No LFS SHA-256 published for tokens.txt; size checked,
        // computed hash stored in hashes.txt after download.
        ModelFile("tokens.txt", "tokens.txt", 6_578L, null),
    )

    fun modelDir(context: Context): File =
        File(context.filesDir, "models/bangla-zipformer-int8")

    fun isDownloaded(context: Context): Boolean {
        val dir = modelDir(context)
        return files.all { file ->
            val local = File(dir, file.localName)
            local.exists() && local.length() == file.sizeBytes
        }
    }

    fun localFile(context: Context, localName: String): File =
        File(modelDir(context), localName)

    /**
     * Blocking download; call from a background thread.
     * [onProgress] receives 0..1. Returns null on success or a
     * Bengali error message.
     */
    fun download(
        context: Context,
        isCancelled: () -> Boolean = { false },
        onProgress: (Double) -> Unit = {},
    ): String? {
        val dir = modelDir(context)
        if (!dir.exists() && !dir.mkdirs()) {
            return "Model ফোল্ডার তৈরি করা যায়নি"
        }
        var downloadedBytes = 0L
        val computedHashes = StringBuilder()
        for (file in files) {
            if (isCancelled()) return "Download বাতিল করা হয়েছে"
            val target = File(dir, file.localName)
            if (target.exists() && target.length() == file.sizeBytes &&
                (file.sha256 == null || sha256(target) == file.sha256)
            ) {
                downloadedBytes += file.sizeBytes
                onProgress(downloadedBytes.toDouble() / TOTAL_BYTES)
                continue
            }
            val temp = File(dir, file.localName + ".part")
            val url = "https://huggingface.co/SayedShaun/bangla-zipformer-onnx" +
                "/resolve/$REVISION/${file.remotePath}"
            var connection: HttpURLConnection? = null
            try {
                connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 30_000
                connection.readTimeout = 60_000
                connection.instanceFollowRedirects = true
                if (connection.responseCode !in 200..299) {
                    return "Download ব্যর্থ: server ${connection.responseCode} দিয়েছে"
                }
                connection.inputStream.use { input ->
                    temp.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (isCancelled()) return "Download বাতিল করা হয়েছে"
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            onProgress(
                                (downloadedBytes.toDouble() / TOTAL_BYTES)
                                    .coerceIn(0.0, 1.0),
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                return "Download ব্যর্থ: ${e.message ?: "network সমস্যা"}"
            } finally {
                connection?.disconnect()
            }
            if (temp.length() != file.sizeBytes) {
                temp.delete()
                return "Download অসম্পূর্ণ: ${file.localName} আকার মেলেনি"
            }
            val hash = sha256(temp)
            if (file.sha256 != null && hash != file.sha256) {
                temp.delete()
                return "Checksum মেলেনি: ${file.localName} বাতিল করা হয়েছে"
            }
            computedHashes.append(file.localName).append(' ').append(hash).append('\n')
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                return "ফাইল save করা যায়নি: ${file.localName}"
            }
        }
        try {
            File(dir, "hashes.txt").writeText(computedHashes.toString())
            File(dir, "LICENSE-NOTICE.txt").writeText(
                "Bangla Zipformer model by SayedShaun " +
                    "(SayedShaun/bangla-zipformer-onnx), CC BY-SA 4.0. " +
                    "Engine: sherpa-onnx v2.0.4, Apache 2.0.\n",
            )
        } catch (e: Exception) {
            // Notice files are best-effort.
        }
        onProgress(1.0)
        return null
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
