package org.example.personalagent.domain.time

import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

sealed interface TimeParseResult {
    data class Parsed(
        val date: LocalDate?,
        val start: LocalTime?,
        val end: LocalTime?,
        val isPast: Boolean
    ) : TimeParseResult

    data class Clarify(
        val reason: ClarifyReason,
        val message: String
    ) : TimeParseResult

    data object Unrecognized : TimeParseResult
}

enum class ClarifyReason {
    INVALID_DATE,
    CHINESE_NUMERAL_TIME,
    RELATIVE_WEEK_MONTH,
    INVALID_TIME,
    MISSING_CLOCK
}

object TimeParser {
    private val fullDateSeparated = Regex("""(\d{4})\s*[-/.]\s*(\d{1,2})\s*[-/.]\s*(\d{1,2})""")
    private val fullDateChinese = Regex("""(\d{4})\s*年\s*(\d{1,2})\s*月\s*(\d{1,2})\s*日""")
    private val monthDayChinese = Regex("""(\d{1,2})\s*月\s*(\d{1,2})\s*日""")
    private val monthDaySlash = Regex("""(?<!\d)(\d{1,2})\s*/\s*(\d{1,2})(?!\d)""")
    private val relativeWeek = Regex("""下周|下个星期|下个月|这周末|本周|这个星期|下下""")
    private val chineseNumerals = "零一二三四五六七八九十两"
    private val chineseTime = Regex("""[$chineseNumerals]+点""")
    private val periodWords = "凌晨|早上|上午|中午|下午|傍晚|晚上"
    private val chineseClock = Regex(
        """($periodWords)\s*([零一二三四五六七八九十两]{1,3})\s*点\s*(半|\d{1,2})?"""
    )
    private val chineseDigits = mapOf(
        '零' to 0,
        '一' to 1,
        '二' to 2,
        '两' to 2,
        '三' to 3,
        '四' to 4,
        '五' to 5,
        '六' to 6,
        '七' to 7,
        '八' to 8,
        '九' to 9
    )
    private val time = Regex(
        """(凌晨|早上|上午|中午|下午|傍晚|晚上)?\s*(\d{1,2})\s*(?::\s*(\d{2})|点\s*(半|\d{1,2})?)"""
    )
    private val range = Regex("""[-–~至到]|开始|结束""")
    private val relativeDays = linkedMapOf(
        "大后天" to 3L,
        "后天" to 2L,
        "明天" to 1L,
        "明日" to 1L,
        "今天" to 0L,
        "今日" to 0L
    )
    private val relativeDuration = Regex(
        """(?:过)?\s*(半|\d{1,3}(?:\.\d{1,2})?|[零一二两三四五六七八九十]{1,3})\s*个?\s*(半)?\s*(小时|钟头|分钟)\s*(?:之?后|以后|后)"""
    )


    fun parse(input: String, now: LocalDateTime): TimeParseResult {
        val text = normalize(input.trim())
        if (text.isEmpty()) return TimeParseResult.Unrecognized
        parseRelativeDuration(text, now)?.let { return it }

        val dateResult = parseDate(text, now.toLocalDate())
        if (dateResult is DateResult.Invalid) {
            return clarify(ClarifyReason.INVALID_DATE, "日期不存在，需要澄清具体日期。")
        }
        val absoluteDate = (dateResult as? DateResult.Found)?.date
        if (absoluteDate == null && relativeWeek.containsMatchIn(text)) {
            return clarify(ClarifyReason.RELATIVE_WEEK_MONTH, "相对周/月的说法需要给出明确日期。")
        }
        if (chineseTime.containsMatchIn(text)) {
            return clarify(ClarifyReason.CHINESE_NUMERAL_TIME, "中文数字时刻需要明确是几点。")
        }

        val date = absoluteDate ?: parseRelativeDay(text, now.toLocalDate())
        val tokens = parseTimes(text)
        if (tokens.invalid) {
            return clarify(ClarifyReason.INVALID_TIME, "时刻超出合法范围，需要澄清。")
        }

        val startToken = tokens.values.firstOrNull()
        val endToken = if (tokens.values.size >= 2 && range.containsMatchIn(text)) {
            tokens.values[1]
        } else {
            null
        }
        val start = startToken?.let { adjust(it) }
        val end = endToken?.let {
            adjust(if (it.period == null) it.copy(period = startToken?.period) else it)
        }
        val resolvedDate = when {
            date == null -> null
            start != null && start.dayOffset > 0 -> date.plusDays(start.dayOffset)
            else -> date
        }
        if (resolvedDate == null && start == null) {
            if (Regex(periodWords).containsMatchIn(text)) {
                return clarify(ClarifyReason.MISSING_CLOCK, "缺少具体时刻。")
            }
            return TimeParseResult.Unrecognized
        }

        val effectiveDate = resolvedDate ?: if (start != null) now.toLocalDate() else null
        val isPast = when {
            effectiveDate != null && start != null ->
                !LocalDateTime.of(
                    effectiveDate,
                    LocalTime.of(start.hour, start.minute)
                ).isAfter(now)
            effectiveDate != null -> effectiveDate.isBefore(now.toLocalDate())
            else -> false
        }

        return TimeParseResult.Parsed(
            date = resolvedDate,
            start = start?.let { LocalTime.of(it.hour, it.minute) },
            end = end?.let { LocalTime.of(it.hour, it.minute) },
            isPast = isPast
        )
    }

    private fun parseRelativeDuration(
        text: String,
        now: LocalDateTime
    ): TimeParseResult.Parsed? {
        val match = relativeDuration.find(text) ?: return null
        val amount = match.groupValues[1]
        val half = match.groupValues[2] == "半"
        val unit = match.groupValues[3]
        val base: Double = when {
            amount == "半" -> 0.5
            else -> amount.toDoubleOrNull() ?: chineseHour(amount)?.toDouble() ?: return null
        }
        val unitMinutes = if (unit == "分钟") 1.0 else 60.0
        var total = base * unitMinutes
        if (half) total += 30
        if (total <= 0) return null
        val target = now.plusMinutes(total.toLong()).withSecond(0).withNano(0)
        return TimeParseResult.Parsed(
            date = target.toLocalDate(),
            start = target.toLocalTime(),
            end = null,
            isPast = false
        )
    }

    private fun parseDate(text: String, today: LocalDate): DateResult {
        fullDateSeparated.find(text)?.let { match ->
            return validateDate(match.groupValues[1].toInt(), match.groupValues[2].toInt(), match.groupValues[3].toInt())
        }
        fullDateChinese.find(text)?.let { match ->
            return validateDate(match.groupValues[1].toInt(), match.groupValues[2].toInt(), match.groupValues[3].toInt())
        }
        monthDayChinese.find(text)?.let { match ->
            return validateDate(today.year, match.groupValues[1].toInt(), match.groupValues[2].toInt())
        }
        monthDaySlash.find(text)?.let { match ->
            return validateDate(today.year, match.groupValues[1].toInt(), match.groupValues[2].toInt())
        }
        return DateResult.None
    }

    private fun validateDate(year: Int, month: Int, day: Int): DateResult =
        try {
            DateResult.Found(LocalDate.of(year, month, day))
        } catch (e: DateTimeException) {
            DateResult.Invalid
        }

    private fun normalize(input: String): String {
        val expanded = input
            .replace("今晚", "今天晚上")
            .replace("明晚", "明天晚上")
            .replace("今早", "今天早上")
            .replace("明早", "明天早上")
        return chineseClock.replace(expanded) { match ->
            val hour = chineseHour(match.groupValues[2]) ?: return@replace match.value
            val minute = match.groupValues[3]
            val suffix = when {
                minute == "半" -> "点半"
                minute.isNotEmpty() -> "点$minute"
                else -> "点"
            }
            "${match.groupValues[1]}$hour$suffix"
        }
    }

    private fun chineseHour(raw: String): Int? {
        if (raw.isEmpty()) return null
        if (raw.length == 1) {
            return if (raw == "十") 10 else chineseDigits[raw[0]]
        }
        val tenIndex = raw.indexOf('十')
        if (tenIndex < 0) return null
        if (tenIndex == 0) {
            val rest = chineseDigits[raw[1]] ?: return null
            return 10 + rest
        }
        val tens = chineseDigits[raw[0]] ?: return null
        if (tenIndex == raw.length - 1) return tens * 10
        if (tenIndex != 1 || raw.length != 3) return null
        val ones = chineseDigits[raw[2]] ?: return null
        return tens * 10 + ones
    }

    private fun parseRelativeDay(text: String, today: LocalDate): LocalDate? =
        relativeDays.entries.firstOrNull { text.contains(it.key) }?.let { today.plusDays(it.value) }

    private fun parseTimes(text: String): TimeTokens {
        val tokens = mutableListOf<TimeToken>()
        for (match in time.findAll(text)) {
            val hour = match.groupValues[2].toIntOrNull() ?: return TimeTokens(tokens, true)
            val minute = when {
                match.groupValues[3].isNotEmpty() -> match.groupValues[3].toInt()
                match.groupValues[4] == "半" -> 30
                match.groupValues[4].isNotEmpty() -> match.groupValues[4].toInt()
                else -> 0
            }
            if (hour !in 0..23 || minute !in 0..59) {
                return TimeTokens(tokens, true)
            }
            tokens += TimeToken(
                period = match.groupValues[1].ifEmpty { null },
                hour = hour,
                minute = minute
            )
        }
        return TimeTokens(tokens, false)
    }

    private fun adjust(token: TimeToken): AdjustedTime = when (token.period) {
        "下午", "傍晚" -> if (token.hour < 12) {
            AdjustedTime(token.hour + 12, token.minute, 0)
        } else {
            AdjustedTime(token.hour, token.minute, 0)
        }
        "晚上" -> when {
            token.hour == 12 -> AdjustedTime(0, token.minute, 1)
            token.hour < 12 -> AdjustedTime(token.hour + 12, token.minute, 0)
            else -> AdjustedTime(token.hour, token.minute, 0)
        }
        "中午" -> if (token.hour < 11) {
            AdjustedTime(token.hour + 12, token.minute, 0)
        } else {
            AdjustedTime(token.hour, token.minute, 0)
        }
        else -> AdjustedTime(token.hour, token.minute, 0)
    }

    private fun clarify(reason: ClarifyReason, message: String): TimeParseResult =
        TimeParseResult.Clarify(reason, message)

    private sealed interface DateResult {
        data class Found(val date: LocalDate) : DateResult
        data object Invalid : DateResult
        data object None : DateResult
    }

    private data class TimeToken(
        val period: String?,
        val hour: Int,
        val minute: Int
    )

    private data class TimeTokens(
        val values: List<TimeToken>,
        val invalid: Boolean
    )

    private data class AdjustedTime(
        val hour: Int,
        val minute: Int,
        val dayOffset: Long
    )
}