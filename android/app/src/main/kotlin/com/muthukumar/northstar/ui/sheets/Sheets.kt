package com.muthukumar.northstar.ui.sheets

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.muthukumar.northstar.design.components.ColorDot
import com.muthukumar.northstar.design.components.NorthStarGlyph
import com.muthukumar.northstar.design.components.NsDivider
import com.muthukumar.northstar.design.components.NsIconButton
import com.muthukumar.northstar.design.components.NsSheet
import com.muthukumar.northstar.design.components.NsSheetOption
import com.muthukumar.northstar.design.components.rememberNsHaptics
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.domain.DateLabels
import com.muthukumar.northstar.model.Area
import com.muthukumar.northstar.model.Project
import com.muthukumar.northstar.ui.common.of
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** Closes the sheet with its exit animation, then runs [then]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberCloser(state: androidx.compose.material3.SheetState, onDismiss: () -> Unit): (() -> Unit) -> Unit {
    val scope = rememberCoroutineScope()
    return { then -> then(); scope.launch { state.hide() }.invokeOnCompletion { onDismiss() } }
}

private val explain = mapOf(
    "Due" to "When you plan to do it.",
    "Start" to "Hidden from Today and Anytime until this day.",
    "Deadline" to "The real limit. Shows in Today 2 days before.",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateSheet(label: String, current: LocalDate?, today: LocalDate, allowSomeday: Boolean = false, onDismiss: () -> Unit, onPick: (LocalDate?, Boolean) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberCloser(state, onDismiss)
    val haptics = rememberNsHaptics()
    val pick = { d: LocalDate?, someday: Boolean -> close { haptics.tick(); onPick(d, someday) } }
    NsSheet(onDismiss, state = state) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(label, style = Ns.type.title3, color = Ns.colors.text)
            Text(explain[label].orEmpty(), style = Ns.type.footnote, color = Ns.colors.textSecondary, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
            val weekend = today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY)).let { if (today.dayOfWeek == DayOfWeek.SATURDAY) today else it }
            val nextWeek = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
            NsSheetOption("Today", { pick(today, false) }, leading = { NorthStarGlyph(size = 20.dp) }, value = DateLabels.weekday(today.dayOfWeek) + " " + today.dayOfMonth, selected = current == today)
            NsSheetOption("Tomorrow", { pick(today.plusDays(1), false) }, icon = NsIcons.Sun, value = DateLabels.weekday(today.plusDays(1).dayOfWeek) + " " + today.plusDays(1).dayOfMonth, selected = current == today.plusDays(1))
            if (weekend != today && weekend != today.plusDays(1)) NsSheetOption("This weekend", { pick(weekend, false) }, icon = NsIcons.Sunset, value = "Sat " + weekend.dayOfMonth, selected = current == weekend)
            NsSheetOption("Next week", { pick(nextWeek, false) }, icon = NsIcons.CalendarDays, value = "Mon " + nextWeek.dayOfMonth, selected = current == nextWeek)
            if (allowSomeday) NsSheetOption("Someday", { pick(null, true) }, icon = NsIcons.Archive)
            if (current != null) NsSheetOption("No date", { pick(null, false) }, icon = NsIcons.X)
            Spacer(Modifier.height(12.dp))
            NsDivider()
            Spacer(Modifier.height(8.dp))
            MonthGrid(current ?: today, today, current) { pick(it, false) }
        }
    }
}

/** Month calendar: today is a gold ring on accent-soft, the selected day is filled; swipe-free arrows. */
/** First day of the week from Settings, provided by the shell. */
val LocalWeekStart = androidx.compose.runtime.staticCompositionLocalOf { DayOfWeek.MONDAY }

@Composable
fun MonthGrid(initial: LocalDate, today: LocalDate, selected: LocalDate?, weekStart: DayOfWeek = LocalWeekStart.current, marks: Map<LocalDate, Int> = emptyMap(), allowPast: Boolean = false, onPick: (LocalDate) -> Unit) {
    val c = Ns.colors
    var month by remember { mutableStateOf(YearMonth.from(initial)) }
    var forward by remember { mutableStateOf(true) }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(DateLabels.monthName(month, today), style = Ns.type.bodyStrong, color = c.text, modifier = Modifier.weight(1f).padding(start = 4.dp))
            NsIconButton(NsIcons.ChevronLeft, "Previous month", { forward = false; month = month.minusMonths(1) }, enabled = allowPast || month > YearMonth.from(today).minusMonths(1))
            NsIconButton(NsIcons.ChevronRight, "Next month", { forward = true; month = month.plusMonths(1) })
        }
        Row(Modifier.fillMaxWidth()) {
            (0 until 7).forEach { i ->
                val d = weekStart.plus(i.toLong())
                Text(DateLabels.weekday(d).take(1), style = Ns.type.caption, color = c.textTertiary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        AnimatedContent(month, transitionSpec = {
            val dir = if (forward) 1 else -1
            (slideInHorizontally { it / 4 * dir } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 * dir } + fadeOut())
        }, label = "month") { m ->
            val first = m.atDay(1)
            val lead = ((first.dayOfWeek.value - weekStart.value) + 7) % 7
            val cells = lead + m.lengthOfMonth()
            Column {
                for (week in 0 until (cells + 6) / 7) {
                    Row(Modifier.fillMaxWidth()) {
                        for (dow in 0 until 7) {
                            val idx = week * 7 + dow - lead
                            Box(Modifier.weight(1f).aspectRatio(1.15f), contentAlignment = Alignment.Center) {
                                if (idx in 0 until m.lengthOfMonth()) {
                                    val day = m.atDay(idx + 1)
                                    val isToday = day == today
                                    val isSel = day == selected
                                    val past = day.isBefore(today)
                                    val bg by animateColorAsState(if (isSel) c.accent else if (isToday) c.accentSoft else Color.Transparent, Ns.motion.fast(), label = "day")
                                    Box(
                                        Modifier.padding(2.dp).fillMaxWidth().aspectRatio(1f).clip(CircleShape).background(bg)
                                            .then(if (isToday && !isSel) Modifier.border(1.5.dp, c.accent, CircleShape) else Modifier)
                                            .clickable { onPick(day) }
                                            .semantics { contentDescription = DateLabels.longDate(day) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            day.dayOfMonth.toString(), style = Ns.type.callout.copy(fontWeight = if (isToday || isSel) FontWeight.SemiBold else FontWeight.Normal),
                                            color = when { isSel -> c.onAccent; past -> c.textDisabled; isToday -> c.accentInk; else -> c.text },
                                        )
                                        val load = (marks[day] ?: 0).coerceAtMost(3)
                                        if (load > 0) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            repeat(load) { Box(Modifier.size(4.dp).clip(CircleShape).background(if (isSel) c.onAccent else c.textTertiary)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrioritySheet(current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberCloser(state, onDismiss)
    val c = Ns.colors
    NsSheet(onDismiss, state = state) {
        Text("Priority", style = Ns.type.title3, color = c.text, modifier = Modifier.padding(bottom = 12.dp))
        listOf(1 to "P1 · Must", 2 to "P2 · Should", 3 to "P3 · Could", 4 to "No priority").forEach { (p, label) ->
            NsSheetOption(label, { close { onPick(p) } }, icon = NsIcons.Flag, selected = current == p,
                tint = when (p) { 1 -> c.accent; 2 -> c.priority2; 3 -> c.priority3; else -> c.textTertiary })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
/** Move a task to the Inbox, an area, a project or one of a project's sections (listed under it). */
fun MoveSheet(
    areas: List<Area>, projects: List<Project>, currentProject: String?, currentArea: String?, onDismiss: () -> Unit,
    currentSection: String? = null,
    onPick: (projectId: String?, areaId: String?, sectionId: String?) -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberCloser(state, onDismiss)
    val c = Ns.colors
    var query by remember { mutableStateOf("") }
    val q = query.trim().lowercase()
    fun hit(name: String) = q.isEmpty() || name.lowercase().contains(q)
    NsSheet(onDismiss, state = state) {
        Text("Move to", style = Ns.type.title3, color = c.text, modifier = Modifier.padding(bottom = 12.dp))
        com.muthukumar.northstar.design.components.NsTextField(query, { query = it }, placeholder = "Search areas and projects", modifier = Modifier.padding(bottom = 8.dp))
        Column(Modifier.verticalScroll(rememberScrollState())) {
            @Composable
            fun ProjectOption(p: Project, indent: androidx.compose.ui.unit.Dp) {
                NsSheetOption(p.name, { close { onPick(p.id, p.areaId, null) } }, Modifier.padding(start = indent), leading = { ColorDot(c.of(p.color)) },
                    selected = currentProject == p.id && currentSection == null)
                p.sections.sortedBy { it.order }.forEach { s ->
                    NsSheetOption(s.name, { close { onPick(p.id, p.areaId, s.id) } }, Modifier.padding(start = indent + 24.dp), icon = NsIcons.List,
                        selected = currentProject == p.id && currentSection == s.id)
                }
            }
            if (hit("inbox")) NsSheetOption("Inbox", { close { onPick(null, null, null) } }, icon = NsIcons.Inbox, selected = currentProject == null && currentArea == null)
            areas.forEach { a ->
                val ps = projects.filter { it.areaId == a.id && !it.completed && (hit(it.name) || hit(a.name)) }
                if (hit(a.name)) NsSheetOption(a.name, { close { onPick(null, a.id, null) } }, leading = { ColorDot(c.of(a.color), size = 10.dp) }, selected = currentProject == null && currentArea == a.id)
                ps.forEach { p -> ProjectOption(p, 20.dp) }
            }
            projects.filter { it.areaId == null && !it.completed && hit(it.name) }.forEach { p -> ProjectOption(p, 0.dp) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskMenuSheet(
    isNorthStar: Boolean,
    trashed: Boolean,
    onDismiss: () -> Unit,
    onNorthStar: () -> Unit,
    onSomeday: () -> Unit,
    onSkip: (() -> Unit)?,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberCloser(state, onDismiss)
    val c = Ns.colors
    NsSheet(onDismiss, state = state) {
        if (trashed) {
            NsSheetOption("Restore", { close(onRestore) }, icon = NsIcons.RotateCcw)
            NsSheetOption("Delete forever", { close(onDeleteForever) }, icon = NsIcons.Trash2, tint = c.danger)
        } else {
            NsSheetOption(if (isNorthStar) "Clear north star" else "Make today's north star", { close(onNorthStar) }, leading = { NorthStarGlyph(size = 20.dp) })
            NsSheetOption("Move to Someday", { close(onSomeday) }, icon = NsIcons.Archive)
            if (onSkip != null) NsSheetOption("Skip this occurrence", { close(onSkip) }, icon = NsIcons.SkipForward)
            NsSheetOption("Delete", { close(onDelete) }, icon = NsIcons.Trash2, tint = c.danger)
        }
    }
}
