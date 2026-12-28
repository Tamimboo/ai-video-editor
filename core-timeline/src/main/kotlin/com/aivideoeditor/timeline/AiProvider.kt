package com.aivideoeditor.timeline

/**
 * AI provider contract (used in step 11). Preset providers such as
 * Gemini and OpenRouter, plus a Custom API option so new websites
 * or models can be added by the user. Keys live encrypted on the
 * phone only: never in code, APK or logs. Transcript, summary and
 * keyframes go to a provider only after user consent, and the app
 * must show which provider receives them.
 */
data class AiProviderConfig(
    val id: String,
    val displayName: String,
    val baseUrl: String,
    val model: String,
    val isCustom: Boolean = false,
    val extraHeaders: Map<String, String> = emptyMap(),
)

data class AiProviderCapabilities(
    val supportsToolCalling: Boolean,
    val supportsVision: Boolean,
    val maxContextTokens: Int?,
)

data class AiConnectionTestResult(
    val ok: Boolean,
    val capabilities: AiProviderCapabilities?,
    val error: String?,
)
