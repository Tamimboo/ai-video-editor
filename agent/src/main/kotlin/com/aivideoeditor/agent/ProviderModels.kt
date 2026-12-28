package com.aivideoeditor.agent

/**
 * Provider model catalog parsing (pure Kotlin, unit-tested).
 *
 * OpenRouter `GET https://openrouter.ai/api/v1/models` (verified
 * 2026-12-28): `{data:[{id, name, context_length,
 * pricing:{prompt, completion}}]}` where prices are USD-per-token
 * decimal strings; "0" means free, "-1" means dynamic/unknown
 * pricing (never treat as free), and free variants also carry a
 * `:free` id suffix. The same shape works for other
 * OpenAI-compatible `/models` endpoints (pricing may be absent).
 */
data class ProviderModel(
    val id: String,
    val name: String,
    val contextLength: Long? = null,
    /** USD per token; null when unknown/dynamic. */
    val promptPrice: Double? = null,
    val completionPrice: Double? = null,
) {
    val isFree: Boolean
        get() = id.endsWith(":free") ||
            (promptPrice == 0.0 && completionPrice == 0.0)

    /** Short price label, e.g. "Free" or "$0.15/$0.60 per 1M". */
    fun priceLabel(): String {
        if (isFree) return "Free"
        val prompt = promptPrice ?: return "দাম জানা নেই"
        val completion = completionPrice ?: return "দাম জানা নেই"
        return "$" + "%.2f".format(prompt * 1_000_000) + "/$" +
            "%.2f".format(completion * 1_000_000) + " প্রতি 1M token"
    }
}

object ProviderModels {
    fun parse(json: String): List<ProviderModel> {
        val root = runCatching { MiniJson.parse(json) }.getOrNull()
            as? Map<*, *> ?: return emptyList()
        val data = root["data"] as? List<*> ?: return emptyList()
        return data.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            val id = map["id"] as? String ?: return@mapNotNull null
            val pricing = map["pricing"] as? Map<*, *>
            ProviderModel(
                id = id,
                name = (map["name"] as? String)?.ifBlank { id } ?: id,
                contextLength = (map["context_length"] as? Number)?.toLong(),
                promptPrice = price(pricing?.get("prompt")),
                completionPrice = price(pricing?.get("completion")),
            )
        }
    }

    /** "-1" (dynamic) and junk become null, never free. */
    private fun price(raw: Any?): Double? {
        val value = when (raw) {
            is Number -> raw.toDouble()
            is String -> raw.toDoubleOrNull()
            else -> null
        } ?: return null
        return if (value < 0.0) null else value
    }

    /** Free first, then cheapest, then name; search + free filter. */
    fun filter(
        models: List<ProviderModel>,
        query: String,
        onlyFree: Boolean,
    ): List<ProviderModel> {
        val q = query.trim().lowercase()
        return models
            .filter { !onlyFree || it.isFree }
            .filter {
                q.isEmpty() || it.id.lowercase().contains(q) ||
                    it.name.lowercase().contains(q)
            }
            .sortedWith(
                compareByDescending<ProviderModel> { it.isFree }
                    .thenBy { it.promptPrice ?: Double.MAX_VALUE }
                    .thenBy { it.name.lowercase() },
            )
    }
}
