package org.example.personalagent.domain.provider

import org.example.personalagent.domain.model.time.AbsoluteInstant
import java.net.URI

data class ProviderProfile(
    val id: String,
    val name: String,
    val presetKey: String?,
    val baseUrl: String,
    val hasApiKey: Boolean,
    val textModel: String,
    val imageModel: String?,
    val isCurrent: Boolean,
    val createdAt: AbsoluteInstant,
    val updatedAt: AbsoluteInstant
)

data class ProviderProfileDraft(
    val name: String,
    val presetKey: String?,
    val baseUrl: String,
    val apiKey: String?,
    val textModel: String,
    val imageModel: String?
)

enum class ModelErrorCategory {
    NETWORK,
    TIMEOUT,
    AUTH,
    NOT_FOUND,
    RATE_LIMIT,
    SERVER,
    PARSE,
    INVALID_CONFIG,
    UNKNOWN
}

data class ModelConnectionResult(
    val success: Boolean,
    val message: String,
    val category: ModelErrorCategory? = null
)

object ProviderValidator {
    fun validateBaseUrl(baseUrl: String): Boolean {
        val value = baseUrl.trim()
        if (!value.startsWith("https://", ignoreCase = true)) return false
        return try {
            val uri = URI(value)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        } catch (e: Exception) {
            false
        }
    }

    fun validateDraft(draft: ProviderProfileDraft, existingHasKey: Boolean): String? {
        if (draft.name.isBlank()) return "名称不能为空"
        if (!validateBaseUrl(draft.baseUrl)) return "Base URL 必须是以 https:// 开头的有效地址"
        if (draft.textModel.isBlank()) return "文本模型不能为空"
        val sanitized = ApiKeySanitizer.sanitize(draft.apiKey.orEmpty())
        if (sanitized.isBlank() && !existingHasKey) return "API Key 不能为空"
        return null
    }
}

object ApiKeySanitizer {
    private val zeroWidth = setOf('\u200B', '\u200C', '\u200D', '\uFEFF')

    fun sanitize(raw: String): String = raw
        .filterNot { it.isWhitespace() || it.isISOControl() || it in zeroWidth }
        .trim()
}