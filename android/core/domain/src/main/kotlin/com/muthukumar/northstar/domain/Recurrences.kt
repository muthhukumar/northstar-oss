package com.muthukumar.northstar.domain

import com.muthukumar.northstar.model.Frequency
import com.muthukumar.northstar.model.MonthDay
import com.muthukumar.northstar.model.Recurrence
import com.muthukumar.northstar.model.RepeatEnd
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** The recurrence engine. Pure: given a rule and an anchor date, find the next occurrence. */
object Recurrences {

    /**
     * Next occurrence strictly after [anchor], or null when the rule has ended.
     * [Recurrence.occurrences] counts how many have already been completed/skipped (the
     * one at [anchor] included by the caller before asking).
     */
    fun next(rule: Recurrence, anchor: LocalDate): LocalDate? {
        val n = rule.interval.coerceAtLeast(1)
        val candidate = when (rule.frequency) {
            Frequency.Daily -> if (rule.weekdays.isNotEmpty()) nextWeekday(anchor, rule.weekdays) else anchor.plusDays(n.toLong())
            Frequency.Weekly -> nextWeekly(anchor, n, rule.weekdays)
            Frequency.Monthly -> nextMonthly(anchor, n, rule.monthDay)
            Frequency.Yearly -> anchor.plusYears(n.toLong()).let { if (anchor.dayOfMonth == 29 && anchor.monthValue == 2) it.with(TemporalAdjusters.lastDayOfMonth()) else it }
        }
        return when (val end = rule.end) {
            RepeatEnd.Never -> candidate
            is RepeatEnd.OnDate -> candidate.takeIf { !it.isAfter(end.date) }
            is RepeatEnd.AfterCount -> candidate.takeIf { rule.occurrences + 1 < end.count }
        }
    }

    /**
     * Where the next occurrence goes after completing one.
     * Schedule mode: from the occurrence's due date. If that is in the past, keep stepping until it is
     * today or later (completing a week-old daily task shouldn't create six more overdue copies).
     * After-completion mode: from the completion day.
     */
    fun afterComplete(rule: Recurrence, due: LocalDate?, completedOn: LocalDate): LocalDate? {
        if (rule.mode == com.muthukumar.northstar.model.RepeatMode.AfterCompletion || due == null) return next(rule, completedOn)
        var r = rule
        var d = next(r, due) ?: return null
        var guard = 0
        while (d.isBefore(completedOn) && guard++ < 5000) {
            r = r.copy(occurrences = r.occurrences + 1)
            d = next(r, d) ?: return null
        }
        return d
    }

    private fun nextWeekday(anchor: LocalDate, days: Set<DayOfWeek>): LocalDate {
        var d = anchor.plusDays(1)
        while (d.dayOfWeek !in days) d = d.plusDays(1)
        return d
    }

    private fun nextWeekly(anchor: LocalDate, n: Int, days: Set<DayOfWeek>): LocalDate {
        if (days.isEmpty()) return anchor.plusWeeks(n.toLong())
        // Later day in the same week?
        val sorted = days.sortedBy { it.value }
        sorted.firstOrNull { it.value > anchor.dayOfWeek.value }?.let { return anchor.with(TemporalAdjusters.nextOrSame(it)) }
        // Otherwise first chosen day of the week n weeks on (weeks start Monday for rule maths).
        val weekStart = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(n.toLong())
        return weekStart.with(TemporalAdjusters.nextOrSame(sorted.first()))
    }

    private fun nextMonthly(anchor: LocalDate, n: Int, md: MonthDay?): LocalDate {
        val target = YearMonth.from(anchor).plusMonths(n.toLong())
        return when (md) {
            null -> target.atDay(minOf(anchor.dayOfMonth, target.lengthOfMonth()))
            is MonthDay.Day -> if (md.day == -1) target.atEndOfMonth() else target.atDay(minOf(md.day, target.lengthOfMonth()))
            is MonthDay.NthWeekday -> nthWeekday(target, md.n, md.weekday)
        }
    }

    fun nthWeekday(month: YearMonth, n: Int, weekday: DayOfWeek): LocalDate =
        if (n < 0) month.atEndOfMonth().with(TemporalAdjusters.lastInMonth(weekday))
        else month.atDay(1).with(TemporalAdjusters.dayOfWeekInMonth(n, weekday)).let { if (YearMonth.from(it) != month) month.atEndOfMonth().with(TemporalAdjusters.lastInMonth(weekday)) else it }

    /** Human description, e.g. "Every 2 weeks on Mon, Thu", "Every weekday", "Monthly on the last Fri". */
    fun describe(rule: Recurrence): String {
        val n = rule.interval
        val base = when (rule.frequency) {
            Frequency.Daily -> when {
                rule.weekdays == WEEKDAYS -> "Every weekday"
                rule.weekdays.isNotEmpty() -> "Every " + days(rule.weekdays)
                n == 1 -> "Daily"
                else -> "Every $n days"
            }
            Frequency.Weekly -> (if (n == 1) "Weekly" else "Every $n weeks") + if (rule.weekdays.isNotEmpty()) " on " + days(rule.weekdays) else ""
            Frequency.Monthly -> (if (n == 1) "Monthly" else "Every $n months") + when (val md = rule.monthDay) {
                null -> ""
                is MonthDay.Day -> if (md.day == -1) " on the last day" else " on the ${ordinal(md.day)}"
                is MonthDay.NthWeekday -> " on the " + (if (md.n == -1) "last" else ordinal(md.n)) + " " + short(md.weekday)
            }
            Frequency.Yearly -> if (n == 1) "Yearly" else "Every $n years"
        }
        val mode = if (rule.mode == com.muthukumar.northstar.model.RepeatMode.AfterCompletion) " after completion" else ""
        val end = when (val e = rule.end) {
            RepeatEnd.Never -> ""
            is RepeatEnd.OnDate -> " until " + e.date.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy"))
            is RepeatEnd.AfterCount -> " · ${e.count} times"
        }
        return base + mode + end
    }

    val WEEKDAYS = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
    private fun short(d: DayOfWeek) = d.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH)
    private fun days(s: Set<DayOfWeek>) = s.sortedBy { it.value }.joinToString(", ") { short(it) }
    fun ordinal(i: Int): String = i.toString() + when {
        i % 100 in 11..13 -> "th"; i % 10 == 1 -> "st"; i % 10 == 2 -> "nd"; i % 10 == 3 -> "rd"; else -> "th"
    }

}
