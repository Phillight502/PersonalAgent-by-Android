package org.example.personalagent.domain.chat

import org.example.personalagent.domain.provider.ModelErrorCategory
import org.json.JSONArray

data class ChatCompletionResult(
    val success: Boolean,
    val content: String? = null,
    val message: String? = null,
    val category: ModelErrorCategory? = null
)

interface ChatModelGateway {
    suspend fun complete(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        maxTokens: Int = DEFAULT_MAX_TOKENS,
        presetKey: String? = null,
        deepThinking: Boolean = false
    ): ChatCompletionResult

    suspend fun chatWithTools(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        tools: JSONArray,
        maxTokens: Int = DEFAULT_MAX_TOKENS,
        presetKey: String? = null,
        deepThinking: Boolean = false
    ): ChatCompletionOutcome

    suspend fun transcribeImage(
        baseUrl: String,
        apiKey: String,
        model: String,
        imageBytes: ByteArray,
        mimeType: String,
        systemPrompt: String,
        instruction: String,
        maxTokens: Int = DEFAULT_VISION_MAX_TOKENS
    ): ChatCompletionResult

    companion object {
        const val DEFAULT_MAX_TOKENS = 1200
        const val DEFAULT_VISION_MAX_TOKENS = 4096
        const val IMAGE_TURN_MAX_TOKENS = 4096
    }
}