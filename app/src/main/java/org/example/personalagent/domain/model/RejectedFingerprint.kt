package org.example.personalagent.domain.model

import org.example.personalagent.domain.model.time.AbsoluteInstant

data class RejectedFingerprint(
    val fingerprint: String,
    val createdAt: AbsoluteInstant
) {
    init {
        require(fingerprint.isNotBlank()) { "fingerprint must not be blank" }
    }
}