package com.muthukumar.northstar.ui.sheets

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.muthukumar.northstar.design.components.NsButton
import com.muthukumar.northstar.design.components.NsButtonKind
import com.muthukumar.northstar.design.components.NsChip
import com.muthukumar.northstar.design.components.NsDivider
import com.muthukumar.northstar.design.components.NsIcon
import com.muthukumar.northstar.design.components.NsIconButton
import com.muthukumar.northstar.design.components.NsSegmented
import com.muthukumar.northstar.design.components.NsSheet
import com.muthukumar.northstar.design.components.NsSheetOption
import com.muthukumar.northstar.design.components.rememberNsHaptics
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.design.tokens.NsRadius
import com.muthukumar.northstar.domain.DateLabels
import com.muthukumar.northstar.domain.Recurrences
import com.muthukumar.northstar.domain.Reminders
import com.muthukumar.northstar.model.Frequency
import com.muthukumar.northstar.model.MonthDay
import com.muthukumar.northstar.model.Recurrence
import com.muthukumar.northstar.model.Reminder
import com.muthukumar.northstar.model.RepeatEnd
import com.muthukumar.northstar.model.RepeatMode
import com.muthukumar.northstar.model.Task
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** Sheet title + one line of explanation, shared by the M3 sheets. */
@Composable
private fun SheetTitle(title: String, help: String?, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Ns.type.title3, color = Ns.colors.text)
            if (help != null) Text(help, style = Ns.type.footnote, color = Ns.colors.textSecondary, modifier = Modifier.padding(top = 2.dp))
        }
        action?.invoke()
    }
}

// ---------------------------------------------------------------- time

private val quickTimes = listOf(LocalTime.of(9, 0), LocalTime.of(12, 0), LocalTime.of(15, 0), LocalTime.of(18, 0), LocalTime.of(20, 0))

/** Time of day for a task: quick picks, then a dial for anything else. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TimeSheet(
    title: String, current: LocalTime?, onDismiss: () -> Unit,
    help: String? = "Adds a time to the due date. Reminders count from here.", removable: Boolean = true,
    onPick: (LocalTime?) -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberCloser(state, onDismiss)
    val haptics = rememberNsHaptics()
    val c = Ns.colors
    val dial = rememberTimePickerState(current?.hour ?: 9, current?.minute ?: 0, is24Hour = true)
    NsSheet(onDismiss, state = state) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SheetTitle(title, help) {
                NsButton("Set", { close { haptics.saved(); onPick(LocalTime.of(dial.hour, dial.minute)) } }, small = true)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                quickTimes.forEach { t ->
                    NsChip(DateLabels.time(t), selected = current == t, onClick = { close { haptics.tick(); onPick(t) } })
                }
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimePicker(
                    dial,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = if (Ns.mode == com.muthukumar.northstar.design.theme.NsMode.Night) c.overlay else c.lineSubtle, clockDialSelectedContentColor = c.onAccent, clockDialUnselectedContentColor = c.text,
                        selectorColor = c.accent, containerColor = c.raised,
                        timeSelectorSelectedContainerColor = c.accentSoft, timeSelectorUnselectedContainerColor = if (Ns.mode == com.muthukumar.northstar.design.theme.NsMode.Night) c.overlay else c.lineSubtle,
                        timeSelectorSelectedContentColor = c.text, timeSelectorUnselectedContentColor = c.textSecondary,
                    ),
                )
            }
            if (removable && current != null) NsSheetOption("Remove time", { close { onPick(null) } }, icon = NsIcons.X)
        }
    }
}

// ---------------------------------------------------------------- repeat

/** Presets first (one tap), then a full custom editor with a live preview of the next dates. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepeatSheet(current: Recurrence?, due: LocalDate?, today: LocalDate, onDismiss: () -> Unit, onPick: (Recurrence?) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberCloser(state, onDismiss)
    val haptics = rememberNsHaptics()
    val anchor = due ?: today
    var custom by remember { mutableStateOf(current != null && current !in presets(anchor)) }
    var rule by remember { mutableStateOf(current ?: Recurrence(Frequency.Weekly, weekdays = setOf(anchor.dayOfWeek))) }
    val motion = Ns.motion
    NsSheet(onDismiss, state = state) {
        AnimatedContent(custom, transitionSpec = {
            val dir = if (targetState) 1 else -1
            (slideInHorizontally(motion.gentle()) { it / 4 * dir } + fadeIn(motion.enter())) togetherWith (slideOutHorizontally(motion.gentle()) { -it / 4 * dir } + fadeOut(motion.exit()))
        }, label = "repeat") { editing ->
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (!editing) {
                    SheetTitle("Repeat", "The next one appears when you complete this one.")
                    val names = listOf("Daily", "Every weekday", "Weekly on " + DateLabels.weekday(anchor.dayOfWeek, long = true),
                        "Monthly on the " + Recurrences.ordinal(anchor.dayOfMonth), "Yearly on " + anchor.dayOfMonth + " " + anchor.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH))
                    val icons = listOf(NsIcons.Sun, NsIcons.Briefcase, NsIcons.CalendarDays, NsIcons.Calendar, NsIcons.Star)
                    presets(anchor).forEachIndexed { i, p ->
                        NsSheetOption(names[i], { close { haptics.tick(); onPick(p.copy(occurrences = current?.occurrences ?: 0)) } }, icon = icons[i], selected = current == p)
                    }
                    NsSheetOption("Custom…", { custom = true }, icon = NsIcons.SlidersHorizontal, value = current?.takeIf { it !in presets(anchor) }?.let { Recurrences.describe(it) })
                    if (current != null) NsSheetOption("Don't repeat", { close { onPick(null) } }, icon = NsIcons.X)
                } else {
                    SheetTitle("Custom repeat", Recurrences.describe(rule)) {
                        NsButton("Save", { close { haptics.saved(); onPick(rule) } }, small = true)
                    }
                    RuleEditor(rule, anchor, today) { rule = it }
                    Spacer(Modifier.height(8.dp))
                    NsButton("Back to presets", { custom = false }, kind = NsButtonKind.Ghost, small = true, icon = NsIcons.ChevronLeft)
                }
            }
        }
    }
}

private fun presets(anchor: LocalDate) = listOf(
    Recurrence(Frequency.Daily),
    Recurrence(Frequency.Daily, weekdays = Recurrences.WEEKDAYS),
    Recurrence(Frequency.Weekly, weekdays = setOf(anchor.dayOfWeek)),
    Recurrence(Frequency.Monthly, monthDay = MonthDay.Day(anchor.dayOfMonth)),
    Recurrence(Frequency.Yearly),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleEditor(rule: Recurrence, anchor: LocalDate, today: LocalDate, onChange: (Recurrence) -> Unit) {
    val c = Ns.colors
    var pickEnd by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Every [n] [unit]
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Every", style = Ns.type.body, color = c.text)
            Spacer(Modifier.width(12.dp))
            Stepper(rule.interval, 1..99) { onChange(rule.copy(interval = it)) }
        }
        val units = listOf(Frequency.Daily, Frequency.Weekly, Frequency.Monthly, Frequency.Yearly)
        val plural = rule.interval > 1
        NsSegmented(
            listOf(if (plural) "Days" else "Day", if (plural) "Weeks" else "Week", if (plural) "Months" else "Month", if (plural) "Years" else "Year"),
            units.indexOf(rule.frequency),
            { i ->
                val f = units[i]
                onChange(rule.copy(frequency = f, weekdays = if (f == Frequency.Weekly) setOf(anchor.dayOfWeek) else emptySet(),
                    monthDay = if (f == Frequency.Monthly) MonthDay.Day(anchor.dayOfMonth) else null))
            },
            Modifier.fillMaxWidth(),
        )
        AnimatedVisibility(rule.frequency == Frequency.Weekly, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            WeekdayPicker(rule.weekdays) { days -> onChange(rule.copy(weekdays = days.ifEmpty { setOf(anchor.dayOfWeek) })) }
        }
        AnimatedVisibility(rule.frequency == Frequency.Monthly, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            val nth = (anchor.dayOfMonth - 1) / 7 + 1
            val isLastWeek = anchor.plusWeeks(1).month != anchor.month
            val options = listOfNotNull(
                MonthDay.Day(anchor.dayOfMonth) to "On the " + Recurrences.ordinal(anchor.dayOfMonth),
                (if (nth <= 4) MonthDay.NthWeekday(nth, anchor.dayOfWeek) to "On the ${Recurrences.ordinal(nth)} ${DateLabels.weekday(anchor.dayOfWeek)}" else null),
                (if (isLastWeek) MonthDay.NthWeekday(-1, anchor.dayOfWeek) to "On the last ${DateLabels.weekday(anchor.dayOfWeek)}" else null),
                MonthDay.Day(-1) to "On the last day",
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (md, label) -> NsChip(label, selected = rule.monthDay == md, onClick = { onChange(rule.copy(monthDay = md)) }) }
            }
        }
        Text("Next one counts from", style = Ns.type.caption, color = c.textSecondary)
        NsSegmented(listOf("The schedule", "When I finish"), if (rule.mode == RepeatMode.Schedule) 0 else 1,
            { onChange(rule.copy(mode = if (it == 0) RepeatMode.Schedule else RepeatMode.AfterCompletion)) }, Modifier.fillMaxWidth())
        Text("Ends", style = Ns.type.caption, color = c.textSecondary)
        val endIx = when (rule.end) { RepeatEnd.Never -> 0; is RepeatEnd.OnDate -> 1; is RepeatEnd.AfterCount -> 2 }
        NsSegmented(listOf("Never", "On a date", "After"), endIx, { i ->
            onChange(rule.copy(end = when (i) { 0 -> RepeatEnd.Never; 1 -> RepeatEnd.OnDate(anchor.plusMonths(3)); else -> RepeatEnd.AfterCount(10) }))
        }, Modifier.fillMaxWidth())
        AnimatedContent(rule.end, contentKey = { it::class }, label = "end") { end ->
            when (end) {
                RepeatEnd.Never -> Spacer(Modifier.height(0.dp))
                is RepeatEnd.OnDate -> NsChip("Until " + DateLabels.relative(end.date, today), icon = NsIcons.Calendar, selected = true, onClick = { pickEnd = true })
                is RepeatEnd.AfterCount -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Stepper(end.count, 1..999) { onChange(rule.copy(end = RepeatEnd.AfterCount(it))) }
                    Spacer(Modifier.width(12.dp))
                    Text(if (end.count == 1) "time" else "times", style = Ns.type.body, color = c.text)
                }
            }
        }
        // Live preview: the next few dates this rule produces.
        val upcoming = remember(rule, anchor) {
            generateSequence(anchor) { d -> Recurrences.next(rule.copy(occurrences = 0, end = RepeatEnd.Never), d) }.drop(1).take(4).toList()
        }
        Column(
            Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(NsRadius.radiusMd)).background(c.surface)
                .border(1.dp, c.lineSubtle, androidx.compose.foundation.shape.RoundedCornerShape(NsRadius.radiusMd)).padding(12.dp),
        ) {
            Text("After ${DateLabels.relative(anchor, today).replaceFirstChar { it.lowercase() }}", style = Ns.type.caption, color = c.textSecondary)
            Text(upcoming.joinToString("  ·  ") { DateLabels.weekday(it.dayOfWeek) + " " + it.dayOfMonth + " " + it.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH) },
                style = Ns.type.callout, color = c.text, modifier = Modifier.padding(top = 4.dp))
        }
    }
    if (pickEnd) DateSheet("Ends on", (rule.end as? RepeatEnd.OnDate)?.date, today, onDismiss = { pickEnd = false }) { d, _ ->
        onChange(rule.copy(end = d?.let { RepeatEnd.OnDate(it) } ?: RepeatEnd.Never))
    }
}

@Composable
private fun Stepper(value: Int, range: IntRange, onChange: (Int) -> Unit) {
    val c = Ns.colors
    val haptics = rememberNsHaptics()
    Row(
        Modifier.clip(CircleShape).background(c.surface).border(1.dp, c.line, CircleShape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NsIconButton(NsIcons.Minus, "Fewer", { haptics.tick(); onChange((value - 1).coerceIn(range)) }, enabled = value > range.first)
        AnimatedContent(value, transitionSpec = {
            val up = targetState > initialState
            (androidx.compose.animation.slideInVertically { if (up) it else -it } + fadeIn()) togetherWith (androidx.compose.animation.slideOutVertically { if (up) -it else it } + fadeOut())
        }, label = "stepper") { v ->
            Text(v.toString(), style = Ns.type.bodyStrong, color = c.text, textAlign = TextAlign.Center, modifier = Modifier.width(36.dp))
        }
        NsIconButton(NsIcons.Plus, "More", { haptics.tick(); onChange((value + 1).coerceIn(range)) }, enabled = value < range.last)
    }
}

@Composable
internal fun WeekdayPicker(selected: Set<DayOfWeek>, onChange: (Set<DayOfWeek>) -> Unit) {
    val c = Ns.colors
    val haptics = rememberNsHaptics()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        DayOfWeek.entries.forEach { d ->
            val on = d in selected
            val bg by animateColorAsState(if (on) c.accent else c.surface, Ns.motion.snappy(), label = "day")
            val fg by animateColorAsState(if (on) c.onAccent else c.text, Ns.motion.snappy(), label = "dayText")
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(bg).border(1.dp, if (on) c.accent else c.line, CircleShape)
                    .clickable(role = Role.Checkbox) { haptics.tick(); onChange(if (on) selected - d else selected + d) }
                    .semantics { contentDescription = DateLabels.weekday(d, long = true); this.selected = on },
                contentAlignment = Alignment.Center,
            ) { Text(DateLabels.weekday(d).take(2), style = Ns.type.footnote, color = fg) }
        }
    }
}

// ---------------------------------------------------------------- reminders

/**
 * Reminders for one task. Relative ones follow the task when its date moves; "custom" is a fixed
 * date and time. Toggling saves straight away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderSheet(task: Task, today: LocalDate, defaultTime: LocalTime, onDismiss: () -> Unit, onChange: (List<Reminder>) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberCloser(state, onDismiss)
    val haptics = rememberNsHaptics()
    var reminders by remember { mutableStateOf(task.reminders) }
    var customDate by remember { mutableStateOf<LocalDate?>(null) }
    var pickDate by remember { mutableStateOf(false) }
    fun set(list: List<Reminder>) { reminders = list; onChange(list) }
    fun toggle(r: Reminder) { haptics.toggle(r !in reminders); set(if (r in reminders) reminders - r else reminders + r) }
    NsSheet(onDismiss, state = state) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SheetTitle("Reminders", if (task.due == null) "Add a date to get reminders relative to it." else null) {
                NsButton("Done", { close { } }, small = true, kind = NsButtonKind.Secondary)
            }
            if (task.due != null) {
                val options = if (task.dueTime != null) listOf(0, 10, 30, 60, 1440) else listOf(0, 1440)
                options.forEach { m ->
                    val r = Reminder.Before(m)
                    val label = if (task.dueTime == null) when (m) { 0 -> "On the day at ${DateLabels.time(defaultTime)}"; else -> "The day before at ${DateLabels.time(defaultTime)}" }
                        else Reminders.describe(r, task, today)
                    NsSheetOption(label, { toggle(r) }, icon = NsIcons.Bell, selected = r in reminders)
                }
            }
            reminders.filterIsInstance<Reminder.At>().forEach { r ->
                NsSheetOption(Reminders.describe(r, task, today), { toggle(r) }, icon = NsIcons.AlarmClock, selected = true)
            }
            NsSheetOption("Custom date and time…", { pickDate = true }, icon = NsIcons.CalendarPlus)
        }
    }
    if (pickDate) DateSheet("Remind me on", task.due ?: today, today, onDismiss = { pickDate = false }) { d, _ -> customDate = d }
    customDate?.let { d ->
        TimeSheet("Remind me at", task.dueTime ?: defaultTime, onDismiss = { customDate = null }, help = null, removable = false) { t ->
            if (t != null) set(reminders + Reminder.At(d, t))
        }
    }
}

// ---------------------------------------------------------------- scope

/** Changing the date of a repeating task: this occurrence only, or the whole series from here. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScopeSheet(onDismiss: () -> Unit, onPick: (thisOnly: Boolean) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberCloser(state, onDismiss)
    NsSheet(onDismiss, state = state) {
        SheetTitle("This task repeats", "Move just this one, or shift the schedule?")
        NsSheetOption("This occurrence only", { close { onPick(true) } }, icon = NsIcons.Calendar, value = "Series stays put")
        NsSheetOption("This and future", { close { onPick(false) } }, icon = NsIcons.Repeat, value = "Series follows")
    }
}
