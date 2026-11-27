package org.example.personalagent.domain.model

import org.example.personalagent.domain.model.time.AbsoluteInstant

data class Message(
    val id: String,
    val role: MessageRole,
    val text: String? = null,
    val imageUri: String? = null,
    val attachmentKind: AttachmentKind? = null,
    val attachmentUri: String? = null,
    val attachmentName: String? = null,
    val attachmentDigest: String? = null,
    val trace: String? = null,
    val createdAt: AbsoluteInstant
) {
    init {
        require(id.isNotBlank()) { "message id must not be blank" }
        require(!(text.isNullOrBlank() && imageUri == null && attachmentUri == null)) {
            "message requires text or an attachment"
        }
        require(role == MessageRole.USER || (imageUri == null && attachmentUri == null)) {
            "only user messages can carry an attachment"
        }
    }

    val resolvedAttachmentUri: String?
        get() = attachmentUri ?: imageUri

    val resolvedAttachmentKind: AttachmentKind?
        get() = attachmentKind ?: if (imageUri != null) AttachmentKind.IMAGE else null
}