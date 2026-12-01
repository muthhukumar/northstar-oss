package com.muthukumar.northstar.nlp

import com.muthukumar.northstar.model.Frequency
import com.muthukumar.northstar.model.MonthDay
import com.muthukumar.northstar.model.Recurrence
import com.muthukumar.northstar.model.RepeatMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.temporal.TemporalAdjusters

enum class TokenKind { Date, Time, Start, Deadline, Repeat, Priority, Destination, Tag }

/** A recognised span of the input, for live highlighting. [end] is exclusive. */
data class Token(val start: Int, val end: Int, val kind: TokenKind, val text: String)

data class Parsed(
    val title: String,
    val due: LocalDate? = null,
    val dueTime: LocalTime? = null,
    val start: LocalDate? = null,
    val deadline: LocalDate? = null,
    val evening: Boolean = false,
    val someday: Boolean = false,
    val priority: Int? = null,
    val recurrence: Recurrence? = null,
    /** Name after `#` that matched a project or area (as typed, resolved by the caller). */
    val destination: String? = null,
    val tags: List<String> = emptyList(),
    val tokens: List<Token> = emptyList(),
)

/**
 * Quick Add language, e.g. `Pay rent every 1st at 9am #home !p1`.
 *
 * - Dates: today, tonight, tomorrow, this weekend, next week, someday, mon…sun / next fri, in 3 days,
 *   12 nov / nov 12 / 12/11 (day first).
 * - Time: at 9am, 9:30pm, 18:00, noon.  · Start: `start fri`.  · Deadline: `by fri`.
 * - Repeat: every day | weekday | week | month | year | mon[, thu] | 2 weeks | 1st | last day, plus `after done`.
 * - Priority: !p1…!p4 or !1…!4.  · `#name`: project/area if [isDestination] says so, else a tag.  · `@tag`.
 *
 * Words are only consumed when they parse; anything else stays in the title. Pure and deterministic:
 * [today] is passed in.
 */
class QuickAddParser(
    private val today: LocalDate,
    private val isDestination: (String) -> Boolean = { false },
) {
    private val weekdays = mapOf(
        "mon" to DayOfWeek.MONDAY, "monday" to DayOfWeek.MONDAY, "tue" to DayOfWeek.TUESDAY, "tues" to DayOfWeek.TUESDAY, "tuesday" to DayOfWeek.TUESDAY,
        "wed" to DayOfWeek.WEDNESDAY, "wednesday" to DayOfWeek.WEDNESDAY, "thu" to DayOfWeek.THURSDAY, "thur" to DayOfWeek.THURSDAY, "thurs" to DayOfWeek.THURSDAY,
        "thursday" to DayOfWeek.THURSDAY, "fri" to DayOfWeek.FRIDAY, "friday" to DayOfWeek.FRIDAY, "sat" to DayOfWeek.SATURDAY, "saturday" to DayOfWeek.SATURDAY,
        "sun" to DayOfWeek.SUNDAY, "sunday" to DayOfWeek.SUNDAY,
    )
    private val months = Month.entries.flatMap { m ->
        val full = m.name.lowercase()
        listOf(full to m, full.take(3) to m) + if (full == "september") listOf("sept" to m) else emptyList()
    }.toMap()

    private val wd = weekdays.keys.sortedByDescending { it.length }.joinToString("|")
    private val mo = months.keys.sortedByDescending { it.length }.joinToString("|")
    private val dateExpr = """today|tonight|tomorrow|tmrw|tmr|this\s+weekend|next\s+week|next\s+month|(?:next\s+)?(?:$wd)|in\s+\d{1,3}\s+(?:days?|weeks?|months?)|\d{1,2}(?:st|nd|rd|th)?\s+(?:$mo)(?:\s+\d{4})?|(?:$mo)\s+\d{1,2}(?:st|nd|rd|th)?(?:\s+\d{4})?|\d{1,2}/\d{1,2}(?:/\d{2,4})?"""
    private val timeExpr = """(?:at\s+)?(?:noon|midnight|\d{1,2}(?::\d{2})?\s*(?:am|pm)|\d{1,2}:\d{2})"""
    private val ordinal = """\d{1,2}(?:st|nd|rd|th)"""
    private val repeatExpr = """every\s+(?:other\s+)?(?:day|weekday|weekend|week|month|year|\d{1,3}\s+(?:days?|weeks?|months?|years?)|(?:$wd)(?:\s*(?:,|and|&)\s*(?:$wd))*|$ordinal(?:\s+of\s+the\s+month)?|last\s+day(?:\s+of\s+the\s+month)?)(?:\s+after\s+(?:done|completion|completed))?"""

    private data class Rule(val kind: TokenKind, val regex: Regex)

    private fun rx(s: String) = Regex("""(?<![\w#@!])(?:$s)(?![\w])""", RegexOption.IGNORE_CASE)

    // Order matters: longer constructs first so "start fri" isn't read as a plain date.
    private val rules = listOf(
        Rule(TokenKind.Repeat, rx(repeatExpr)),
        Rule(TokenKind.Start, rx("""(?:start|starts|starting|from)\s+(?:$dateExpr)""")),
        Rule(TokenKind.Deadline, rx("""(?:by|deadline)\s+(?:$dateExpr)""")),
        Rule(TokenKind.Date, rx("""(?:on\s+)?(?:$dateExpr|someday|this\s+evening)""")),
        Rule(TokenKind.Time, rx(timeExpr)),
        Rule(TokenKind.Priority, Regex("""(?<!\S)!(?:p)?([1-4])(?!\S)""", RegexOption.IGNORE_CASE)),
        Rule(TokenKind.Destination, Regex("""(?<!\S)#([\p{L}\p{N}_\-]+)""")),
        Rule(TokenKind.Tag, Regex("""(?<!\S)@([\p{L}\p{N}_\-]+)""")),
    )

    fun parse(input: String): Parsed {
        val taken = BooleanArray(input.length)
        val tokens = mutableListOf<Token>()
        for (rule in rules) {
            for (m in rule.regex.findAll(input)) {
                if ((m.range.first..m.range.last).any { taken[it] }) continue
                // A bare weekday/month word in the title ("Call Sun Life") is a judgment call; we accept it,
                // and the highlight lets you see and fix it.
                val kind = if (rule.kind == TokenKind.Destination && !isDestination(m.groupValues[1])) TokenKind.Tag else rule.kind
                // Only one of each single-valued kind; later duplicates stay in the title.
                if (kind != TokenKind.Tag && tokens.any { it.kind == kind }) continue
                if (kind == TokenKind.Date && !validDate(m.value)) continue
                tokens += Token(m.range.first, m.range.last + 1, kind, m.value)
                for (i in m.range) taken[i] = true
            }
        }
        tokens.sortBy { it.start }

        var due: LocalDate? = null
        var time: LocalTime? = null
        var start: LocalDate? = null
        var deadline: LocalDate? = null
        var evening = false
        var someday = false
        var priority: Int? = null
        var rec: Recurrence? = null
        var destination: String? = null
        val tags = mutableListOf<String>()
        for (t in tokens) {
            val v = t.text.lowercase().replace(Regex("""\s+"""), " ").trim()
            when (t.kind) {
                TokenKind.Date -> {
                    val d = v.removePrefix("on ")
                    when (d) {
                        "someday" -> someday = true
                        "tonight", "this evening" -> { due = today; evening = true }
                        else -> due = date(d)
                    }
                }
                TokenKind.Time -> time = time(v.removePrefix("at ").replace(" ", ""))
                TokenKind.Start -> start = date(v.substringAfter(' '))
                TokenKind.Deadline -> deadline = date(v.substringAfter(' '))
                TokenKind.Repeat -> rec = repeat(v)
                TokenKind.Priority -> priority = v.filter(Char::isDigit).toInt()
                TokenKind.Destination -> destination = t.text.drop(1)
                TokenKind.Tag -> t.text.drop(1).let { if (it !in tags) tags += it }
            }
        }
        // A repeat with no explicit date starts at its first occurrence on or after today.
        if (rec != null && due == null) due = firstOccurrence(rec)
        // A bare time means today (or tomorrow if it has passed is decided by the UI; we keep today).
        if (time != null && due == null && !someday) due = today
        if (time != null && time >= LocalTime.of(18, 0) && due == today) evening = true

        val title = buildString {
            var last = 0
            for (t in tokens) { append(input, last, t.start); append(' '); last = t.end }
            append(input.substring(last))
        }.replace(Regex("""\s+"""), " ").trim()

        return Parsed(title, due, time, start, deadline, evening, someday, priority, rec, destination, tags, tokens)
    }

    // ------------------------------------------------------------ dates

    private fun validDate(raw: String): Boolean = runCatching {
        val d = raw.lowercase().replace(Regex("""\s+"""), " ").trim().removePrefix("on ")
        d in setOf("someday", "tonight", "this evening") || date(d) != null
    }.getOrDefault(false)

    fun date(s: String): LocalDate? {
        val d = s.trim().lowercase().replace(Regex("""\s+"""), " ")
        when (d) {
            "today", "tonight" -> return today
            "tomorrow", "tmr", "tmrw" -> return today.plusDays(1)
            "this weekend" -> return if (today.dayOfWeek == DayOfWeek.SATURDAY || today.dayOfWeek == DayOfWeek.SUNDAY) today else today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
            "next week" -> return today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
            "next month" -> return today.plusMonths(1).withDayOfMonth(1)
        }
        Regex("""in (\d+) (day|week|month)s?""").matchEntire(d)?.let { m ->
            val n = m.groupValues[1].toLong()
            return when (m.groupValues[2]) { "day" -> today.plusDays(n); "week" -> today.plusWeeks(n); else -> today.plusMonths(n) }
        }
        Regex("""(next )?(\w+)""").matchEntire(d)?.let { m ->
            val w = weekdays[m.groupValues[2]] ?: return@let
            // "fri" = the next Friday after today; "next fri" = Friday of next week (weeks start Monday).
            return if (m.groupValues[1].isEmpty()) today.with(TemporalAdjusters.next(w))
            else today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).with(TemporalAdjusters.nextOrSame(w))
        }
        Regex("""(\d{1,2})(?:st|nd|rd|th)? (\w+)(?: (\d{4}))?""").matchEntire(d)?.let { m ->
            val month = months[m.groupValues[2]] ?: return@let
            return dayMonth(m.groupValues[1].toInt(), month, m.groupValues[3].toIntOrNull())
        }
        Regex("""(\w+) (\d{1,2})(?:st|nd|rd|th)?(?: (\d{4}))?""").matchEntire(d)?.let { m ->
            val month = months[m.groupValues[1]] ?: return@let
            return dayMonth(m.groupValues[2].toInt(), month, m.groupValues[3].toIntOrNull())
        }
        Regex("""(\d{1,2})/(\d{1,2})(?:/(\d{2,4}))?""").matchEntire(d)?.let { m ->
            val month = m.groupValues[2].toInt().takeIf { it in 1..12 } ?: return null
            val year = m.groupValues[3].toIntOrNull()?.let { if (it < 100) 2000 + it else it }
            return dayMonth(m.groupValues[1].toInt(), Month.of(month), year)
        }
        return null
    }

    /** Day + month without a year → the next such date on or after today. */
    private fun dayMonth(day: Int, month: Month, year: Int?): LocalDate? {
        val y = year ?: today.year
        val candidate = runCatching { LocalDate.of(y, month, day) }.getOrNull() ?: return null
        return if (year == null && candidate.isBefore(today)) candidate.plusYears(1) else candidate
    }

    private fun time(s: String): LocalTime? {
        if (s == "noon") return LocalTime.NOON
        if (s == "midnight") return LocalTime.MIDNIGHT
        val m = Regex("""(\d{1,2})(?::(\d{2}))?(am|pm)?""").matchEntire(s) ?: return null
        var h = m.groupValues[1].toInt()
        val min = m.groupValues[2].ifEmpty { "0" }.toInt()
        when (m.groupValues[3]) { "am" -> if (h == 12) h = 0; "pm" -> if (h < 12) h += 12 }
        return if (h in 0..23 && min in 0..59) LocalTime.of(h, min) else null
    }

    // ------------------------------------------------------------ recurrence

    private fun repeat(v: String): Recurrence? {
        val after = Regex(""" after (done|completion|completed)$""").containsMatchIn(v)
        val mode = if (after) RepeatMode.AfterCompletion else RepeatMode.Schedule
        var body = v.removePrefix("every ").replace(Regex(""" after (done|completion|completed)$"""), "")
        var interval = 1
        if (body.startsWith("other ")) { interval = 2; body = body.removePrefix("other ") }
        Regex("""(\d+) (day|week|month|year)s?""").matchEntire(body)?.let { m ->
            interval = m.groupValues[1].toInt().coerceAtLeast(1)
            body = m.groupValues[2]
        }
        return when {
            body == "day" -> Recurrence(Frequency.Daily, interval, mode)
            body == "weekday" -> Recurrence(Frequency.Daily, 1, mode, weekdays = WORKDAYS)
            body == "weekend" -> Recurrence(Frequency.Weekly, 1, mode, weekdays = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))
            body == "week" -> Recurrence(Frequency.Weekly, interval, mode)
            body == "month" -> Recurrence(Frequency.Monthly, interval, mode)
            body == "year" -> Recurrence(Frequency.Yearly, interval, mode)
            body.startsWith("last day") -> Recurrence(Frequency.Monthly, 1, mode, monthDay = MonthDay.Day(-1))
            Regex("""^\d""").containsMatchIn(body) -> Recurrence(Frequency.Monthly, 1, mode, monthDay = MonthDay.Day(body.takeWhile(Char::isDigit).toInt().coerceIn(1, 31)))
            else -> {
                val days = body.split(Regex("""\s*(?:,|and|&)\s*|\s+""")).mapNotNull { weekdays[it] }.toSet()
                if (days.isEmpty()) null else Recurrence(Frequency.Weekly, interval, mode, weekdays = days)
            }
        }
    }

    private fun firstOccurrence(r: Recurrence): LocalDate = when {
        r.weekdays.isNotEmpty() -> generateSequence(today) { it.plusDays(1) }.first { it.dayOfWeek in r.weekdays }
        r.frequency == Frequency.Monthly && r.monthDay is MonthDay.Day -> {
            val day = (r.monthDay as MonthDay.Day).day
            fun inMonth(m: java.time.YearMonth) = if (day == -1) m.atEndOfMonth() else m.atDay(minOf(day, m.lengthOfMonth()))
            val ym = java.time.YearMonth.from(today)
            inMonth(ym).let { if (it.isBefore(today)) inMonth(ym.plusMonths(1)) else it }
        }
        else -> today
    }

    companion object {
        val WORKDAYS = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
    }
}
