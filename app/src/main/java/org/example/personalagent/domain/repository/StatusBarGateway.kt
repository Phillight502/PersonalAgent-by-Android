package org.example.personalagent.domain.repository

interface StatusBarGateway {
    suspend fun refresh()

    fun cancel()
}