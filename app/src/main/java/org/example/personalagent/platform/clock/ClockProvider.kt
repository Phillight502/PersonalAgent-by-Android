package org.example.personalagent.platform.clock

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

interface ClockProvider {
    fun now(): LocalDateTime
    fun today(): LocalDate
    fun zone(): ZoneId
}

class SystemClockProvider : ClockProvider {
    override fun now(): LocalDateTime = LocalDateTime.now()
    override fun today(): LocalDate = LocalDate.now()
    override fun zone(): ZoneId = ZoneId.systemDefault()
}