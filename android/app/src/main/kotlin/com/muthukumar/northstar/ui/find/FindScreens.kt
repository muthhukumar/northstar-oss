package com.muthukumar.northstar.ui.find

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.design.components.NsButton
import com.muthukumar.northstar.design.components.NsButtonKind
import com.muthukumar.northstar.design.components.NsChip
import com.muthukumar.northstar.design.components.NsEmptyState
import com.muthukumar.northstar.design.components.NsHeader
import com.muthukumar.northstar.design.components.NsIcon
import com.muthukumar.northstar.design.components.NsIconButton
import com.muthukumar.northstar.design.components.NsSectionHeader
import com.muthukumar.northstar.design.components.NsSegmented
import com.muthukumar.northstar.design.components.NsSheetOption
import com.muthukumar.northstar.design.components.NsTextField
import com.muthukumar.northstar.design.components.rememberNsHaptics
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.design.tokens.NsRadius
import com.muthukumar.northstar.domain.FilterQuery
import com.muthukumar.northstar.model.SavedFilter
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.TaskStatus
import com.muthukumar.northstar.ui.Route
import com.muthukumar.northstar.ui.common.RowContext
import com.muthukumar.northstar.ui.common.taskItems
import com.muthukumar.northstar.ui.nav
import com.muthukumar.northstar.ui.organise.NameSheet
import com.muthukumar.northstar.ui.project.OptionsSheet
import com.muthukumar.northstar.ui.sheets.DateSheet
import java.time.LocalDate

private fun checkHandler(model: AppModel, nav: com.muthukumar.northstar.ui.AppNav): (Task, Boolean) -> Unit = { t, d ->
    val ch = model.setDone(t, d)
    if (d) nav.undoable("Completed", ch)
}

/** Where a task lives, for grouping search results the way the app is organised. */
private fun placeOf(t: Task, today: LocalDate): String = when {
    t.status == TaskStatus.Done || t.status == TaskStatus.Skipped -> "Logbook"
    t.someday -> "Someday"
    t.isInbox -> "Inbox"
    t.due != null && !t.due!!.isAfter(today) -> "Today"
    t.due != null -> "Upcoming"
    else -> "Anytime"
}
private val PLACES = listOf("Today", "Inbox", "Upcoming", "Anytime", "Someday", "Logbook")

private data class QuickChip(val label: String, val atom: String)
private val CHIPS = listOf(QuickChip("Has deadline", "has:deadline"), QuickChip("P1–P2", "p:>=p2"), QuickChip("No date", "no:date"), QuickChip("Completed", "is:done"))

// ---------------------------------------------------------------- F1 Search

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(model: AppModel, initial: String, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val nav = nav()
    val c = Ns.colors
    var text by rememberSaveable { mutableStateOf(initial) }
    var chips by rememberSaveable { mutableStateOf(listOf<String>()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val query = (listOf(text.trim()) + chips).filter { it.isNotEmpty() }.joinToString(" ")
    // Search is forgiving: if the text isn't a valid query, search it as plain words.
    val results = remember(query, ui, today) {
        if (query.isBlank()) emptyList() else {
            val ctx = model.filterContext()
            val node = runCatching { FilterQuery.parse(query) }.getOrElse { FilterQuery.Text(text.trim()) }
            // Search covers the Logbook too, so completed tasks are included; only Trash is left out.
            ui.snapshot.tasks.values.filter { t ->
                t.status != TaskStatus.Trashed && FilterQuery.matches(node, t, ctx)
            }.sortedWith(compareBy({ !it.isOpen }, { it.due ?: LocalDate.MAX }, { it.priority }))
        }
    }
    val grouped = remember(results) { results.groupBy { placeOf(it, today) } }
    val onCheck = checkHandler(model, nav)
    val motion = Ns.motion
    Column(Modifier.fillMaxSize().background(c.canvas)) {
        NsHeader("Search", large = false, onBack = nav::pop)
        Column(Modifier.padding(horizontal = 16.dp)) {
            SearchBox(text, { text = it }, focus)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CHIPS.forEach { chip ->
                    val on = chip.atom in chips
                    NsChip(chip.label, selected = on, onClick = { chips = if (on) chips - chip.atom else chips + chip.atom })
                }
            }
        }
        AnimatedContent(query.isBlank(), label = "search", transitionSpec = { motion.fadeThroughIn() togetherWith motion.fadeThroughOut() }) { blank ->
            if (blank) Column(Modifier.fillMaxSize().padding(contentPadding)) {
                NsEmptyState("Search everything", "Titles, notes, checklists and the Logbook. Filters work too: p:p1 due:<=7d @calls")
            } else LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
                item(key = "count") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (results.size == 1) "1 task" else "${results.size} tasks", style = Ns.type.footnote, color = c.textSecondary, modifier = Modifier.weight(1f))
                        NsButton("Save as filter", { nav.push(Route.FilterEdit(query = query)) }, kind = NsButtonKind.Ghost, small = true, icon = NsIcons.ListFilter)
                    }
                }
                if (results.isEmpty()) item(key = "none") {
                    Text("Nothing matches “$query”.", style = Ns.type.callout, color = c.textSecondary, modifier = Modifier.padding(16.dp))
                }
                PLACES.forEach { place ->
                    val list = grouped[place].orEmpty()
                    if (list.isNotEmpty()) {
                        item(key = "h-$place", contentType = "header") { NsSectionHeader(place, Modifier.animateItem(), trailing = list.size.toString()) }
                        taskItems(list, ui, today, RowContext(), { nav.openTask(it.id) }, onCheck, keyPrefix = "s-$place")
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchBox(value: String, onChange: (String) -> Unit, focus: FocusRequester) {
    val c = Ns.colors
    val shape = RoundedCornerShape(NsRadius.radiusMd)
    // Fixed height: typing (placeholder → text) and the clear button appearing must not change the box's size.
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(shape).background(c.surface).border(1.dp, c.line, shape).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NsIcon(NsIcons.Search, tint = c.textTertiary, size = 18.dp)
        Spacer(Modifier.width(10.dp))
        androidx.compose.foundation.layout.Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text("Tasks, notes, p:p1, @tag…", style = Ns.type.body, color = c.textTertiary, maxLines = 1)
            BasicTextField(
                value, onChange, Modifier.fillMaxWidth().focusRequester(focus),
                textStyle = Ns.type.body.copy(color = c.text), singleLine = true, cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Search),
            )
        }
        AnimatedVisibility(value.isNotEmpty(), enter = fadeIn(Ns.motion.fast()) + androidx.compose.animation.scaleIn(Ns.motion.snappy(), 0.6f), exit = fadeOut(Ns.motion.fast()) + androidx.compose.animation.scaleOut(Ns.motion.fast(), 0.6f)) {
            NsIconButton(NsIcons.X, "Clear", { onChange("") }, Modifier.size(40.dp))
        }
    }
}

// ---------------------------------------------------------------- C4 Filter results

@Composable
fun FilterScreen(model: AppModel, filterId: String, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val nav = nav()
    val c = Ns.colors
    val filter = ui.snapshot.filters.firstOrNull { it.id == filterId }
    if (filter == null) { com.muthukumar.northstar.ui.project.Missing("This filter was deleted."); return }
    val result = remember(filter, ui, today) { FilterQuery.run(filter.query, ui.snapshot.tasks.values, model.filterContext()) }
    var menu by remember { mutableStateOf(false) }
    val onCheck = checkHandler(model, nav)
    Column(Modifier.fillMaxSize().background(c.canvas)) {
        NsHeader(filter.name, subtitle = result.getOrNull()?.size?.let { if (it == 1) "1 task" else "$it tasks" }, onBack = nav::pop,
            actions = { NsIconButton(NsIcons.Ellipsis, "Filter options", { menu = true }) })
        QueryCard(filter.query) { nav.push(Route.FilterEdit(filter.id)) }
        val list = result.getOrNull()
        when {
            list == null -> Text(result.exceptionOrNull()?.message ?: "This query has an error.", style = Ns.type.callout, color = c.danger, modifier = Modifier.padding(16.dp))
            list.isEmpty() -> Column(Modifier.padding(contentPadding)) { NsEmptyState("Nothing matches right now", "Tasks show up here as soon as they fit the filter.") }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
                taskItems(list, ui, today, RowContext(), { nav.openTask(it.id) }, onCheck, keyPrefix = "f")
            }
        }
    }
    if (menu) OptionsSheet({ menu = false }) { close ->
        NsSheetOption("Edit filter", { close { nav.push(Route.FilterEdit(filter.id)) } }, icon = NsIcons.Pencil)
        NsSheetOption("Delete filter", { close { val undo = model.deleteFilter(filter); nav.pop(); nav.undoable("Filter deleted", undo) } }, icon = NsIcons.Trash2, tint = c.danger)
    }
}

/** The query in Geist Mono: you always know why a task is here. Tap to edit. */
@Composable
private fun QueryCard(query: String, onClick: () -> Unit) {
    val c = Ns.colors
    val shape = RoundedCornerShape(NsRadius.radiusMd)
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.lineSubtle, shape)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(query.ifBlank { "(everything open)" }, style = Ns.type.mono, color = c.textSecondary, modifier = Modifier.weight(1f))
        NsIcon(NsIcons.Pencil, tint = c.textTertiary, size = 16.dp)
    }
}

// ---------------------------------------------------------------- F2 Filter builder

private data class FieldSpec(val key: String, val label: String, val ops: List<Pair<String, String>>, val values: (AppModel) -> List<Pair<String, String>>)

private val dateOps = listOf("=" to "is on", "<=" to "is on or before", ">=" to "is on or after")
private val dateValues = listOf("today" to "today", "tomorrow" to "tomorrow", "7d" to "in 7 days", "14d" to "in 14 days", "30d" to "in 30 days",
    "overdue" to "overdue", "none" to "not set", "any" to "set")

private val SPECS = listOf(
    FieldSpec("priority", "Priority", listOf("=" to "is", ">=" to "is at least", "<=" to "is at most"), { listOf("p1" to "P1", "p2" to "P2", "p3" to "P3", "p4" to "P4") }),
    FieldSpec("due", "Due", dateOps, { dateValues }),
    FieldSpec("deadline", "Deadline", dateOps, { dateValues }),
    FieldSpec("start", "Start", dateOps, { dateValues }),
    FieldSpec("project", "Project or area", listOf("=" to "is", "!" to "is not"), { m ->
        val s = m.ui.value.snapshot
        (s.areas.map { it.name } + s.projects.filter { !it.completed }.map { it.name }).map { it to it }
    }),
    FieldSpec("tag", "Tag", listOf("=" to "is", "!" to "is not"), { m ->
        m.ui.value.snapshot.tasks.values.flatMap { it.tags }.distinct().sorted().map { it to "@$it" }
    }),
    FieldSpec("is", "Status", listOf("=" to "is", "!" to "is not"), {
        listOf("open" to "open", "done" to "done", "someday" to "someday", "repeating" to "repeating", "inbox" to "in the Inbox", "evening" to "this evening")
    }),
    FieldSpec("has", "Has", listOf("=" to "has", "!" to "doesn't have"), {
        listOf("deadline" to "a deadline", "reminder" to "a reminder", "notes" to "notes", "time" to "a time", "checklist" to "a checklist", "subtasks" to "subtasks")
    }),
    FieldSpec("text", "Text", listOf("=" to "contains", "!" to "doesn't contain"), { emptyList() }),
)

private fun specOf(c: FilterQuery.Condition) = SPECS.firstOrNull { it.key == c.field } ?: SPECS.first { it.key == "has" }

/** Operator shown for a condition: negation is modelled as the "!" operator in the builder. */
private fun opKey(c: FilterQuery.Condition) = if (c.negate) "!" else c.op

private sealed interface Picker {
    data class FieldP(val index: Int) : Picker
    data class OpP(val index: Int) : Picker
    data class ValueP(val index: Int) : Picker
    data class DateP(val index: Int) : Picker
    data class TextP(val index: Int) : Picker
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterBuilderScreen(model: AppModel, filterId: String?, seed: String, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val nav = nav()
    val c = Ns.colors
    val haptics = rememberNsHaptics()
    val existing = filterId?.let { id -> ui.snapshot.filters.firstOrNull { it.id == id } }
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var query by rememberSaveable { mutableStateOf(existing?.query ?: seed) }
    // The builder is derived from the text; edits in the builder write the text. One source of truth.
    val builder = remember(query) { FilterQuery.toBuilder(query) }
    val result = remember(query, ui, today) { FilterQuery.run(query, ui.snapshot.tasks.values, model.filterContext()) }
    var picker by remember { mutableStateOf<Picker?>(null) }

    fun update(b: FilterQuery.Builder) { query = b.toText() }
    fun setCondition(i: Int, cond: FilterQuery.Condition) { builder?.let { b -> update(b.copy(conditions = b.conditions.toMutableList().also { it[i] = cond })) } }

    Column(Modifier.fillMaxSize().background(c.canvas)) {
        NsHeader(if (existing == null) "New filter" else "Edit filter", large = false, onBack = nav::pop)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
            item(key = "name") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    NsTextField(name, { name = it }, label = "Name", placeholder = "e.g. P1 this week", imeAction = ImeAction.Done)
                }
            }
            item(key = "builder") {
                AnimatedContent(builder != null, label = "builder") { visual ->
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (visual && builder != null) {
                            if (builder.conditions.size > 1) NsSegmented(listOf("Match all", "Match any"), if (builder.any) 1 else 0, { update(builder.copy(any = it == 1)) }, Modifier.fillMaxWidth())
                            builder.conditions.forEachIndexed { i, cond ->
                                ConditionRow(cond,
                                    onField = { picker = Picker.FieldP(i) }, onOp = { picker = Picker.OpP(i) },
                                    onValue = { picker = when (cond.field) { "text" -> Picker.TextP(i); else -> Picker.ValueP(i) } },
                                    onRemove = { haptics.tick(); update(builder.copy(conditions = builder.conditions.filterIndexed { j, _ -> j != i })) })
                            }
                            NsButton("Add condition", {
                                update(builder.copy(conditions = builder.conditions + FilterQuery.Condition("priority", "=", "p1")))
                            }, kind = NsButtonKind.Ghost, small = true, icon = NsIcons.Plus)
                        } else {
                            Text("This query uses groups, so edit it as text below.", style = Ns.type.footnote, color = c.textSecondary)
                        }
                    }
                }
            }
            item(key = "query") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text("Query", style = Ns.type.caption, color = c.textSecondary, modifier = Modifier.padding(bottom = 6.dp))
                    val shape = RoundedCornerShape(NsRadius.radiusMd)
                    BasicTextField(
                        query, { query = it },
                        Modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, if (result.isFailure) c.danger else c.line, shape).padding(12.dp),
                        textStyle = Ns.type.mono.copy(color = c.text), cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                    )
                    val err = result.exceptionOrNull()
                    AnimatedVisibility(err != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                        Text(err?.message.orEmpty(), style = Ns.type.footnote, color = c.danger, modifier = Modifier.padding(top = 6.dp))
                    }
                    Text("Fields: p:p1 · due:<=7d · deadline:any · @tag · #project · is:done · has:reminder · no:date · -word · OR · ( )",
                        style = Ns.type.footnote, color = c.textTertiary, modifier = Modifier.padding(top = 8.dp))
                }
            }
            item(key = "save") {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    AnimatedContent(result.getOrNull()?.size, label = "count") { n ->
                        Text(when (n) { null -> "Fix the query to see matches"; 1 -> "1 task matches"; else -> "$n tasks match" },
                            style = Ns.type.footnote, color = c.textSecondary)
                    }
                    Spacer(Modifier.weight(1f))
                    if (existing != null) NsButton("Delete", {
                        val undo = model.deleteFilter(existing); nav.pop(); nav.pop(); nav.undoable("Filter deleted", undo)
                    }, kind = NsButtonKind.Ghost, small = true)
                    Spacer(Modifier.width(8.dp))
                    NsButton("Save filter", {
                        haptics.saved()
                        val f = (existing ?: SavedFilter(model.newId(), "", "", order = System.currentTimeMillis().toDouble())).copy(name = name.trim(), query = query.trim())
                        model.saveFilter(f)
                        nav.pop()
                        if (existing == null) nav.push(Route.Filter(f.id))
                    }, enabled = name.isNotBlank() && result.isSuccess)
                }
            }
            item(key = "preview-h") { NsSectionHeader("Preview") }
            result.getOrNull()?.take(30)?.let { list ->
                taskItems(list, ui, today, RowContext(), { nav.openTask(it.id) }, checkHandler(model, nav), keyPrefix = "pv")
            }
        }
    }

    val b = builder
    when (val p = picker) {
        null -> Unit
        is Picker.FieldP -> OptionsSheet({ picker = null }) { close ->
            SPECS.forEach { spec ->
                NsSheetOption(spec.label, { close {
                    val v = spec.values(model).firstOrNull()?.first ?: ""
                    if (spec.key == "text") { setCondition(p.index, FilterQuery.Condition("text", value = "word")); picker = Picker.TextP(p.index) }
                    else setCondition(p.index, FilterQuery.Condition(spec.key, "=", v))
                } }, selected = b?.conditions?.getOrNull(p.index)?.field == spec.key)
            }
        }
        is Picker.OpP -> {
            val cond = b?.conditions?.getOrNull(p.index)
            if (cond != null) OptionsSheet({ picker = null }) { close ->
                specOf(cond).ops.forEach { (key, label) ->
                    NsSheetOption(label, { close {
                        setCondition(p.index, if (key == "!") cond.copy(op = "=", negate = true) else cond.copy(op = key, negate = false))
                    } }, selected = opKey(cond) == key)
                }
            }
        }
        is Picker.ValueP -> {
            val cond = b?.conditions?.getOrNull(p.index)
            if (cond != null) OptionsSheet({ picker = null }) { close ->
                val values = specOf(cond).values(model)
                if (values.isEmpty()) Text("Nothing to choose yet.", style = Ns.type.callout, color = c.textSecondary, modifier = Modifier.padding(8.dp))
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    values.forEach { (key, label) ->
                        NsSheetOption(label, { close { setCondition(p.index, cond.copy(value = key)) } }, selected = cond.value == key)
                    }
                    if (cond.field in setOf("due", "deadline", "start")) NsSheetOption("Pick a date…", { close { picker = Picker.DateP(p.index) } }, icon = NsIcons.Calendar)
                }
            }
        }
        is Picker.DateP -> {
            val cond = b?.conditions?.getOrNull(p.index)
            if (cond != null) DateSheet("Date", null, today, onDismiss = { picker = null }) { d, _ -> if (d != null) setCondition(p.index, cond.copy(value = d.toString())) }
        }
        is Picker.TextP -> {
            val cond = b?.conditions?.getOrNull(p.index)
            if (cond != null) NameSheet("Contains", if (cond.value == "word") "" else cond.value, "Word or phrase", "Set", { picker = null }) { v ->
                setCondition(p.index, cond.copy(value = v))
            }
        }
    }
}

/** Three tappable pills: field → operator → value, and a remove button. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConditionRow(cond: FilterQuery.Condition, onField: () -> Unit, onOp: () -> Unit, onValue: () -> Unit, onRemove: () -> Unit) {
    val c = Ns.colors
    val spec = specOf(cond)
    val opLabel = spec.ops.firstOrNull { it.first == opKey(cond) }?.second ?: cond.op
    val valueLabel = cond.value.let { v ->
        when (cond.field) {
            "priority" -> v.uppercase()
            "tag" -> "@$v"
            "text" -> "“$v”"
            "due", "deadline", "start" -> dateValues.firstOrNull { it.first == v }?.second ?: v
            else -> v
        }
    }
    val shape = RoundedCornerShape(NsRadius.radiusMd)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.lineSubtle, shape).padding(start = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            NsChip(spec.label, onClick = onField)
            NsChip(opLabel, onClick = onOp)
            NsChip(valueLabel, selected = true, onClick = onValue)
        }
        NsIconButton(NsIcons.X, "Remove condition", onRemove)
    }
}
