package org.example.personalagent.domain.model

data class CategorySuggestion(
    val targets: List<EntryCategory>,
    val message: String
)

object CategorySuggestionRules {
    fun suggest(
        category: EntryCategory,
        hasDate: Boolean,
        allDay: Boolean,
        startMinute: Int,
        endMinute: Int
    ): CategorySuggestion? {
        if (!hasDate && (category == EntryCategory.SCHEDULE || category == EntryCategory.TODO)) {
            val message = if (category == EntryCategory.TODO) {
                "未设置日期：待办将默认今天；若只是想法，可改为计划或心愿。"
            } else {
                "日程没有日期；若只是想法，可改为计划或心愿。"
            }
            return CategorySuggestion(
                targets = listOf(EntryCategory.PLAN, EntryCategory.WISH),
                message = message
            )
        }
        if (category == EntryCategory.SCHEDULE && !allDay && startMinute < 0) {
            return CategorySuggestion(
                targets = listOf(EntryCategory.TODO),
                message = "日程没有开始时刻，更像待办（不占用时段）。"
            )
        }
        if (category == EntryCategory.TODO && startMinute >= 0 && endMinute >= 0) {
            return CategorySuggestion(
                targets = listOf(EntryCategory.SCHEDULE),
                message = "待办填写了开始与结束时刻，更像日程（会占用时段）。"
            )
        }
        return null
    }
}