package org.example.personalagent.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.example.personalagent.domain.chat.ChatCompletionOutcome
import org.example.personalagent.domain.chat.ChatCompletionResult
import org.example.personalagent.domain.chat.ChatMessage
import org.example.personalagent.domain.chat.ChatModelGateway
import org.example.personalagent.domain.chat.ChatProtocol
import org.example.personalagent.domain.provider.ApiKeySanitizer
import org.example.personalagent.domain.provider.ModelConnectionResult
import org.example.personalagent.domain.provider.ModelErrorCategory
import org.example.personalagent.domain.provider.ModelErrorClassifier
import org.example.personalagent.domain.provider.OpenAiEndpointResolver
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

class ModelClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val endpointResolver: (String) -> String? = OpenAiEndpointResolver::chatCompletionsUrl,
    private val visionHttpClient: OkHttpClient = defaultVisionHttpClient()
) : ChatModelGateway {
    suspend fun testConnection(
        baseUrl: String,
        apiKey: String,
        model: String
    ): ModelConnectionResult = withContext(Dispatchers.IO) {
        val endpoint = endpointResolver(baseUrl)
            ?: return@withContext ModelConnectionResult(
                success = false,
                message = "Base URL 必须是有效的 HTTPS 地址",
                category = ModelErrorCategory.INVALID_CONFIG
            )
        val sanitizedKey = ApiKeySanitizer.sanitize(apiKey)
        val targetModel = model.trim()
        if (sanitizedKey.isBlank() || targetModel.isBlank()) {
            return@withContext ModelConnectionResult(
                success = false,
                message = "API Key 与文本模型不能为空",
                category = ModelErrorCategory.INVALID_CONFIG
            )
        }

        val payload = JSONObject()
            .put("model", targetModel)
            .put(
                "messages",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", "ping")
                )
            )
            .put("max_tokens", 1)
            .put("stream", false)
            .toString()

        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $sanitizedKey")
            .header("Content-Type", JSON_MEDIA_TYPE.toString())
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext ModelConnectionResult(
                        success = false,
                        message = errorMessage(response.code, body),
                        category = ModelErrorClassifier.classify(response.code)
                    )
                }
                val parsed = try {
                    JSONObject(body)
                } catch (e: Exception) {
                    return@withContext ModelConnectionResult(
                        success = false,
                        message = "响应不是合法 JSON",
                        category = ModelErrorCategory.PARSE
                    )
                }
                val choices = parsed.optJSONArray("choices")
                if (choices == null || choices.length() == 0) {
                    return@withContext ModelConnectionResult(
                        success = false,
                        message = "响应缺少 choices，无法确认模型可用",
                        category = ModelErrorCategory.PARSE
                    )
                }
                ModelConnectionResult(
                    success = true,
                    message = "连接成功（$targetModel）"
                )
            }
        } catch (e: SocketTimeoutException) {
            ModelConnectionResult(
                success = false,
                message = "连接超时",
                category = ModelErrorCategory.TIMEOUT
            )
        } catch (e: IOException) {
            ModelConnectionResult(
                success = false,
                message = "网络不可达或连接失败",
                category = ModelErrorCategory.NETWORK
            )
        } catch (e: Exception) {
            ModelConnectionResult(
                success = false,
                message = "请求失败：${e.message ?: "未知错误"}",
                category = ModelErrorCategory.UNKNOWN
            )
        }
    }

    override suspend fun complete(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        maxTokens: Int,
        presetKey: String?,
        deepThinking: Boolean
    ): ChatCompletionResult = withContext(Dispatchers.IO) {
        val endpoint = endpointResolver(baseUrl)
            ?: return@withContext ChatCompletionResult(
                success = false,
                message = "Base URL 必须是有效的 HTTPS 地址",
                category = ModelErrorCategory.INVALID_CONFIG
            )
        val sanitizedKey = ApiKeySanitizer.sanitize(apiKey)
        val targetModel = model.trim()
        if (sanitizedKey.isBlank() || targetModel.isBlank()) {
            return@withContext ChatCompletionResult(
                success = false,
                message = "API Key 与文本模型不能为空",
                category = ModelErrorCategory.INVALID_CONFIG
            )
        }
        if (messages.isEmpty()) {
            return@withContext ChatCompletionResult(
                success = false,
                message = "请求内容为空",
                category = ModelErrorCategory.INVALID_CONFIG
            )
        }

        val payload = JSONObject()
            .put("model", targetModel)
            .put(
                "messages",
                JSONArray().apply {
                    messages.forEach { message ->
                        put(
                            JSONObject()
                                .put("role", message.role)
                                .put("content", message.content)
                        )
                    }
                }
            )
            .put("max_tokens", maxTokens)
            .put("stream", false)
        applyThinking(payload, presetKey, targetModel, deepThinking)

        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $sanitizedKey")
            .header("Content-Type", JSON_MEDIA_TYPE.toString())
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext ChatCompletionResult(
                        success = false,
                        message = errorMessage(response.code, body),
                        category = ModelErrorClassifier.classify(response.code)
                    )
                }
                val parsed = try {
                    JSONObject(body)
                } catch (e: Exception) {
                    return@withContext ChatCompletionResult(
                        success = false,
                        message = "响应不是合法 JSON",
                        category = ModelErrorCategory.PARSE
                    )
                }
                val content = parsed.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                if (content.isNullOrBlank()) {
                    return@withContext ChatCompletionResult(
                        success = false,
                        message = "响应缺少回复内容",
                        category = ModelErrorCategory.PARSE
                    )
                }
                ChatCompletionResult(success = true, content = content)
            }
        } catch (e: SocketTimeoutException) {
            ChatCompletionResult(
                success = false,
                message = "连接超时",
                category = ModelErrorCategory.TIMEOUT
            )
        } catch (e: IOException) {
            ChatCompletionResult(
                success = false,
                message = "网络不可达或连接失败",
                category = ModelErrorCategory.NETWORK
            )
        } catch (e: Exception) {
            ChatCompletionResult(
                success = false,
                message = "请求失败：${e.message ?: "未知错误"}",
                category = ModelErrorCategory.UNKNOWN
            )
        }
    }

    override suspend fun chatWithTools(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        tools: JSONArray,
        maxTokens: Int,
        presetKey: String?,
        deepThinking: Boolean
    ): ChatCompletionOutcome = withContext(Dispatchers.IO) {
        val endpoint = endpointResolver(baseUrl)
            ?: return@withContext ChatCompletionOutcome(
                success = false,
                errorMessage = "Base URL 必须是有效的 HTTPS 地址",
                category = ModelErrorCategory.INVALID_CONFIG
            )
        val sanitizedKey = ApiKeySanitizer.sanitize(apiKey)
        val targetModel = model.trim()
        if (sanitizedKey.isBlank() || targetModel.isBlank()) {
            return@withContext ChatCompletionOutcome(
                success = false,
                errorMessage = "API Key 与文本模型不能为空",
                category = ModelErrorCategory.INVALID_CONFIG
            )
        }
        if (messages.isEmpty()) {
            return@withContext ChatCompletionOutcome(
                success = false,
                errorMessage = "请求内容为空",
                category = ModelErrorCategory.INVALID_CONFIG
            )
        }

        val payload = JSONObject()
            .put("model", targetModel)
            .put("messages", ChatProtocol.encodeMessages(messages))
            .put("tools", tools)
            .put("tool_choice", "auto")
            .put("max_tokens", maxTokens)
            .put("stream", false)
        applyThinking(payload, presetKey, targetModel, deepThinking)

        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $sanitizedKey")
            .header("Content-Type", JSON_MEDIA_TYPE.toString())
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext ChatCompletionOutcome(
                        success = false,
                        errorMessage = errorMessage(response.code, body),
                        category = ModelErrorClassifier.classify(response.code)
                    )
                }
                ChatProtocol.parseCompletion(body)
            }
        } catch (e: SocketTimeoutException) {
            ChatCompletionOutcome(
                success = false,
                errorMessage = "连接超时",
                category = ModelErrorCategory.TIMEOUT
            )
        } catch (e: IOException) {
            ChatCompletionOutcome(
                success = false,
                errorMessage = "网络不可达或连接失败",
                category = ModelErrorCategory.NETWORK
            )
        } catch (e: Exception) {
            ChatCompletionOutcome(
                success = false,
                errorMessage = "请求失败：${e.message ?: "未知错误"}",
                category = ModelErrorCategory.UNKNOWN
            )
        }
    }

    override suspend fun transcribeImage(
        baseUrl: String,
        apiKey: String,
        model: String,
        imageBytes: ByteArray,
        mimeType: String,
        systemPrompt: String,
        instruction: String,
        maxTokens: Int
    ): ChatCompletionResult = withContext(Dispatchers.IO) {
        val endpoint = endpointResolver(baseUrl)
            ?: return@withContext ChatCompletionResult(
                success = false,
                message = "Base URL 必须是有效的 HTTPS 地址",
                category = ModelErrorCategory.INVALID_CONFIG
            )
        val sanitizedKey = ApiKeySanitizer.sanitize(apiKey)
        val targetModel = model.trim()
        if (sanitizedKey.isBlank() || targetModel.isBlank()) {
            return@withContext ChatCompletionResult(
                success = false,
                message = "API Key 与图片模型不能为空",
                category = ModelErrorCategory.INVALID_CONFIG
            )
        }
        if (imageBytes.isEmpty()) {
            return@withContext ChatCompletionResult(
                success = false,
                message = "图片内容为空",
                category = ModelErrorCategory.INVALID_CONFIG
            )
        }

        val base64 = java.util.Base64.getEncoder().encodeToString(imageBytes)
        val content = JSONArray()
            .put(JSONObject().put("type", "text").put("text", instruction))
            .put(
                JSONObject()
                    .put("type", "image_url")
                    .put(
                        "image_url",
                        JSONObject().put("url", "data:$mimeType;base64,$base64")
                    )
            )
        val payload = JSONObject()
            .put("model", targetModel)
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt))
                    .put(JSONObject().put("role", "user").put("content", content))
            )
            .put("max_tokens", maxTokens)
            .put("stream", false)

        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $sanitizedKey")
            .header("Content-Type", JSON_MEDIA_TYPE.toString())
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        try {
            visionHttpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext ChatCompletionResult(
                        success = false,
                        message = errorMessage(response.code, body),
                        category = ModelErrorClassifier.classify(response.code)
                    )
                }
                val parsed = try {
                    JSONObject(body)
                } catch (e: Exception) {
                    return@withContext ChatCompletionResult(
                        success = false,
                        message = "响应不是合法 JSON",
                        category = ModelErrorCategory.PARSE
                    )
                }
                val text = parsed.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                if (text.isNullOrBlank()) {
                    return@withContext ChatCompletionResult(
                        success = false,
                        message = "图片识别没有返回内容",
                        category = ModelErrorCategory.PARSE
                    )
                }
                ChatCompletionResult(success = true, content = text)
            }
        } catch (e: SocketTimeoutException) {
            ChatCompletionResult(
                success = false,
                message = "图片识别超时",
                category = ModelErrorCategory.TIMEOUT
            )
        } catch (e: IOException) {
            ChatCompletionResult(
                success = false,
                message = "网络不可达或连接失败",
                category = ModelErrorCategory.NETWORK
            )
        } catch (e: Exception) {
            ChatCompletionResult(
                success = false,
                message = "图片识别失败：${e.message ?: "未知错误"}",
                category = ModelErrorCategory.UNKNOWN
            )
        }
    }

    private fun errorMessage(code: Int, body: String): String {
        val serverMessage = try {
            JSONObject(body).optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            null
        }
        return serverMessage?.let { "$it（HTTP $code）" } ?: "请求失败（HTTP $code）"
    }

    private fun applyThinking(
        payload: JSONObject,
        presetKey: String?,
        model: String,
        deepThinking: Boolean
    ) {
        val provider = presetKey ?: return
        if (provider != "deepseek" && provider != "zhipu") return
        if (provider == "deepseek" && model.contains("reasoner")) return
        payload.put(
            "thinking",
            JSONObject().put("type", if (deepThinking) "enabled" else "disabled")
        )
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(90, TimeUnit.SECONDS)
            .build()

        fun defaultVisionHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(180, TimeUnit.SECONDS)
            .callTimeout(200, TimeUnit.SECONDS)
            .build()
    }
}