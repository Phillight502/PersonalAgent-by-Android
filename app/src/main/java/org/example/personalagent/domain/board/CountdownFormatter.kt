package org.example.personalagent.domain.board

object CountdownFormatter {
    fun format(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val remainder = safe % 60
        return when {
            hours > 0 -> "${hours}小时${minutes}分钟${remainder}秒"
            minutes > 0 -> "${minutes}分钟${remainder}秒"
            else -> "${remainder}秒"
        }
    }
}