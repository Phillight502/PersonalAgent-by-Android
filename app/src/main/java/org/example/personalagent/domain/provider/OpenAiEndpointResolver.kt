package org.example.personalagent.domain.provider

import java.net.URI

object OpenAiEndpointResolver {
    fun chatCompletionsUrl(baseUrl: String): String? {
        val value = baseUrl.trim().trimEnd('/')
        if (!value.startsWith("https://", ignoreCase = true)) return null
        if (value.endsWith("/chat/completions")) return value

        val uri = try {
            URI(value)
        } catch (e: Exception) {
            return null
        }
        if (uri.query != null || uri.fragment != null) return null
        val path = uri.path.orEmpty()
        return if (path.isEmpty() || path == "/") {
            "$value/v1/chat/completions"
        } else {
            "$value/chat/completions"
        }
    }
}