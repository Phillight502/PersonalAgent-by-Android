package org.example.personalagent.domain.model.time

import java.time.LocalTime

data class MinuteOfDay(val value: Int) : Comparable<MinuteOfDay> {
    init {
        require(value in 0..1439) { "minute of day must be in 0..1439" }
    }

    val hour: Int
        get() = value / 60

    val minute: Int
        get() = value % 60

    fun toLocalTime(): LocalTime = LocalTime.of(hour, minute)

    override fun compareTo(other: MinuteOfDay): Int = value.compareTo(other.value)

    companion object {
        fun of(hour: Int, minute: Int): MinuteOfDay {
            require(hour in 0..23 && minute in 0..59) { "invalid wall-clock time" }
            return MinuteOfDay(hour * 60 + minute)
        }

        fun fromLocalTime(time: LocalTime): MinuteOfDay = MinuteOfDay(time.hour * 60 + time.minute)
    }
}