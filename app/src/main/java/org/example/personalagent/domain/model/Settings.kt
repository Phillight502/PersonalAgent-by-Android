package org.example.personalagent.domain.model

data class Settings(
    val textModel: String = "",
    val imageModel: String = "",
    val remindersEnabled: Boolean = true,
    val statusBarEnabled: Boolean = true,
    val confirmCreate: Boolean = true,
    val confirmModifyCancel: Boolean = true,
    val bufferMinutes: Int = 30,
    val ttsEnabled: Boolean = false,
    val ttsEngine: String? = null,
    val deepThinkingEnabled: Boolean = false,
    val agreementAccepted: Boolean = false,
    val notificationPermissionRequested: Boolean = false,
    val lastReadMessageId: String? = null
) {
    init {
        require(bufferMinutes in BUFFER_OPTIONS) {
            "buffer minutes must be one of 0, 15, 30 or 60"
        }
    }

    companion object {
        val BUFFER_OPTIONS = setOf(0, 15, 30, 60)

        fun defaults(): Settings = Settings()
    }
}