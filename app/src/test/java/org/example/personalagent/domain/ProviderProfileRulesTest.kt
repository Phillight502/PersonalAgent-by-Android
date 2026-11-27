package org.example.personalagent.domain

import org.example.personalagent.domain.provider.ApiKeySanitizer
import org.example.personalagent.domain.provider.ModelErrorCategory
import org.example.personalagent.domain.provider.ModelErrorClassifier
import org.example.personalagent.domain.provider.OpenAiEndpointResolver
import org.example.personalagent.domain.provider.ProviderPresets
import org.example.personalagent.domain.provider.ProviderProfileDraft
import org.example.personalagent.domain.provider.ProviderValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderProfileRulesTest {
    @Test
    fun resolvesBaseUrlAndFullEndpoint() {
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            OpenAiEndpointResolver.chatCompletionsUrl("https://api.openai.com/v1")
        )
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            OpenAiEndpointResolver.chatCompletionsUrl("https://api.openai.com/v1/chat/completions")
        )
        assertEquals(
            "https://example.com/v1/chat/completions",
            OpenAiEndpointResolver.chatCompletionsUrl("https://example.com")
        )
        assertEquals(
            "https://example.com/v1/chat/completions",
            OpenAiEndpointResolver.chatCompletionsUrl("https://example.com/")
        )
        assertEquals(
            "https://open.bigmodel.cn/api/paas/v4/chat/completions",
            OpenAiEndpointResolver.chatCompletionsUrl("https://open.bigmodel.cn/api/paas/v4")
        )
        assertEquals(
            "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions",
            OpenAiEndpointResolver.chatCompletionsUrl("https://dashscope.aliyuncs.com/compatible-mode/v1")
        )
    }

    @Test
    fun rejectsCleartextOrInvalidBaseUrl() {
        assertNull(OpenAiEndpointResolver.chatCompletionsUrl("http://example.com/v1"))
        assertNull(OpenAiEndpointResolver.chatCompletionsUrl(""))
        assertFalse(ProviderValidator.validateBaseUrl("http://example.com/v1"))
        assertTrue(ProviderValidator.validateBaseUrl("https://example.com/v1"))
    }

    @Test
    fun sanitizesWhitespaceZeroWidthAndControlChars() {
        val raw = " sk-\n123\u200B\u0000 "
        assertEquals("sk-123", ApiKeySanitizer.sanitize(raw))
    }

    @Test
    fun validatesDraftFieldsAndKeyRetention() {
        val invalidUrl = ProviderProfileDraft(
            name = "Test",
            presetKey = "openai",
            baseUrl = "http://example.com/v1",
            apiKey = "sk-test",
            textModel = "gpt-4o-mini",
            imageModel = null
        )
        assertTrue(ProviderValidator.validateDraft(invalidUrl, existingHasKey = false) != null)

        val missingKey = invalidUrl.copy(baseUrl = "https://example.com/v1", apiKey = " ")
        assertTrue(ProviderValidator.validateDraft(missingKey, existingHasKey = false) != null)
        assertNull(ProviderValidator.validateDraft(missingKey, existingHasKey = true))

        val noModel = invalidUrl.copy(baseUrl = "https://example.com/v1", apiKey = "sk", textModel = " ")
        assertTrue(ProviderValidator.validateDraft(noModel, existingHasKey = true) != null)
    }

    @Test
    fun classifiesHttpErrors() {
        assertEquals(ModelErrorCategory.AUTH, ModelErrorClassifier.classify(401))
        assertEquals(ModelErrorCategory.AUTH, ModelErrorClassifier.classify(403))
        assertEquals(ModelErrorCategory.NOT_FOUND, ModelErrorClassifier.classify(404))
        assertEquals(ModelErrorCategory.TIMEOUT, ModelErrorClassifier.classify(408))
        assertEquals(ModelErrorCategory.RATE_LIMIT, ModelErrorClassifier.classify(429))
        assertEquals(ModelErrorCategory.SERVER, ModelErrorClassifier.classify(503))
        assertEquals(ModelErrorCategory.INVALID_CONFIG, ModelErrorClassifier.classify(400))
        assertEquals(ModelErrorCategory.UNKNOWN, ModelErrorClassifier.classify(418))
    }

    @Test
    fun presetsUseHttpsAndExposeModels() {
        ProviderPresets.all.filter { it.key != ProviderPresets.custom.key }.forEach { preset ->
            assertTrue(preset.baseUrl.startsWith("https://"))
            assertTrue(preset.textModels.isNotEmpty())
            assertEquals(preset.key, ProviderPresets.byKey(preset.key).key)
        }
        assertEquals(ProviderPresets.custom.key, ProviderPresets.byKey("unknown").key)
    }
}