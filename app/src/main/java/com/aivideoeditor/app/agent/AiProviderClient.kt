package com.aivideoeditor.app.agent

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.aivideoeditor.agent.MiniJson
import com.aivideoeditor.agent.ProviderModel
import com.aivideoeditor.agent.ProviderModels
import com.aivideoeditor.timeline.AiProviderConfig
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Step 11 provider settings + OpenAI-compatible HTTP client.
 * API keys are encrypted with an Android Keystore AES-GCM key and
 * kept in SharedPreferences as ciphertext only. Keys are sent only
 * in the Authorization header to the provider the user chose, and
 * are never logged. No Antigravity login (unsupported in third
 * party apps); the user supplies their own API key.
 */
class ProviderStore(context: Context) {
    private val prefs = context.getSharedPreferences("ai_provider", Context.MODE_PRIVATE)

    fun load(): AiProviderConfig = AiProviderConfig(
        id = prefs.getString("id", "openrouter") ?: "openrouter",
        displayName = prefs.getString("name", "OpenRouter") ?: "OpenRouter",
        baseUrl = prefs.getString("baseUrl", "") ?: "",
        model = prefs.getString("model", "") ?: "",
        isCustom = prefs.getBoolean("custom", false),
        extraHeaders = parseHeaders(prefs.getString("headers", "") ?: ""),
    )

    fun save(config: AiProviderConfig, apiKey: String?) {
        val editor = prefs.edit()
            .putString("id", config.id)
            .putString("name", config.displayName)
            .putString("baseUrl", config.baseUrl)
            .putString("model", config.model)
            .putBoolean("custom", config.isCustom)
            .putString(
                "headers",
                config.extraHeaders.entries.joinToString("\n") { "${it.key}: ${it.value}" },
            )
        if (apiKey != null) {
            if (apiKey.isBlank()) editor.remove("keyEnc") else editor.putString("keyEnc", encrypt(apiKey))
        }
        editor.apply()
    }

    fun hasKey(): Boolean = !prefs.getString("keyEnc", null).isNullOrBlank()

    fun apiKey(): String? {
        val stored = prefs.getString("keyEnc", null) ?: return null
        return try {
            decrypt(stored)
        } catch (e: Exception) {
            null
        }
    }

    private fun parseHeaders(text: String): Map<String, String> =
        text.lines().mapNotNull { line ->
            val idx = line.indexOf(':')
            if (idx <= 0) null else line.substring(0, idx).trim() to line.substring(idx + 1).trim()
        }.toMap()

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(cipherText, Base64.NO_WRAP)
    }

    private fun decrypt(stored: String): String {
        val parts = stored.split(":", limit = 2)
        require(parts.size == 2) { "সংরক্ষিত key ভাঙা" }
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val cipherText = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(cipherText), Charsets.UTF_8)
    }

    companion object {
        private const val ALIAS = "ai_provider_key"
    }
}

class AiClient(private val config: AiProviderConfig, private val apiKey: String) {

    private fun endpoint(path: String): String =
        config.baseUrl.trim().trimEnd('/') + path

    private fun open(url: String, method: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 20_000
        connection.readTimeout = 120_000
        connection.setRequestProperty("Authorization", "Bearer $apiKey")
        connection.setRequestProperty("Content-Type", "application/json")
        for ((name, value) in config.extraHeaders) {
            // Never let extra headers override the key header.
            if (!name.equals("Authorization", ignoreCase = true)) {
                connection.setRequestProperty(name, value)
            }
        }
        return connection
    }

    private fun readBody(connection: HttpURLConnection): String {
        val stream = if (connection.responseCode in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream
        } ?: return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }

    /** GET /models; returns model ids, empty when unsupported. */
    fun listModels(): Result<List<String>> =
        listProviderModels().map { models -> models.map { it.id } }

    /**
     * GET /models with pricing (OpenRouter shape). The key goes
     * only in the Authorization header; it is never logged.
     */
    fun listProviderModels(): Result<List<ProviderModel>> = try {
        val connection = open(endpoint("/models"), "GET")
        val body = readBody(connection)
        if (connection.responseCode !in 200..299) {
            Result.failure(
                IllegalStateException(
                    "HTTP ${connection.responseCode}: ${body.take(200)}",
                ),
            )
        } else {
            Result.success(ProviderModels.parse(body))
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    /** One chat completion; returns the assistant text. */
    fun chat(prompt: String): Result<String> = try {
        val connection = open(endpoint("/chat/completions"), "POST")
        connection.doOutput = true
        val payload = "{\"model\":\"${MiniJson.escape(config.model)}\"," +
            "\"messages\":[{\"role\":\"user\",\"content\":\"${MiniJson.escape(prompt)}\"}]," +
            "\"temperature\":0.2}"
        connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
        val body = readBody(connection)
        if (connection.responseCode !in 200..299) {
            Result.failure(IllegalStateException("HTTP ${connection.responseCode}: ${body.take(300)}"))
        } else {
            val root = MiniJson.parse(body) as? Map<*, *>
            val choices = root?.get("choices") as? List<*>
            val first = choices?.firstOrNull() as? Map<*, *>
            val message = first?.get("message") as? Map<*, *>
            val content = message?.get("content") as? String
            if (content.isNullOrBlank()) {
                Result.failure(IllegalStateException("মডেল খালি উত্তর দিয়েছে"))
            } else {
                Result.success(content)
            }
        }
    } catch (e: Exception) {
        Result.failure(e)
    }
}
