package com.muthukumar.northstar.ui.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.design.components.ColorDot
import com.muthukumar.northstar.design.components.NorthStarGlyph
import com.muthukumar.northstar.design.components.NsChip
import com.muthukumar.northstar.design.components.NsHeader
import com.muthukumar.northstar.design.components.NsIcon
import com.muthukumar.northstar.design.components.NsIconButton
import com.muthukumar.northstar.design.components.NsListRow
import com.muthukumar.northstar.design.components.NsSectionHeader
import com.muthukumar.northstar.design.components.TaskCheck
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.design.tokens.NsRadius
import com.muthukumar.northstar.domain.DateLabels
import com.muthukumar.northstar.domain.Recurrences
import com.muthukumar.northstar.domain.daysUntil
import com.muthukumar.northstar.domain.subtasks
import com.muthukumar.northstar.model.ChecklistItem
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.TaskStatus
import com.muthukumar.northstar.ui.QuickAddDefaults
import com.muthukumar.northstar.ui.common.RowContext
import com.muthukumar.northstar.ui.common.of
import com.muthukumar.northstar.ui.common.TaskItem
import com.muthukumar.northstar.ui.nav
import com.muthukumar.northstar.ui.project.Missing
import com.muthukumar.northstar.ui.sheets.DateSheet
import com.muthukumar.northstar.ui.sheets.PrioritySheet
import com.muthukumar.northstar.ui.sheets.TaskMenuSheet
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class DetailSheet { None, Date, Start, Deadline, Priority, Move, Menu, Time, Repeat, Reminders }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskDetailScreen(model: AppModel, taskId: String, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val nav = nav()
    val c = Ns.colors
    val task = ui.viewTasks.firstOrNull { it.id == taskId }
    if (task == null) { Missing("This task was deleted."); return }
    val latest by rememberUpdatedState(task)
    val done = task.status == TaskStatus.Done || task.id in ui.holdingIds
    var sheet by remember { mutableStateOf(DetailSheet.None) }
    val settings by model.settings.collectAsStateWithLifecycle()
    val reminderTime = settings?.defaultReminderTime ?: java.time.LocalTime.of(9, 0)
    // A date change on a repeating task waits here until the user picks "this one" or "this and future".
    var pendingDate by remember { mutableStateOf<Task?>(null) }
    val askNotifications = com.muthukumar.northstar.ui.common.rememberNotificationPermission()

    fun save(after: Task, what: String = "Edited") { model.edit(latest, after, what) }
    fun saveDate(after: Task) {
        val rule = latest.recurrence
        if (rule != null && after.due != latest.due && latest.due != null && after.due != null) pendingDate = after
        else save(after, "Date changed")
    }

    // Everything arrives with the screen's own slide; a second, delayed reveal fought that motion.
    val shown = true

    Column(Modifier.fillMaxSize().background(c.canvas)) {
        NsHeader("", large = false, onBack = nav::pop, actions = {
            NsIconButton(NsIcons.Ellipsis, "More", { sheet = DetailSheet.Menu })
        })
        LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
            item(key = "title") {
                Row(Modifier.fillMaxWidth().padding(start = 3.dp, end = 16.dp, top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.Top) {
                    if (task.status == TaskStatus.Trashed) Box(Modifier.size(48.dp)) else
                        TaskCheck(done, { d -> val ch = model.setDone(task, d); if (d) nav.undoable("Completed", ch) }, Modifier.offset(y = (-7).dp), priority = task.priority)
                    Box(Modifier.weight(1f)) { TitleField(task.title, done) { typed ->
                        // #project, @tag and !p1 typed into the title are picked up like in New task; other words stay.
                        val norm = { n: String -> n.lowercase().replace(Regex("[\\s_-]+"), "") }
                        val parsed = com.muthukumar.northstar.nlp.QuickAddParser(today) { n ->
                            ui.snapshot.projects.any { norm(it.name) == norm(n) } || ui.snapshot.areas.any { norm(it.name) == norm(n) }
                        }.parse(typed)
                        val kinds = setOf(com.muthukumar.northstar.nlp.TokenKind.Tag, com.muthukumar.northstar.nlp.TokenKind.Destination, com.muthukumar.northstar.nlp.TokenKind.Priority)
                        val used = parsed.tokens.filter { it.kind in kinds }
                        if (used.isEmpty()) { save(latest.copy(title = typed), "Renamed"); typed } else {
                            val sb = StringBuilder(typed)
                            used.sortedByDescending { it.start }.forEach { sb.delete(it.start, it.end) }
                            val clean = sb.toString().replace(Regex("\\s{2,}"), " ").trim().ifBlank { typed }
                            val dp = parsed.destination?.let { d -> ui.snapshot.projects.firstOrNull { norm(it.name) == norm(d) } }
                            val da = if (dp == null) parsed.destination?.let { d -> ui.snapshot.areas.firstOrNull { norm(it.name) == norm(d) } } else null
                            var t = latest.copy(title = clean, tags = (latest.tags + parsed.tags).distinct())
                            if (parsed.priority != null) t = t.copy(priority = parsed.priority!!)
                            if (dp != null) t = t.copy(projectId = dp.id, areaId = dp.areaId, sectionId = null)
                            else if (da != null) t = t.copy(projectId = null, areaId = da.id, sectionId = null)
                            save(t, "Edited")
                            clean
                        }
                    } }
                    com.muthukumar.northstar.domain.Links.titleLink(task.title)?.let { url ->
                        com.muthukumar.northstar.ui.common.OpenLinkButton(url, Modifier.offset(x = 12.dp, y = (-6).dp))
                    }
                }
            }
            item(key = "chips") {
                AnimatedVisibility(shown, enter = fadeIn(Ns.motion.enter()) + slideInVertically(Ns.motion.gentle()) { it / 4 }) {
                    FlowRow(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (task.northStarOn == today) NsChip("North star", leading = { NorthStarGlyph(size = 14.dp) }, color = c.accentInk, onClick = { model.toggleNorthStar(latest) })
                        val due = task.due
                        if (task.someday) NsChip("Someday", icon = NsIcons.Archive, onClick = { sheet = DetailSheet.Date })
                        else if (due != null) {
                            val diff = daysUntil(today, due)
                            NsChip(
                                DateLabels.relative(due, today) + (task.dueTime?.let { " " + DateLabels.time(it) } ?: "") + if (task.evening) " · evening" else "",
                                icon = NsIcons.Calendar, color = if (diff < 0) c.danger else if (diff == 0L) c.accentInk else null,
                                onClick = { sheet = DetailSheet.Date },
                            )
                        } else NsChip("Add date", icon = NsIcons.CalendarPlus, onClick = { sheet = DetailSheet.Date })
                        task.recurrence?.let { NsChip(Recurrences.describe(it), icon = NsIcons.Repeat, onClick = { sheet = DetailSheet.Repeat }) }
                        val project = task.projectId?.let { id -> ui.snapshot.projects.firstOrNull { it.id == id } }
                        val area = task.areaId?.let { id -> ui.snapshot.areas.firstOrNull { it.id == id } }
                        when {
                            project != null -> NsChip(project.name, leading = { ColorDot(c.of(project.color)) }, onClick = { sheet = DetailSheet.Move })
                            area != null -> NsChip(area.name, leading = { ColorDot(c.of(area.color)) }, onClick = { sheet = DetailSheet.Move })
                            else -> NsChip("Inbox", icon = NsIcons.Inbox, onClick = { sheet = DetailSheet.Move })
                        }
                        NsChip(if (task.priority == 4) "Priority" else "P${task.priority}", icon = NsIcons.Flag,
                            color = when (task.priority) { 1 -> c.accentInk; 2 -> c.priority2; else -> null }, onClick = { sheet = DetailSheet.Priority })
                        task.tags.forEach { NsChip("#$it", icon = NsIcons.Tag) }
                    }
                }
            }
            item(key = "rows") {
                AnimatedVisibility(shown, enter = fadeIn(Ns.motion.enter())) {
                    Column {
                        if (task.due != null && !task.someday) NsListRow(
                            task.dueTime?.let { "At " + DateLabels.time(it) } ?: "Add time", icon = NsIcons.Clock,
                            labelColor = if (task.dueTime == null) c.textSecondary else c.text, onClick = { sheet = DetailSheet.Time },
                        )
                        NsListRow(
                            task.recurrence?.let { Recurrences.describe(it) } ?: "Repeat", icon = NsIcons.Repeat,
                            labelColor = if (task.recurrence == null) c.textSecondary else c.text, onClick = { sheet = DetailSheet.Repeat },
                        )
                        NsListRow(
                            if (task.reminders.isEmpty()) "Add reminder" else task.reminders.joinToString(", ") { com.muthukumar.northstar.domain.Reminders.describe(it, task, today) },
                            icon = if (task.reminders.isEmpty()) NsIcons.Bell else NsIcons.BellRing,
                            iconTint = if (task.reminders.isEmpty()) c.textSecondary else c.accentInk,
                            labelColor = if (task.reminders.isEmpty()) c.textSecondary else c.text,
                            onClick = { askNotifications(); sheet = DetailSheet.Reminders },
                        )
                        val start = task.start
                        NsListRow(
                            if (start == null) "Add start date" else "Starts " + DateLabels.relative(start, today), icon = NsIcons.Sunrise,
                            labelColor = if (start == null) c.textSecondary else c.text, onClick = { sheet = DetailSheet.Start },
                        )
                        val dl = task.deadline
                        NsListRow(
                            if (dl == null) "Add deadline" else "Deadline " + DateLabels.relative(dl, today) + " · " + DateLabels.deadline(dl, today), icon = NsIcons.Flag,
                            iconTint = if (dl != null && daysUntil(today, dl) < 0) c.danger else c.textSecondary,
                            labelColor = if (dl == null) c.textSecondary else c.text, onClick = { sheet = DetailSheet.Deadline },
                        )
                        NotesField(task.notes) { save(latest.copy(notes = it), "Notes edited") }
                    }
                }
            }
            // Subtasks
            val subs = subtasks(ui.viewTasks, task.id)
            if (task.parentId == null) {
                item(key = "h-sub") {
                    NsSectionHeader(
                        if (subs.isEmpty()) "Subtasks" else "Subtasks · ${subs.count { it.isDone }} of ${subs.size}",
                        action = "Add", onAction = { nav.quickAdd(QuickAddDefaults(parentId = task.id, projectId = task.projectId, areaId = task.areaId)) },
                    )
                }
                items(subs, key = { "sub-" + it.id }) { s ->
                    TaskItem(s, ui, today, RowContext(showProject = false), { nav.openTask(it.id) }, { t, d -> model.setDone(t, d) })
                }
            }
            // Checklist
            item(key = "h-check") {
                NsSectionHeader(if (task.checklist.isEmpty()) "Checklist" else "Checklist · ${task.checklist.count { it.done }} of ${task.checklist.size}")
            }
            items(task.checklist, key = { "cl-" + it.id }) { item ->
                ChecklistRow(item, Modifier.animateItem(),
                    onToggle = { d -> save(latest.copy(checklist = latest.checklist.map { if (it.id == item.id) it.copy(done = d) else it }), "Checklist updated") },
                    onRemove = { save(latest.copy(checklist = latest.checklist.filter { it.id != item.id }), "Checklist updated") })
            }
            item(key = "cl-add") {
                AddLine("Add checklist item") { text ->
                    save(latest.copy(checklist = latest.checklist + ChecklistItem(model.ops.newId(), text)), "Checklist updated")
                }
            }
            // Attachments
            item(key = "h-att") {
                NsSectionHeader(if (task.attachments.isEmpty()) "Attachments" else "Attachments · ${task.attachments.size}")
            }
            items(task.attachments, key = { "att-" + it.id }) { a -> AttachmentRow(model, task, a, nav, Modifier.animateItem()) }
            item(key = "att-add") {
                val pick = rememberAttachPicker(model, { latest }, nav)
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = pick).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NsIcon(NsIcons.Paperclip, tint = c.textTertiary, size = 18.dp)
                    Text("Add file", style = Ns.type.body, color = c.textTertiary)
                }
            }
            // Activity
            if (task.activity.isNotEmpty()) {
                item(key = "h-act") { NsSectionHeader("Activity") }
                items(task.activity.reversed().take(20), key = { "act-" + it.at.toEpochMilli() + it.text }) { a -> ActivityRow(a.text, a.at, a.device) }
            }
        }
    }

    pendingDate?.let { after ->
        com.muthukumar.northstar.ui.sheets.ScopeSheet({ pendingDate = null }) { thisOnly ->
            val rule = after.recurrence!!
            val anchored = if (thisOnly) rule.copy(anchor = rule.anchor ?: latest.due) else rule.copy(anchor = null)
            save(after.copy(recurrence = anchored), if (thisOnly) "Moved this occurrence" else "Moved the series")
        }
    }
    when (sheet) {
        DetailSheet.None -> Unit
        DetailSheet.Date -> DateSheet("Due", task.due, today, allowSomeday = true, onDismiss = { sheet = DetailSheet.None }) { d, someday ->
            saveDate(latest.copy(due = d, someday = someday, evening = if (d == null) false else latest.evening, dueTime = if (d == null) null else latest.dueTime))
        }
        DetailSheet.Time -> com.muthukumar.northstar.ui.sheets.TimeSheet("Time", task.dueTime, { sheet = DetailSheet.None }) { t ->
            // A time later than the evening start moves it into "This evening".
            val evening = t != null && settings?.eveningStarts?.let { !t.isBefore(it) } == true
            save(latest.copy(dueTime = t, evening = if (t == null) latest.evening else evening), if (t == null) "Time removed" else "Time set")
        }
        DetailSheet.Repeat -> com.muthukumar.northstar.ui.sheets.RepeatSheet(task.recurrence, task.due, today, { sheet = DetailSheet.None }) { r ->
            save(latest.copy(recurrence = r, due = latest.due ?: if (r != null) today else null), if (r == null) "Stopped repeating" else "Repeats " + Recurrences.describe(r).replaceFirstChar { it.lowercase() })
        }
        DetailSheet.Reminders -> com.muthukumar.northstar.ui.sheets.ReminderSheet(task, today, reminderTime, { sheet = DetailSheet.None }) { list ->
            save(latest.copy(reminders = list, snoozedUntil = null), "Reminders changed")
        }
        DetailSheet.Start -> DateSheet("Start", task.start, today, onDismiss = { sheet = DetailSheet.None }) { d, _ -> save(latest.copy(start = d), "Start date changed") }
        DetailSheet.Deadline -> DateSheet("Deadline", task.deadline, today, onDismiss = { sheet = DetailSheet.None }) { d, _ -> save(latest.copy(deadline = d), "Deadline changed") }
        DetailSheet.Priority -> PrioritySheet(task.priority, { sheet = DetailSheet.None }) { save(latest.copy(priority = it), "Priority changed") }
        DetailSheet.Move -> androidx.compose.runtime.LaunchedEffect(Unit) {
            sheet = DetailSheet.None
            com.muthukumar.northstar.ui.sheets.pickPlace(model, nav, latest.projectId, latest.areaId, latest.sectionId) { p, a, s ->
                save(latest.copy(projectId = p, areaId = a, sectionId = s), "Moved")
            }
        }
        DetailSheet.Menu -> TaskMenuSheet(
            isNorthStar = task.northStarOn == today,
            trashed = task.status == TaskStatus.Trashed,
            onDismiss = { sheet = DetailSheet.None },
            onNorthStar = { model.toggleNorthStar(latest) },
            onSomeday = { save(latest.copy(someday = !latest.someday, due = if (!latest.someday) null else latest.due), "Moved to Someday") },
            onSkip = if (task.recurrence != null) ({ nav.undoable("Skipped", model.skip(latest)); nav.pop() }) else null,
            onDelete = { val ch = model.trash(latest); nav.pop(); nav.undoable("Deleted", ch) },
            onRestore = { nav.undoable("Restored", model.restore(latest)) },
            onDeleteForever = { model.deleteForever(latest); nav.pop() },
        )
    }
}

@Composable
private fun TitleField(title: String, done: Boolean, onCommit: (String) -> String) {
    val c = Ns.colors
    var text by remember(title) { mutableStateOf(title) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    // onCommit returns the title that was saved: #project, @tag and !p tokens are taken out of it, and when the saved
    // title equals the old one (only tokens were added) remember(title) would not reset, so the tokens stayed on screen.
    val commit by rememberUpdatedState { if (text.isNotBlank() && text != title) text = onCommit(text.trim()) }
    LaunchedEffect(focused) { if (!focused) commit() }
    DisposableEffect(Unit) { onDispose { commit() } }
    BasicTextField(
        text, { text = it.replace("\n", "") },
        textStyle = Ns.type.title1.copy(color = if (done) c.textTertiary else c.text, textDecoration = if (done) TextDecoration.LineThrough else null),
        cursorBrush = SolidColor(c.accent), interactionSource = interaction,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { commit(); focus.clearFocus() }),
        modifier = Modifier.fillMaxWidth().padding(top = 0.dp),
    )
}

@Composable
private fun NotesField(notes: String, onCommit: (String) -> Unit) {
    val c = Ns.colors
    var editing by remember { mutableStateOf(false) }
    var text by remember(notes) { mutableStateOf(notes) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val commit by rememberUpdatedState { if (text != notes) onCommit(text) }
    val requester = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(focused) { if (!focused && editing) { commit(); editing = false } }
    LaunchedEffect(editing) { if (editing) runCatching { requester.requestFocus() } }
    DisposableEffect(Unit) { onDispose { commit() } }
    Box(
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().heightIn(min = 52.dp)
            .clip(RoundedCornerShape(NsRadius.radiusMd)).background(c.surface)
            .clickable(enabled = !editing) { editing = true }.padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        if (editing) {
            BasicTextField(
                text, { text = it }, textStyle = Ns.type.body.copy(color = c.text), cursorBrush = SolidColor(c.accent),
                interactionSource = interaction, modifier = Modifier.fillMaxWidth().focusRequester(requester),
            )
        } else if (notes.isBlank()) {
            Text("Notes", style = Ns.type.body, color = c.textTertiary)
        } else {
            Text(markdown(notes, c.text, c.info), style = Ns.type.body, color = c.text)
        }
    }
}


/**
 * Tiny Markdown subset: **bold**, *italic*, `- ` bullets, `[ ] `/`[x] ` items, `[label](url)` and bare links.
 * Links are real [LinkAnnotation.Url]s, so tapping one opens it (and doesn't start editing the notes).
 */
fun markdown(src: String, text: Color, link: Color) = buildAnnotatedString {
    val linkStyle = androidx.compose.ui.text.TextLinkStyles(
        style = SpanStyle(color = link, textDecoration = TextDecoration.Underline),
        pressedStyle = SpanStyle(color = link, textDecoration = TextDecoration.Underline, background = link.copy(alpha = 0.16f)),
    )
    fun linkTo(url: String, label: String) {
        val href = if (url.startsWith("www.", ignoreCase = true)) "https://$url" else url
        withLink(androidx.compose.ui.text.LinkAnnotation.Url(href, linkStyle)) { append(label) }
    }
    src.lines().forEachIndexed { i, raw ->
        if (i > 0) append("\n")
        var line = raw
        when {
            line.startsWith("- ") || line.startsWith("* ") -> { append("•  "); line = line.drop(2) }
            line.startsWith("[ ] ") -> { append("○  "); line = line.drop(4) }
            line.startsWith("[x] ", ignoreCase = true) -> { append("●  "); line = line.drop(4) }
        }
        val re = Regex("""\[([^\]]+)]\(((?:https?://|www\.)[^)\s]+)\)|\*\*(.+?)\*\*|\*(.+?)\*|((?:https?://|www\.)\S+)""", RegexOption.IGNORE_CASE)
        var last = 0
        for (m in re.findAll(line)) {
            append(line.substring(last, m.range.first))
            when {
                m.groups[1] != null -> linkTo(m.groups[2]!!.value, m.groups[1]!!.value)
                m.groups[3] != null -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(m.groups[3]!!.value) }
                m.groups[4] != null -> withStyle(SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)) { append(m.groups[4]!!.value) }
                else -> {
                    // Sentence punctuation after a bare link isn't part of it.
                    val url = m.value.trimEnd('.', ',', ';', ':', '!', '?', ')', '"', '\'')
                    linkTo(url, url)
                    append(m.value.substring(url.length))
                }
            }
            last = m.range.last + 1
        }
        append(line.substring(last))
    }
}

@Composable
private fun ChecklistRow(item: ChecklistItem, modifier: Modifier, onToggle: (Boolean) -> Unit, onRemove: () -> Unit) {
    val c = Ns.colors
    Row(modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 3.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TaskCheck(item.done, onToggle, square = true, contentDescription = item.text)
        Text(
            item.text, style = Ns.type.body, color = if (item.done) c.textTertiary else c.text,
            textDecoration = if (item.done) TextDecoration.LineThrough else null, modifier = Modifier.weight(1f),
        )
        NsIconButton(NsIcons.X, "Remove ${item.text}", onRemove, tint = c.textTertiary)
    }
}

@Composable
private fun AddLine(placeholder: String, onAdd: (String) -> Unit) {
    val c = Ns.colors
    var text by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NsIcon(NsIcons.Plus, tint = c.textTertiary, size = 18.dp)
        Box(Modifier.weight(1f)) {
            if (text.isEmpty()) Text(placeholder, style = Ns.type.body, color = c.textTertiary)
            BasicTextField(
                text, { text = it.replace("\n", "") }, singleLine = true, textStyle = Ns.type.body.copy(color = c.text), cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) { onAdd(text.trim()); text = "" } }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ActivityRow(text: String, at: java.time.Instant, device: String) {
    val c = Ns.colors
    val when_ = remember(at) { at.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM, H:mm", Locale.ENGLISH)) }
    Row(Modifier.fillMaxWidth().padding(start = 17.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)) {
        Box(Modifier.padding(top = 7.dp, end = 8.dp).size(5.dp).clip(CircleShape).background(c.lineStrong))
        Column {
            Text(text, style = Ns.type.callout, color = c.text)
            Text("$when_ · $device", style = Ns.type.caption, color = c.textTertiary)
        }
    }
}
