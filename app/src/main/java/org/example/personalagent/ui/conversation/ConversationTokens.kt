package org.example.personalagent.ui.conversation

import androidx.compose.ui.unit.dp
import java.time.LocalDate

object ConversationTokens {
    val HorizontalPadding = 16.dp
    val AvatarSize = 28.dp
    val AvatarGap = 8.dp

    val HeaderLogoSize = 34.dp
    val ComposerMinHeight = 52.dp
    val SendButtonSize = 44.dp
    val UserMessageMaxWidth = 300.dp
    val AssistantMessageMaxWidth = 320.dp
}

internal fun weekdayShort(date: LocalDate): String = when (date.dayOfWeek.value) {
    1 -> "周一"
    2 -> "周二"
    3 -> "周三"
    4 -> "周四"
    5 -> "周五"
    6 -> "周六"
    else -> "周日"
}