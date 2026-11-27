package org.example.personalagent.domain.provider

import kotlinx.coroutines.flow.Flow

sealed interface ChatCredentials {
    data class Ready(
        val baseUrl: String,
        val model: String,
        val apiKey: String,
        val presetKey: String? = null,
        val imageModel: String? = null
    ) : ChatCredentials

    data class Missing(val message: String) : ChatCredentials
}

interface ProviderProfileRepository {
    fun observeAll(): Flow<List<ProviderProfile>>
    suspend fun getById(id: String): ProviderProfile?
    suspend fun getCurrent(): ProviderProfile?
    suspend fun save(existingId: String?, draft: ProviderProfileDraft)
    suspend fun delete(id: String)
    suspend fun setCurrent(id: String)
    suspend fun testConnection(id: String): ModelConnectionResult
    suspend fun currentChatCredentials(): ChatCredentials
}