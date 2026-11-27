package org.example.personalagent.domain.provider

object ModelErrorClassifier {
    fun classify(statusCode: Int): ModelErrorCategory = when {
        statusCode == 401 || statusCode == 403 -> ModelErrorCategory.AUTH
        statusCode == 404 -> ModelErrorCategory.NOT_FOUND
        statusCode == 408 -> ModelErrorCategory.TIMEOUT
        statusCode == 429 -> ModelErrorCategory.RATE_LIMIT
        statusCode in 500..599 -> ModelErrorCategory.SERVER
        statusCode == 400 -> ModelErrorCategory.INVALID_CONFIG
        else -> ModelErrorCategory.UNKNOWN
    }
}