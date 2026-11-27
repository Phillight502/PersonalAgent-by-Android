package org.example.personalagent.domain

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.example.personalagent.domain.review.ReviewEngine
import org.example.personalagent.domain.review.ReviewProblemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ReviewEngineTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val date = LocalDate.of(2026, 11, 23)
    private val now = AbsoluteInstant.of(LocalDateTime.of(2026, 11, 22, 20, 0), zone)

    private fun entry(
        id: String,
        start: Int,
        end: Int?,
        location: String? = null
    ) = Entry(
        id = id,
        category = EntryCategory.SCHEDULE,
        title = id,
        date = EntryDate.of(date),
        startTime = MinuteOfDay(start),
        endTime = end?.let { MinuteOfDay(it) },
        location = location,
        createdAt = AbsoluteInstant(0),
        updatedAt = AbsoluteInstant(0)
    )

    @Test
    fun singleNormalMeetingIsReasonable() {
        val result = ReviewEngine.review(
            EntryDate.of(date),
            listOf(entry("meeting", 10 * 60, 11 * 60)),
            30,
            now,
            zone
        )
        assertTrue(result.isReasonable)
        assertEquals("安排合理", result.summary)
    }

    @Test
    fun hardConflictProducesExecutableSuggestion() {
        val result = ReviewEngine.review(
            EntryDate.of(date),
            listOf(
                entry("a", 10 * 60, 11 * 60),
                entry("b", 10 * 60 + 30, 11 * 60 + 30)
            ),
            0,
            now,
            zone
        )
        val problem = result.problems.first { it.type == ReviewProblemType.HARD_CONFLICT }
        assertNotNull(problem.suggestionSlot)
        assertFalse(result.isReasonable)
    }

    @Test
    fun fourEntriesAreOverDense() {
        val result = ReviewEngine.review(
            EntryDate.of(date),
            listOf(
                entry("a", 9 * 60, 9 * 60 + 30),
                entry("b", 10 * 60, 10 * 60 + 30),
                entry("c", 14 * 60, 14 * 60 + 30),
                entry("d", 15 * 60, 15 * 60 + 30)
            ),
            0,
            now,
            zone
        )
        assertTrue(result.problems.any { it.type == ReviewProblemType.OVER_DENSE })
    }

    @Test
    fun moreThanSixHoursIsOverDense() {
        val result = ReviewEngine.review(
            EntryDate.of(date),
            listOf(
                entry("a", 9 * 60, 11 * 60),
                entry("b", 11 * 60 + 30, 14 * 60),
                entry("c", 14 * 60 + 30, 17 * 60)
            ),
            0,
            now,
            zone
        )
        assertTrue(result.problems.any { it.type == ReviewProblemType.OVER_DENSE })
    }

    @Test
    fun lunchOccupiedIsFlagged() {
        val result = ReviewEngine.review(
            EntryDate.of(date),
            listOf(entry("lunch-meeting", 12 * 60 + 30, 13 * 60 + 30)),
            0,
            now,
            zone
        )
        assertTrue(result.problems.any { it.type == ReviewProblemType.LUNCH_OCCUPIED })
    }

    @Test
    fun crossLocationWithShortGapIsFlagged() {
        val result = ReviewEngine.review(
            EntryDate.of(date),
            listOf(
                entry("a", 10 * 60, 11 * 60, location = "公司"),
                entry("b", 11 * 60 + 10, 12 * 60, location = "客户处")
            ),
            0,
            now,
            zone
        )
        assertTrue(result.problems.any { it.type == ReviewProblemType.CROSS_LOCATION })
    }

    @Test
    fun boundaryTimesAreFlagged() {
        val early = ReviewEngine.review(
            EntryDate.of(date),
            listOf(entry("early", 8 * 60, 9 * 60)),
            0,
            now,
            zone
        )
        assertTrue(early.problems.any { it.type == ReviewProblemType.BOUNDARY })
        val late = ReviewEngine.review(
            EntryDate.of(date),
            listOf(entry("late", 17 * 60, 19 * 60)),
            0,
            now,
            zone
        )
        assertTrue(late.problems.any { it.type == ReviewProblemType.BOUNDARY })
    }

    @Test
    fun touchingWithBufferProducesSoftWarning() {
        val result = ReviewEngine.review(
            EntryDate.of(date),
            listOf(
                entry("a", 10 * 60, 11 * 60),
                entry("b", 11 * 60, 12 * 60)
            ),
            30,
            now,
            zone
        )
        assertTrue(result.problems.any { it.type == ReviewProblemType.SOFT_WARNING })
    }
}