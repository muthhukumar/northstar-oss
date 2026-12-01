package com.muthukumar.northstar.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Lifecycle of a task. Trashed tasks keep their previous status in [Task.trashedFrom]. */
enum class TaskStatus(val wire: String) {
    Open("open"), Done("done"), Skipped("skipped"), Trashed("trashed");
    companion object { fun of(s: String?) = entries.firstOrNull { it.wire == s } ?: Open }
}

/**
 * A task. Three dates on purpose (see design/docs/04-ia.md):
 * [start] = hide until, [due] = the planned day, [deadline] = the hard external limit.
 */
data class Task(
    val id: String,
    val title: String,
    val notes: String = "",
    val status: TaskStatus = TaskStatus.Open,
    /** 1 = highest, 4 = none. */
    val priority: Int = 4,
    val due: LocalDate? = null,
    val dueTime: LocalTime? = null,
    val start: LocalDate? = null,
    val deadline: LocalDate? = null,
    /** Due today but planned for "this evening". */
    val evening: Boolean = false,
    val someday: Boolean = false,
    val areaId: String? = null,
    val projectId: String? = null,
    val sectionId: String? = null,
    /** Set on subtasks (one level only). */
    val parentId: String? = null,
    val tags: List<String> = emptyList(),
    val checklist: List<ChecklistItem> = emptyList(),
    val recurrence: Recurrence? = null,
    val reminders: List<Reminder> = emptyList(),
    /** Snoozed reminder fires at this instant instead. */
    val snoozedUntil: Instant? = null,
    /** Manual order inside its list/section. */
    val order: Double = 0.0,
    /** Manual order inside Today; null = natural order. */
    val todayOrder: Double? = null,
    /** The day this task was made the day's north star. */
    val northStarOn: LocalDate? = null,
    val attachments: List<Attachment> = emptyList(),
    val activity: List<Activity> = emptyList(),
    val createdAt: Instant = Instant.EPOCH,
    val updatedAt: Instant = Instant.EPOCH,
    val completedAt: Instant? = null,
    val trashedAt: Instant? = null,
    val trashedFrom: TaskStatus? = null,
    /** True when this occurrence was edited with "This task only". */
    val detached: Boolean = false,
) {
    val isOpen get() = status == TaskStatus.Open
    val isDone get() = status == TaskStatus.Done
    val isInbox get() = isOpen && parentId == null && areaId == null && projectId == null && due == null &&
        start == null && deadline == null && !someday
}

data class ChecklistItem(val id: String, val text: String, val done: Boolean = false)

data class Attachment(val id: String, val name: String, val sizeBytes: Long, val mime: String, val storagePath: String? = null, val localUri: String? = null)

data class Activity(val at: Instant, val text: String, val device: String)

/** Reminder relative to the due date+time (or 9:00 when no time), or at an absolute local time. */
sealed interface Reminder {
    data class Before(val minutes: Int) : Reminder
    data class At(val date: LocalDate, val time: LocalTime) : Reminder
}

enum class Frequency { Daily, Weekly, Monthly, Yearly }

enum class RepeatMode { Schedule, AfterCompletion }

/** Which day inside a month a monthly rule lands on. */
sealed interface MonthDay {
    /** 1..31, or -1 for the last day. Clamped to the month length. */
    data class Day(val day: Int) : MonthDay
    /** e.g. 1st Monday (n = 1), last Friday (n = -1). */
    data class NthWeekday(val n: Int, val weekday: DayOfWeek) : MonthDay
}

sealed interface RepeatEnd {
    data object Never : RepeatEnd
    data class OnDate(val date: LocalDate) : RepeatEnd
    data class AfterCount(val count: Int) : RepeatEnd
}

data class Recurrence(
    val frequency: Frequency,
    val interval: Int = 1,
    val mode: RepeatMode = RepeatMode.Schedule,
    /** Weekly: which days. Empty = same weekday as the anchor. Daily with weekdays = "every weekday". */
    val weekdays: Set<DayOfWeek> = emptySet(),
    val monthDay: MonthDay? = null,
    val end: RepeatEnd = RepeatEnd.Never,
    /** How many occurrences have been completed or skipped (for AfterCount). */
    val occurrences: Int = 0,
    /**
     * Set when this occurrence was moved with "This occurrence only": the date the series expected.
     * The next occurrence is computed from here, so moving one doesn't shift the series. Cleared on the next one.
     */
    val anchor: LocalDate? = null,
)

data class Area(val id: String, val name: String, val color: ProjectColor = ProjectColor.Slate, val order: Double = 0.0)

data class Section(val id: String, val name: String, val order: Double = 0.0, val collapsed: Boolean = false)

data class Project(
    val id: String,
    val name: String,
    val areaId: String? = null,
    val color: ProjectColor = ProjectColor.Slate,
    val notes: String = "",
    val deadline: LocalDate? = null,
    val sections: List<Section> = emptyList(),
    val order: Double = 0.0,
    val completed: Boolean = false,
    val layout: Layout = Layout.List,
)

enum class Layout { List, Board, Calendar }

enum class ProjectColor(val wire: String) {
    Sky("sky"), Mint("mint"), Lilac("lilac"), Rose("rose"), Sand("sand"), Sage("sage"), Coral("coral"), Slate("slate");
    companion object { fun of(s: String?) = entries.firstOrNull { it.wire == s } ?: Slate }
}

data class SavedFilter(val id: String, val name: String, val query: String, val order: Double = 0.0)

enum class ThemeChoice { Night, Daylight, System }
/** Colour family. Northstar = true black + star gold; Geist = Vercel Geist-inspired monochrome with blue focus. */
enum class Palette { Northstar, Geist }
enum class Density { Comfortable, Compact }
enum class HapticsLevel { Full, Subtle, Off }

data class Settings(
    val theme: ThemeChoice = ThemeChoice.Night,
    val palette: Palette = Palette.Northstar,
    val density: Density = Density.Comfortable,
    val haptics: HapticsLevel = HapticsLevel.Full,
    val sparkle: Boolean = true,
    val reduceMotion: Boolean? = null,
    val autoRollover: Boolean = false,
    val planningTime: LocalTime? = LocalTime.of(8, 0),
    val eveningStarts: LocalTime = LocalTime.of(18, 0),
    val defaultReminderTime: LocalTime = LocalTime.of(9, 0),
    val weekStart: DayOfWeek = DayOfWeek.MONDAY,
    val restDays: Set<DayOfWeek> = emptySet(),
    val onboarded: Boolean = false,
)
