package com.muthukumar.northstar.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Short, human date labels used on rows and chips. English for now (Geist covers Latin/Cyrillic). */
object DateLabels {
    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    private val time = DateTimeFormatter.ofPattern("H:mm", Locale.ENGLISH)

    fun weekday(d: DayOfWeek, long: Boolean = false) = d.getDisplayName(if (long) TextStyle.FULL else TextStyle.SHORT, Locale.ENGLISH)

    /** "Today", "Tomorrow", "Yesterday", "Fri" (within the week), "12 Nov", "12 Nov 2027". */
    fun relative(date: LocalDate, today: LocalDate): String {
        val diff = daysUntil(today, date)
        return when {
            diff == 0L -> "Today"
            diff == 1L -> "Tomorrow"
            diff == -1L -> "Yesterday"
            diff in 2..6 -> weekday(date.dayOfWeek)
            date.year == today.year -> date.format(dayMonth)
            else -> date.format(dayMonthYear)
        }
    }

    /** For "From earlier": "2 days ago", "Last Fri", "3 Nov". */
    fun overdue(date: LocalDate, today: LocalDate): String {
        val diff = -daysUntil(today, date)
        return when {
            diff == 1L -> "Yesterday"
            diff in 2..6 -> "$diff days ago"
            else -> relative(date, today)
        }
    }

    /** Deadline countdown chip: "in 3 days", "tomorrow", "today", "2 days late". */
    fun deadline(date: LocalDate, today: LocalDate): String {
        val diff = daysUntil(today, date)
        return when {
            diff == 0L -> "due today"
            diff == 1L -> "tomorrow"
            diff > 1 -> "in $diff days"
            diff == -1L -> "1 day late"
            else -> "${-diff} days late"
        }
    }

    fun time(t: LocalTime): String = t.format(time)

    /** Upcoming day header: "Tomorrow", "Mon 17", and full "Monday, 17 November" for the accessibility label. */
    fun dayHeader(date: LocalDate, today: LocalDate): String = when (daysUntil(today, date)) {
        1L -> "Tomorrow"
        else -> weekday(date.dayOfWeek) + " " + date.dayOfMonth
    }

    fun longDate(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH))
    fun monthName(m: java.time.YearMonth, today: LocalDate): String =
        m.format(DateTimeFormatter.ofPattern(if (m.year == today.year) "MMMM" else "MMMM yyyy", Locale.ENGLISH))
    fun weekRange(start: LocalDate): String = start.format(dayMonth) + " – " + start.plusDays(6).format(dayMonth)
}
