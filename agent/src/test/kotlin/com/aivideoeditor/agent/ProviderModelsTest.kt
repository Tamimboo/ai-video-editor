package com.aivideoeditor.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderModelsTest {

    private val sample = """
        {"data":[
          {"id":"openai/gpt-4o-mini","name":"GPT-4o mini","context_length":128000,
           "pricing":{"prompt":"0.00000015","completion":"0.0000006"}},
          {"id":"google/gemma-2-9b-it:free","name":"Gemma 2 9B (free)",
           "context_length":8192,"pricing":{"prompt":"0","completion":"0"}},
          {"id":"some/zero-model","name":"Zero","pricing":{"prompt":"0","completion":"0"}},
          {"id":"openrouter/auto","name":"Auto Router",
           "pricing":{"prompt":"-1","completion":"-1"}},
          {"id":"plain/model","name":"Plain"},
          {"name":"no id here"}
        ]}
    """.trimIndent()

    @Test
    fun parsesOpenRouterShapeAndFreeDetection() {
        val models = ProviderModels.parse(sample)
        assertEquals(5, models.size)
        val byId = models.associateBy { it.id }
        assertTrue(byId.getValue("google/gemma-2-9b-it:free").isFree)
        assertTrue(byId.getValue("some/zero-model").isFree)
        assertFalse(byId.getValue("openai/gpt-4o-mini").isFree)
        // Dynamic "-1" pricing is unknown, never free.
        assertFalse(byId.getValue("openrouter/auto").isFree)
        assertNull(byId.getValue("openrouter/auto").promptPrice)
        assertFalse(byId.getValue("plain/model").isFree)
        assertEquals(128000L, byId.getValue("openai/gpt-4o-mini").contextLength)
        assertTrue(byId.getValue("openai/gpt-4o-mini").priceLabel().contains("0.15"))
        assertEquals("Free", byId.getValue("some/zero-model").priceLabel())
    }

    @Test
    fun filterFreeFirstSearchAndOnlyFree() {
        val models = ProviderModels.parse(sample)
        val all = ProviderModels.filter(models, "", onlyFree = false)
        assertTrue(all.first().isFree)
        val free = ProviderModels.filter(models, "", onlyFree = true)
        assertEquals(2, free.size)
        assertTrue(free.all { it.isFree })
        val search = ProviderModels.filter(models, "gemma", onlyFree = false)
        assertEquals(listOf("google/gemma-2-9b-it:free"), search.map { it.id })
        assertTrue(ProviderModels.parse("not json").isEmpty())
        assertTrue(ProviderModels.parse("{}").isEmpty())
    }

    @Test
    fun onlyOpenRouterAndCustomPresets() {
        assertEquals(
            listOf("openrouter", "custom"),
            ProviderPresets.all.map { it.id },
        )
        assertEquals(
            "https://openrouter.ai/api/v1",
            ProviderPresets.all.first().baseUrl,
        )
    }
}
