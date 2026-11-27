package org.example.personalagent.domain.model.time

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@JvmInline
value class AbsoluteInstant(val epochMillis: Long) : Comparable<AbsoluteInstant> {
    fun toInstant(): Instant = Instant.ofEpochMilli(epochMillis)

    fun toLocalDateTime(zone: ZoneId): LocalDateTime = toInstant().atZone(zone).toLocalDateTime()

    override fun compareTo(other: AbsoluteInstant): Int = epochMillis.compareTo(other.epochMillis)

    companion object {
        fun of(instant: Instant): AbsoluteInstant = AbsoluteInstant(instant.toEpochMilli())

        fun of(localDateTime: LocalDateTime, zone: ZoneId): AbsoluteInstant =
            AbsoluteInstant(localDateTime.atZone(zone).toInstant().toEpochMilli())
    }
}