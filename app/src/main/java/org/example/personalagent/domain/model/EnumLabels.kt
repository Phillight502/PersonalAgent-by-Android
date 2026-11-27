package org.example.personalagent.domain.model

import org.example.personalagent.domain.model.time.MinuteOfDay

fun EntryCategory.label(): String = when (this) {
    EntryCategory.SCHEDULE -> "日程"
    EntryCategory.TODO -> "待办"
    EntryCategory.PLAN -> "计划"
    EntryCategory.WISH -> "心愿"
}

fun EntryCategory.definition(): String = when (this) {
    EntryCategory.SCHEDULE -> "有确定日期与开始时刻，占用时段，可参与冲突与提醒。"
    EntryCategory.TODO -> "有截止日期或时刻，不占用时段。"
    EntryCategory.PLAN -> "中长期打算，时间可粗可无。"
    EntryCategory.WISH -> "想做但无明确时间，不提醒。"
}

fun EntryStatus.label(): String = when (this) {
    EntryStatus.ACTIVE -> "有效"
    EntryStatus.COMPLETED -> "已完成"
    EntryStatus.CANCELLED -> "已取消"
}

fun EntryPriority.label(): String = when (this) {
    EntryPriority.LOW -> "低"
    EntryPriority.NORMAL -> "普通"
    EntryPriority.HIGH -> "高"
}

fun EntryScope.label(): String = when (this) {
    EntryScope.WORK -> "工作"
    EntryScope.PERSONAL -> "私人"
}

fun RepeatRule.label(): String = when (this) {
    RepeatRule.NONE -> "不重复"
    RepeatRule.DAILY -> "每天"
    RepeatRule.WEEKLY -> "每周"
    RepeatRule.MONTHLY -> "每月"
    RepeatRule.YEARLY -> "每年"
}

fun MemoryCategory.label(): String = when (this) {
    MemoryCategory.PROFILE -> "个人画像"
    MemoryCategory.CONTACT -> "人脉"
    MemoryCategory.ANNIVERSARY -> "纪念日"
    MemoryCategory.NOTE -> "自由笔记"
}

fun MinuteOfDay.display(): String =
    "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"