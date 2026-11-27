package org.example.personalagent.domain

import org.example.personalagent.domain.model.CategorySuggestionRules
import org.example.personalagent.domain.model.EntryCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CategorySuggestionRulesTest {
    @Test
    fun scheduleWithoutDateSuggestsPlanOrWish() {
        val suggestion = CategorySuggestionRules.suggest(
            category = EntryCategory.SCHEDULE,
            hasDate = false,
            allDay = false,
            startMinute = -1,
            endMinute = -1
        )
        assertNotNull(suggestion)
        assertEquals(
            listOf(EntryCategory.PLAN, EntryCategory.WISH),
            suggestion!!.targets
        )
    }

    @Test
    fun scheduleDateOnlySuggestsTodo() {
        val suggestion = CategorySuggestionRules.suggest(
            category = EntryCategory.SCHEDULE,
            hasDate = true,
            allDay = false,
            startMinute = -1,
            endMinute = -1
        )
        assertNotNull(suggestion)
        assertEquals(listOf(EntryCategory.TODO), suggestion!!.targets)
    }

    @Test
    fun allDayScheduleDoesNotSuggestTodo() {
        assertNull(
            CategorySuggestionRules.suggest(
                category = EntryCategory.SCHEDULE,
                hasDate = true,
                allDay = true,
                startMinute = -1,
                endMinute = -1
            )
        )
    }

    @Test
    fun todoWithStartAndEndSuggestsSchedule() {
        val suggestion = CategorySuggestionRules.suggest(
            category = EntryCategory.TODO,
            hasDate = true,
            allDay = false,
            startMinute = 600,
            endMinute = 660
        )
        assertNotNull(suggestion)
        assertEquals(listOf(EntryCategory.SCHEDULE), suggestion!!.targets)
    }

    @Test
    fun todoWithDeadlineOnlyDoesNotSuggest() {
        assertNull(
            CategorySuggestionRules.suggest(
                category = EntryCategory.TODO,
                hasDate = true,
                allDay = false,
                startMinute = 600,
                endMinute = -1
            )
        )
    }

    @Test
    fun planAndWishWithoutDateDoNotSuggest() {
        assertNull(
            CategorySuggestionRules.suggest(
                category = EntryCategory.PLAN,
                hasDate = false,
                allDay = false,
                startMinute = -1,
                endMinute = -1
            )
        )
        assertNull(
            CategorySuggestionRules.suggest(
                category = EntryCategory.WISH,
                hasDate = false,
                allDay = false,
                startMinute = -1,
                endMinute = -1
            )
        )
    }
}