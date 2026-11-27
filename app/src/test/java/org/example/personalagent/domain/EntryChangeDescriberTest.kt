package org.example.personalagent.domain

import org.example.personalagent.domain.audit.EntryChangeDescriber
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.example.personalagent.domain.model.time.RemindBefore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryChangeDescriberTest {
    private val base = Entry(
        id = "e1",
        category = EntryCategory.SCHEDULE,
        title = "会议",
        date = EntryDate.of(2026, 11, 21),
        startTime = MinuteOfDay.of(10, 0),
        endTime = MinuteOfDay.of(11, 0),
        location = "A",
        reminderEnabled = true,
        remindBefore = RemindBefore(30),
        createdAt = AbsoluteInstant(1),
        updatedAt = AbsoluteInstant(2)
    )

    @Test
    fun createSummaryContainsTitle() {
        assertEquals("创建条目：会议", EntryChangeDescriber.createSummary(base))
    }

    @Test
    fun updateDiffContainsOnlyChangedFields() {
        val updated = base.copy(
            title = "周会",
            startTime = MinuteOfDay.of(16, 0),
            endTime = MinuteOfDay.of(17, 0),
            updatedAt = AbsoluteInstant(3)
        )
        val diff = EntryChangeDescriber.updateDiff(base, updated)
        assertTrue(diff != null)
        val text = diff!!
        assertTrue(text.contains("标题: 会议 -> 周会"))
        assertTrue(text.contains("开始: 10:00 -> 16:00"))
        assertTrue(text.contains("结束: 11:00 -> 17:00"))
        assertTrue(!text.contains("地点"))
    }

    @Test
    fun noAttributeChangeProducesNoDiff() {
        assertNull(
            EntryChangeDescriber.updateDiff(base, base.copy(updatedAt = AbsoluteInstant(9)))
        )
    }
}