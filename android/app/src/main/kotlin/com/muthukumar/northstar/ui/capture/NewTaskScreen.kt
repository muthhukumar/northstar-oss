package com.muthukumar.northstar.ui.capture

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.design.components.ColorDot
import com.muthukumar.northstar.design.components.NsButton
import com.muthukumar.northstar.design.components.NsButtonKind
import com.muthukumar.northstar.design.components.NsChip
import com.muthukumar.northstar.design.components.NsDivider
import com.muthukumar.northstar.design.components.NsIcon
import com.muthukumar.northstar.design.components.NsIconButton
import com.muthukumar.northstar.design.components.NsListRow
import com.muthukumar.northstar.design.components.NsSectionHeader
import com.muthukumar.northstar.design.components.rememberNsHaptics
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.domain.DateLabels
import com.muthukumar.northstar.domain.Recurrences
import com.muthukumar.northstar.model.ChecklistItem
import com.muthukumar.northstar.model.Recurrence
import com.muthukumar.northstar.model.Reminder
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.nlp.QuickAddParser
import com.muthukumar.northstar.nlp.TokenKind
import com.muthukumar.northstar.ui.QuickAddDefaults
import com.muthukumar.northstar.ui.common.of
import com.muthukumar.northstar.ui.nav
import com.muthukumar.northstar.ui.sheets.DateSheet
import androidx.compose.animation.core.tween
import java.time.LocalDate
import java.time.LocalTime

/** A value the user picked explicitly (wins over what the title's words say). */
private data class Pick<T>(val value: T)

private enum class NewSheet { None, Due, Time, Repeat, Reminders, Start, Deadline, Move }

/**
 * New task, as a full screen (replaces the Quick Add sheet, which waited for the sheet to settle before the
 * keyboard could open). The title still understands the Quick Add language ("tomorrow 6pm #home !p1"), and
 * every option also has its own row; a picked option overrides the words. "Save & new" keeps you here.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewTaskScreen(model: AppModel, defaults: QuickAddDefaults) {
    val nav = nav()
    val c = Ns.colors
    val haptics = rememberNsHaptics()
    val today by model.today.collectAsStateWithLifecycle()
    val ui by model.ui.collectAsStateWithLifecycle()
    val settings by model.settings.collectAsStateWithLifecycle()

    // A draft left by closing the screen comes back next time (unless this open carries its own text).
    val initial = defaults.text.ifEmpty { model.newTaskDraft }
    var field by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    var notes by remember { mutableStateOf("") }
    var showNotes by remember { mutableStateOf(false) }
    var due by remember { mutableStateOf<Pick<Pair<LocalDate?, Boolean>>?>(null) }
    var time by remember { mutableStateOf<Pick<LocalTime?>?>(null) }
    var repeat by remember { mutableStateOf<Pick<Recurrence?>?>(null) }
    var reminders by remember { mutableStateOf<Pick<List<Reminder>>?>(null) }
    var start by remember { mutableStateOf<Pick<LocalDate?>?>(null) }
    var deadline by remember { mutableStateOf<Pick<LocalDate?>?>(null) }
    var priority by remember { mutableStateOf<Pick<Int>?>(null) }
    var place by remember { mutableStateOf<Pick<Triple<String?, String?, String?>>?>(null) }
    var checklist by remember { mutableStateOf(listOf<ChecklistItem>()) }
    var sheet by remember { mutableStateOf(NewSheet.None) }
    var saved by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val text = field.text
    val norm = { n: String -> n.lowercase().replace(Regex("[\\s_-]+"), "") }
    val parser = remember(today, ui.snapshot.projects, ui.snapshot.areas) {
        QuickAddParser(today) { name -> ui.snapshot.projects.any { norm(it.name) == norm(name) } || ui.snapshot.areas.any { norm(it.name) == norm(name) } }
    }
    val parsed = remember(text, parser) { parser.parse(text) }
    val destProject = parsed.destination?.let { d -> ui.snapshot.projects.firstOrNull { norm(it.name) == norm(d) } }
    val destArea = if (destProject == null) parsed.destination?.let { d -> ui.snapshot.areas.firstOrNull { norm(it.name) == norm(d) } } else null

    // What will be saved: explicit picks > words in the title > where the screen was opened from.
    val task: Task = run {
        val wordsDate = parsed.due != null || parsed.someday
        val (d, someday) = due?.value ?: if (wordsDate) parsed.due to parsed.someday else (defaults.due ?: if (defaults.today) today else null) to false
        val t = time?.value ?: parsed.dueTime
        val (pid, aid) = place?.value ?: when {
            destProject != null -> Triple(destProject.id, destProject.areaId, null)
            destArea != null -> Triple(null, destArea.id, null)
            else -> Triple(defaults.projectId, defaults.areaId, null)
        }
        val eveningFromTime = t != null && settings?.eveningStarts?.let { !t.isBefore(it) } == true
        val rep = repeat?.value ?: parsed.recurrence
        Task(
            id = "", title = parsed.title.ifBlank { text.trim() }, notes = notes.trim(),
            due = d ?: if (rep != null) today else null, dueTime = if (d == null && rep == null) null else t, someday = someday,
            evening = if (d == null) false else eveningFromTime || (t == null && (parsed.evening || (!wordsDate && due == null && defaults.evening))),
            start = start?.value ?: parsed.start, deadline = deadline?.value ?: parsed.deadline,
            priority = priority?.value ?: parsed.priority ?: 4, recurrence = rep,
            projectId = pid, areaId = aid,
            sectionId = place?.value?.third ?: if (place == null && destProject == null && destArea == null) defaults.sectionId else null,
            parentId = defaults.parentId,
            tags = (parsed.tags + listOfNotNull(defaults.tag)).distinct(),
            checklist = checklist,
            order = System.currentTimeMillis().toDouble(),
        ).let { tk ->
            val r = reminders?.value ?: if (tk.dueTime != null && tk.due != null) listOf(Reminder.Before(0)) else emptyList()
            tk.copy(reminders = r)
        }
    }
    val canSave = task.title.isNotBlank()

    val askNotifications = com.muthukumar.northstar.ui.common.rememberNotificationPermission()
    fun reset() {
        field = TextFieldValue(""); notes = ""; showNotes = false; checklist = emptyList()
        due = null; time = null; repeat = null; reminders = null; start = null; deadline = null; priority = null; place = null
    }
    fun save(another: Boolean) {
        if (!canSave) { haptics.reject(); return }
        if (task.reminders.isNotEmpty()) askNotifications()
        val change = model.create(task)
        model.newTaskDraft = ""
        haptics.saved()
        if (another) { saved++; reset(); runCatching { focus.requestFocus() } }
        else { reset(); nav.pop(); nav.undoable(if (saved > 0) "Added ${saved + 1} tasks" else "Added “${task.title.take(40)}”", change) }
    }
    fun close() {
        model.newTaskDraft = text
        nav.pop()
        if (text.isNotBlank()) nav.snack.show("Kept as a draft")
    }
    BackHandler { close() }

    Column(Modifier.fillMaxSize().background(c.canvas).statusBarsPadding().imePadding()) {
        // Top bar: close · title · count
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            NsIconButton(NsIcons.X, "Close", { close() })
            Text("New task", style = Ns.type.title3, color = c.text, modifier = Modifier.weight(1f).padding(start = 4.dp))
            AnimatedVisibility(saved > 0, enter = fadeIn(Ns.motion.fast()), exit = fadeOut(Ns.motion.fast())) {
                Text("$saved added", style = Ns.type.footnote, color = c.textTertiary, modifier = Modifier.padding(end = 12.dp))
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            // Title, with the understood words highlighted in place.
            Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                if (text.isEmpty()) Text(if (saved > 0) "Add another" else "What needs doing?", style = Ns.type.title2.copy(fontWeight = FontWeight.Normal), color = c.textTertiary)
                BasicTextField(
                    field, { v -> field = if (v.text.contains("\n")) v.copy(text = v.text.replace("\n", "")) else v },
                    textStyle = Ns.type.title2.copy(color = c.text, fontWeight = FontWeight.Normal),
                    cursorBrush = SolidColor(c.accent),
                    visualTransformation = tokenTransformation(parsed.tokens),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save(another = true) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            Text("Type naturally: tomorrow 6pm · every mon · #project · !p1 · @tag", style = Ns.type.caption, color = c.textTertiary,
                modifier = Modifier.padding(horizontal = 20.dp))
            // Notes appear on demand so the screen starts calm.
            AnimatedVisibility(showNotes || notes.isNotEmpty(), enter = fadeIn(Ns.motion.fast()) + expandVertically(Ns.motion.gentle()), exit = fadeOut(Ns.motion.fast()) + shrinkVertically(Ns.motion.gentle())) {
                val notesFocus = remember { FocusRequester() }
                LaunchedEffect(Unit) { if (notes.isEmpty()) runCatching { notesFocus.requestFocus() } }
                Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(12.dp)).background(c.surface).padding(14.dp)) {
                    if (notes.isEmpty()) Text("Notes", style = Ns.type.body, color = c.textTertiary)
                    BasicTextField(notes, { notes = it }, textStyle = Ns.type.body.copy(color = c.text), cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth().focusRequester(notesFocus))
                }
            }
            Spacer(Modifier.height(10.dp))
            // Quick picks: one tap for the common choices.
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val isToday = task.due == today && !task.evening
                NsChip("Today", selected = isToday, icon = NsIcons.Star, onClick = { haptics.tick(); due = Pick(if (isToday) null to false else today to false) })
                val isEvening = task.due == today && task.evening
                NsChip("This evening", selected = isEvening, icon = NsIcons.Moon, onClick = {
                    haptics.tick()
                    if (isEvening) due = Pick(null to false) else { due = Pick(today to false); time = Pick(settings?.eveningStarts ?: LocalTime.of(18, 0)) }
                })
                val tomorrow = today.plusDays(1)
                NsChip("Tomorrow", selected = task.due == tomorrow, icon = NsIcons.Sunrise, onClick = { haptics.tick(); due = Pick(if (task.due == tomorrow) null to false else tomorrow to false) })
                NsChip("Someday", selected = task.someday, icon = NsIcons.Archive, onClick = { haptics.tick(); due = Pick(null to !task.someday) })
                if (!showNotes && notes.isEmpty()) NsChip("Notes", icon = NsIcons.Text, onClick = { showNotes = true })
            }
            Spacer(Modifier.height(6.dp))
            NsSectionHeader("Details")
            Column(Modifier.animateContentSize(Ns.motion.gentle())) {
                val project = task.projectId?.let { id -> ui.snapshot.projects.firstOrNull { it.id == id } }
                val area = task.areaId?.let { id -> ui.snapshot.areas.firstOrNull { it.id == id } }
                NsListRow(
                    project?.name ?: area?.name ?: if (task.parentId != null) "Subtask" else if (task.due == null && !task.someday) "Inbox" else "No project",
                    icon = if (project == null && area == null) NsIcons.Inbox else NsIcons.Folder,
                    leading = (project?.color ?: area?.color)?.let { col -> { Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { ColorDot(c.of(col), size = 10.dp) } } },
                    onClick = { sheet = NewSheet.Move },
                )
                NsListRow(
                    when {
                        task.someday -> "Someday"
                        task.due != null -> DateLabels.relative(task.due!!, today) + if (task.evening) " · evening" else ""
                        else -> "Add date"
                    },
                    icon = NsIcons.Calendar, labelColor = if (task.due == null && !task.someday) c.textSecondary else c.text,
                    value = task.due?.let { DateLabels.longDate(it) }, onClick = { sheet = NewSheet.Due },
                )
                NsListRow(task.dueTime?.let { DateLabels.time(it) } ?: "Add time", icon = NsIcons.Clock,
                    labelColor = if (task.dueTime == null) c.textSecondary else c.text, onClick = { sheet = NewSheet.Time })
                NsListRow(task.recurrence?.let { Recurrences.describe(it) } ?: "Repeat", icon = NsIcons.Repeat,
                    labelColor = if (task.recurrence == null) c.textSecondary else c.text, onClick = { sheet = NewSheet.Repeat })
                NsListRow(
                    if (task.reminders.isEmpty()) "Add reminder" else task.reminders.joinToString(", ") { com.muthukumar.northstar.domain.Reminders.describe(it, task, today) },
                    icon = if (task.reminders.isEmpty()) NsIcons.Bell else NsIcons.BellRing,
                    labelColor = if (task.reminders.isEmpty()) c.textSecondary else c.text, onClick = { askNotifications(); sheet = NewSheet.Reminders },
                )
                NsListRow(task.start?.let { "Starts " + DateLabels.relative(it, today) } ?: "Add start date", icon = NsIcons.Sunrise,
                    labelColor = if (task.start == null) c.textSecondary else c.text, onClick = { sheet = NewSheet.Start })
                NsListRow(task.deadline?.let { "Deadline " + DateLabels.relative(it, today) } ?: "Add deadline", icon = NsIcons.Flag,
                    labelColor = if (task.deadline == null) c.textSecondary else c.text, onClick = { sheet = NewSheet.Deadline })
            }
            // Priority inline: four chips instead of a sheet.
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NsIcon(NsIcons.Flag, tint = c.textSecondary, size = 20.dp)
                Spacer(Modifier.size(4.dp))
                listOf(1, 2, 3).forEach { p ->
                    NsChip("P$p", selected = task.priority == p, color = when (p) { 1 -> c.accentInk; 2 -> c.priority2; else -> c.priority3 },
                        onClick = { haptics.tick(); priority = Pick(if (task.priority == p) 4 else p) })
                }
            }
            if (task.tags.isNotEmpty()) FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                task.tags.forEach { NsChip("#$it", icon = NsIcons.Tag) }
            }
            NsSectionHeader(if (checklist.isEmpty()) "Checklist" else "Checklist · ${checklist.size}")
            checklist.forEach { item ->
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    NsIcon(NsIcons.Circle, tint = c.lineStrong, size = 16.dp)
                    Text(item.text, style = Ns.type.body, color = c.text, modifier = Modifier.weight(1f).padding(start = 14.dp))
                    NsIconButton(NsIcons.X, "Remove ${item.text}", { checklist = checklist - item }, tint = c.textTertiary)
                }
            }
            ChecklistAdd { checklist = checklist + ChecklistItem(model.newId(), it) }
            Spacer(Modifier.height(24.dp))
        }
        // Actions sit right above the keyboard.
        NsDivider()
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(hint(defaults, task, ui.snapshot.projects, today), style = Ns.type.footnote, color = c.textTertiary, modifier = Modifier.weight(1f), maxLines = 2)
            NsButton("Save & new", { save(another = true) }, kind = NsButtonKind.Secondary, small = true, enabled = canSave)
            NsButton("Save", { save(another = false) }, small = true, enabled = canSave)
        }
    }

    val dismiss = { sheet = NewSheet.None }
    when (sheet) {
        NewSheet.None -> Unit
        NewSheet.Due -> DateSheet("Due", task.due, today, allowSomeday = true, onDismiss = dismiss) { d, someday -> due = Pick(d to someday) }
        NewSheet.Time -> com.muthukumar.northstar.ui.sheets.TimeSheet("Time", task.dueTime, dismiss) { t ->
            time = Pick(t)
            if (t != null && task.due == null) due = Pick(today to false)
        }
        NewSheet.Repeat -> com.muthukumar.northstar.ui.sheets.RepeatSheet(task.recurrence, task.due, today, dismiss) { r -> repeat = Pick(r) }
        NewSheet.Reminders -> com.muthukumar.northstar.ui.sheets.ReminderSheet(task, today, settings?.defaultReminderTime ?: LocalTime.of(9, 0), dismiss) { list -> reminders = Pick(list) }
        NewSheet.Start -> DateSheet("Start", task.start, today, onDismiss = dismiss) { d, _ -> start = Pick(d) }
        NewSheet.Deadline -> DateSheet("Deadline", task.deadline, today, onDismiss = dismiss) { d, _ -> deadline = Pick(d) }
        NewSheet.Move -> Unit // shown as a full screen below; this screen keeps its unsaved state
    }
    androidx.compose.animation.AnimatedVisibility(
        sheet == NewSheet.Move,
        enter = androidx.compose.animation.slideInHorizontally(tween(300)) { it } + fadeIn(tween(150)),
        exit = androidx.compose.animation.slideOutHorizontally(tween(260)) { it } + fadeOut(tween(200)),
    ) {
        androidx.activity.compose.BackHandler { sheet = NewSheet.None }
        com.muthukumar.northstar.ui.sheets.MovePickerContent(model, task.projectId, task.areaId, task.sectionId,
            onBack = { sheet = NewSheet.None }) { p, a, s -> place = Pick(Triple(p, a, s)); sheet = NewSheet.None }
    }
}

@Composable
private fun ChecklistAdd(onAdd: (String) -> Unit) {
    val c = Ns.colors
    var text by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NsIcon(NsIcons.Plus, tint = c.textTertiary, size = 18.dp)
        Box(Modifier.weight(1f)) {
            if (text.isEmpty()) Text("Add checklist item", style = Ns.type.body, color = c.textTertiary)
            BasicTextField(
                text, { text = it.replace("\n", "") }, singleLine = true, textStyle = Ns.type.body.copy(color = c.text), cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, capitalization = KeyboardCapitalization.Sentences),
                keyboardActions = KeyboardActions(onNext = { if (text.isNotBlank()) { onAdd(text.trim()); text = "" } }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun hint(d: QuickAddDefaults, t: Task, projects: List<com.muthukumar.northstar.model.Project>, today: LocalDate) = when {
    d.parentId != null -> "Adds a subtask"
    t.projectId != null -> "Adds to " + (projects.firstOrNull { it.id == t.projectId }?.name ?: "project")
    t.someday -> "Goes to Someday"
    t.due == today -> "Adds to Today"
    t.due != null -> "Adds to " + DateLabels.longDate(t.due!!)
    t.areaId != null -> "Adds to its area"
    else -> "Goes to Inbox"
}

/** Colours recognised tokens in place (date → accent-ink, repeat → info, deadline → danger, …). */
@Composable
internal fun tokenTransformation(tokens: List<com.muthukumar.northstar.nlp.Token>): VisualTransformation {
    val c = Ns.colors
    return remember(tokens, c) {
        VisualTransformation { input ->
            val out = buildAnnotatedString {
                append(input.text)
                tokens.filter { it.end <= input.text.length }.forEach { t ->
                    val (fg, bg) = when (t.kind) {
                        TokenKind.Date, TokenKind.Time, TokenKind.Start -> c.accentInk to c.accentSoft
                        TokenKind.Repeat -> c.info to c.infoSoft
                        TokenKind.Deadline -> c.danger to c.dangerSoft
                        TokenKind.Priority -> c.accentInk to c.accentSoft
                        TokenKind.Destination -> c.projectMint to c.surface
                        TokenKind.Tag -> c.textSecondary to c.surface
                    }
                    addStyle(SpanStyle(color = fg, background = bg), t.start, t.end)
                }
            }
            TransformedText(out, OffsetMapping.Identity)
        }
    }
}
