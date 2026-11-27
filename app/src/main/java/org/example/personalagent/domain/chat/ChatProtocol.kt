package org.example.personalagent.domain.chat

import org.example.personalagent.domain.provider.ModelErrorCategory
import org.json.JSONArray
import org.json.JSONObject

data class ChatToolCall(
    val id: String,
    val name: String,
    val arguments: JSONObject
)

data class ChatMessage(
    val role: String,
    val content: String?,
    val toolCalls: List<ChatToolCall> = emptyList(),
    val toolCallId: String? = null
) {
    companion object {
        fun system(text: String) = ChatMessage("system", text)
        fun user(text: String) = ChatMessage("user", text)
        fun assistant(text: String?) = ChatMessage("assistant", text)
        fun tool(toolCallId: String, text: String) = ChatMessage("tool", text, toolCallId = toolCallId)
    }
}

data class ChatCompletionOutcome(
    val success: Boolean,
    val content: String? = null,
    val toolCalls: List<ChatToolCall> = emptyList(),
    val rawAssistant: ChatMessage? = null,
    val errorMessage: String? = null,
    val category: ModelErrorCategory? = null
)

object ChatProtocol {
    const val SUBMIT_REPLY = AgentTools.SUBMIT_REPLY
    const val CLAIM_EXECUTED = "EXECUTED"
    const val CLAIM_NOT_EXECUTED = "NOT_EXECUTED"

    fun encodeMessages(messages: List<ChatMessage>): JSONArray {
        val array = JSONArray()
        messages.forEach { message ->
            val json = JSONObject().put("role", message.role)
            when (message.role) {
                "tool" -> {
                    json.put("tool_call_id", message.toolCallId ?: "")
                    json.put("content", message.content ?: "")
                }
                "assistant" -> {
                    message.content?.let { json.put("content", it) }
                    if (message.toolCalls.isNotEmpty()) {
                        json.put("tool_calls", encodeToolCalls(message.toolCalls))
                    }
                }
                else -> json.put("content", message.content ?: "")
            }
            array.put(json)
        }
        return array
    }

    private fun encodeToolCalls(calls: List<ChatToolCall>): JSONArray {
        val array = JSONArray()
        calls.forEach { call ->
            array.put(
                JSONObject()
                    .put("id", call.id)
                    .put("type", "function")
                    .put(
                        "function",
                        JSONObject()
                            .put("name", call.name)
                            .put("arguments", call.arguments.toString())
                    )
            )
        }
        return array
    }

    fun parseCompletion(body: String): ChatCompletionOutcome {
        val root = try {
            JSONObject(body)
        } catch (e: Exception) {
            return ChatCompletionOutcome(
                success = false,
                errorMessage = "响应不是合法 JSON",
                category = ModelErrorCategory.PARSE
            )
        }
        val choices = root.optJSONArray("choices")
        if (choices == null || choices.length() == 0) {
            return ChatCompletionOutcome(
                success = false,
                errorMessage = "响应缺少 choices",
                category = ModelErrorCategory.PARSE
            )
        }
        val choice = choices.optJSONObject(0)
            ?: return ChatCompletionOutcome(
                success = false,
                errorMessage = "响应缺少 choice",
                category = ModelErrorCategory.PARSE
            )
        val message = choice.optJSONObject("message")
            ?: return ChatCompletionOutcome(
                success = false,
                errorMessage = "响应缺少 message",
                category = ModelErrorCategory.PARSE
            )
        val calls = parseToolCalls(message.optJSONArray("tool_calls"))
        val rawAssistant = ChatMessage(
            role = "assistant",
            content = message.optString("content").takeIf { it.isNotBlank() },
            toolCalls = calls
        )
        return ChatCompletionOutcome(
            success = true,
            content = rawAssistant.content,
            toolCalls = calls,
            rawAssistant = rawAssistant
        )
    }

    private fun parseToolCalls(array: JSONArray?): List<ChatToolCall> {
        if (array == null) return emptyList()
        val result = mutableListOf<ChatToolCall>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val function = item.optJSONObject("function") ?: continue
            val name = function.optString("name").takeIf { it.isNotBlank() } ?: continue
            val arguments = try {
                JSONObject(function.optString("arguments"))
            } catch (e: Exception) {
                JSONObject()
            }
            result += ChatToolCall(
                id = item.optString("id").ifBlank { "call_$index" },
                name = name,
                arguments = arguments
            )
        }
        return result
    }
}