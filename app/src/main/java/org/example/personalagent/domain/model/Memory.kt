package org.example.personalagent.domain.model

import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import java.time.DateTimeException
import java.time.MonthDay

data class Memory(
    val id: String,
    val category: MemoryCategory,
    val title: String? = null,
    val content: String,
    val anniversaryDate: EntryDate? = null,
    val anniversaryMonthDay: Int? = null,
    val createdAt: AbsoluteInstant,
    val updatedAt: AbsoluteInstant
) {
    init {
        require(id.isNotBlank()) { "memory id must not be blank" }
        require(content.isNotBlank()) { "memory content must not be blank" }
        require(!(anniversaryDate != null && anniversaryMonthDay != null)) {
            "anniversary date must use a single representation"
        }
        require(category == MemoryCategory.ANNIVERSARY || (anniversaryDate == null && anniversaryMonthDay == null)) {
            "anniversary fields are only valid for anniversary memories"
        }
        if (anniversaryMonthDay != null) {
            require(isValidMonthDay(anniversaryMonthDay)) { "invalid anniversary month-day" }
        }
        val anniversary = anniversaryDate
        if (anniversary != null) {
            require(runCatching { anniversary.localDate }.isSuccess) {
                "invalid anniversary date"
            }
        }
    }
}

private fun isValidMonthDay(value: Int): Boolean {
    val month = value / 100
    val day = value % 100
    return try {
        MonthDay.of(month, day)
        true
    } catch (e: DateTimeException) {
        false
    }
}