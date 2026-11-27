package org.example.personalagent.domain.model.time

@JvmInline
value class RemindBefore(val minutes: Int) {
    init {
        require(minutes >= 0) { "remind-before minutes must not be negative" }
    }

    companion object {
        val ON_TIME = RemindBefore(0)
    }
}