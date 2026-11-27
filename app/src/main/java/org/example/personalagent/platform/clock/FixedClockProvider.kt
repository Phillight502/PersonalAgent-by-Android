package org.example.personalagent.platform.clock

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class FixedClockProvider(
    private var current: LocalDateTime,
    private val timeZone: ZoneId = ZoneId.systemDefault()
) : ClockProvider {
    override fun now(): LocalDateTime = current

    override fun today(): LocalDate = current.toLocalDate()

    override fun zone(): ZoneId = timeZone

    fun setNow(value: LocalDateTime) {
        current = value
    }
}