package org.example.personalagent.domain.model.time

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class EntryDate(val epochDay: Long) : Comparable<EntryDate> {
    val localDate: LocalDate
        get() = LocalDate.ofEpochDay(epochDay)

    fun plusDays(days: Long): EntryDate = EntryDate(epochDay + days)

    fun startInstant(minuteOfDay: MinuteOfDay, zone: ZoneId): Instant =
        localDate.atTime(minuteOfDay.toLocalTime()).atZone(zone).toInstant()

    override fun compareTo(other: EntryDate): Int = epochDay.compareTo(other.epochDay)

    companion object {
        fun of(date: LocalDate): EntryDate = EntryDate(date.toEpochDay())

        fun ofEpochDay(epochDay: Long): EntryDate = EntryDate(epochDay)

        fun of(year: Int, month: Int, day: Int): EntryDate {
            try {
                return of(LocalDate.of(year, month, day))
            } catch (e: DateTimeException) {
                throw IllegalArgumentException("invalid calendar date", e)
            }
        }
    }
}