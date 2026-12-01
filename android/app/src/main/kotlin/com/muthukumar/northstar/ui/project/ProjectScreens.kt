package com.muthukumar.northstar.ui.project

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import com.muthukumar.northstar.design.components.NsCrossfade
import com.muthukumar.northstar.design.components.NsIconButton
import com.muthukumar.northstar.design.components.NsSegmented
import com.muthukumar.northstar.design.components.NsSheet
import com.muthukumar.northstar.design.components.NsSheetOption
import com.muthukumar.northstar.design.components.TaskRow
import com.muthukumar.northstar.design.tokens.NsRadius
import com.muthukumar.northstar.model.Layout
import com.muthukumar.northstar.model.Section
import com.muthukumar.northstar.ui.common.ReorderSpec
import com.muthukumar.northstar.ui.common.rememberReorderState
import com.muthukumar.northstar.ui.common.taskMeta
import com.muthukumar.northstar.ui.organise.AreaEditorSheet
import com.muthukumar.northstar.ui.organise.NameSheet
import com.muthukumar.northstar.ui.organise.ProjectEditorSheet
import com.muthukumar.northstar.ui.sheets.MonthGrid
import kotlinx.coroutines.launch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.design.components.ColorDot
import com.muthukumar.northstar.design.components.NsButton
import com.muthukumar.northstar.design.components.NsButtonKind
import com.muthukumar.northstar.design.components.NsEmptyState
import com.muthukumar.northstar.design.components.NsHeader
import com.muthukumar.northstar.design.components.NsListRow
import com.muthukumar.northstar.design.components.NsProgressRing
import com.muthukumar.northstar.design.components.NsSectionHeader
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.domain.DateLabels
import com.muthukumar.northstar.domain.projectProgress
import com.muthukumar.northstar.domain.projectView
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.TaskStatus
import com.muthukumar.northstar.ui.QuickAddDefaults
import com.muthukumar.northstar.ui.Route
import com.muthukumar.northstar.ui.common.RowContext
import com.muthukumar.northstar.ui.common.of
import com.muthukumar.northstar.ui.common.taskItems
import com.muthukumar.northstar.ui.nav

private enum class ProjectSheet { None, Menu, Edit, AddSection }

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ProjectScreen(model: AppModel, projectId: String, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val nav = nav()
    val project = ui.snapshot.projects.firstOrNull { it.id == projectId }
    if (project == null) { Missing("This project was deleted."); return }
    val sections = remember(ui, project) { projectView(ui.viewTasks, project) }
    val (done, total) = remember(ui) { projectProgress(ui.snapshot.tasks.values, project.id) }
    val onCheck: (Task, Boolean) -> Unit = { t, d -> val ch = model.setDone(t, d); if (d) nav.undoable("Completed", ch) }
    var sheet by remember { mutableStateOf(ProjectSheet.None) }
    var sectionMenu by remember { mutableStateOf<Section?>(null) }
    var renameSection by remember { mutableStateOf<Section?>(null) }
    var fillSection by remember { mutableStateOf<Section?>(null) }
    val listState = rememberLazyListState()
    val reorder = rememberReorderState(listState) { _, ids -> model.reorder(ids, today = false) }
    val subtitle = listOfNotNull(
        if (total > 0) "$done of $total done" else null,
        project.deadline?.let { "Deadline " + DateLabels.relative(it, today) },
        if (project.completed) "Completed" else null,
    ).joinToString(" · ").ifEmpty { null }
    Column(Modifier.fillMaxSize().background(Ns.colors.canvas)) {
        NsHeader(
            project.name, subtitle = subtitle, onBack = nav::pop,
            leading = { NsProgressRing(if (total == 0) 0f else done.toFloat() / total) { ColorDot(Ns.colors.of(project.color), size = 10.dp) } },
            actions = { NsIconButton(NsIcons.Ellipsis, "Project options", { sheet = ProjectSheet.Menu }) },
        )
        NsSegmented(listOf("List", "Board", "Calendar"), project.layout.ordinal, { i -> model.saveProject(project.copy(layout = Layout.entries[i])) },
            Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp).fillMaxWidth())
        NsCrossfade(project.layout, Modifier.fillMaxSize()) { layout ->
            when (layout) {
                Layout.List -> LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
                    if (project.notes.isNotBlank()) item(key = "notes") {
                        Text(project.notes, style = Ns.type.callout, color = Ns.colors.textSecondary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    }
                    sections.forEach { (section, tasks) ->
                        if (section != null) item(key = "s-" + section.id, contentType = "header") {
                            NsSectionHeader(section.name, Modifier.animateItem(), trailing = tasks.size.takeIf { it > 0 }?.toString(), action = "•••", onAction = { sectionMenu = section })
                        }
                        val group = section?.id ?: "loose"
                        taskItems(tasks, ui, today, RowContext(showProject = false), { nav.openTask(it.id) }, onCheck, reorder = ReorderSpec(reorder, "p-$group"))
                        if (section != null && tasks.isEmpty()) item(key = "empty-" + section.id) {
                            Text("Nothing here yet", style = Ns.type.footnote, color = Ns.colors.textTertiary, modifier = Modifier.animateItem().padding(horizontal = 16.dp, vertical = 8.dp))
                        }
                    }
                    if (sections.all { it.second.isEmpty() } && project.sections.isEmpty()) item(key = "empty") {
                        Text("No tasks yet. What's the first step?", style = Ns.type.callout, color = Ns.colors.textSecondary,
                            modifier = Modifier.animateItem().padding(horizontal = 16.dp, vertical = 12.dp))
                    }
                    item(key = "add") {
                        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NsButton("Add task", { nav.quickAdd(QuickAddDefaults(projectId = project.id, areaId = project.areaId)) }, kind = NsButtonKind.Ghost, small = true, icon = NsIcons.Plus)
                            NsButton("Add section", { sheet = ProjectSheet.AddSection }, kind = NsButtonKind.Ghost, small = true, icon = NsIcons.List)
                        }
                    }
                }
                Layout.Board -> Board(model, project, sections, today, contentPadding)
                Layout.Calendar -> ProjectCalendar(model, project, today, contentPadding)
            }
        }
    }
    when (sheet) {
        ProjectSheet.None -> Unit
        ProjectSheet.Menu -> OptionsSheet({ sheet = ProjectSheet.None }) { close ->
            NsSheetOption("Edit project", { close { sheet = ProjectSheet.Edit } }, icon = NsIcons.Pencil)
            NsSheetOption("Add section", { close { sheet = ProjectSheet.AddSection } }, icon = NsIcons.List)
            if (!project.completed) NsSheetOption("Complete project", { close { nav.undoable("Project completed", model.completeProject(project)); nav.pop() } }, icon = NsIcons.CircleCheck)
            else NsSheetOption("Reopen project", { close { model.saveProject(project.copy(completed = false)) } }, icon = NsIcons.RotateCcw)
            NsSheetOption("Delete project", { close { val undo = model.deleteProject(project); nav.pop(); nav.undoable("Project deleted; its tasks are in Trash", undo) } }, icon = NsIcons.Trash2, tint = Ns.colors.danger)
        }
        ProjectSheet.Edit -> ProjectEditorSheet(project, ui.snapshot.areas, project.areaId, today, model::newId, { sheet = ProjectSheet.None }) { model.saveProject(it) }
        ProjectSheet.AddSection -> NameSheet("New section", "", "e.g. Packing", "Add", { sheet = ProjectSheet.None }) { name ->
            model.saveProject(project.copy(sections = project.sections + Section(model.newId(), name, (project.sections.maxOfOrNull { it.order } ?: 0.0) + 1)))
        }
    }
    sectionMenu?.let { sec ->
        OptionsSheet({ sectionMenu = null }) { close ->
            Text(sec.name, style = Ns.type.bodyStrong, color = Ns.colors.text, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
            NsSheetOption("Add task here", { close { nav.quickAdd(QuickAddDefaults(projectId = project.id, areaId = project.areaId, sectionId = sec.id)) } }, icon = NsIcons.Plus)
            if (sections.any { (other, tasks) -> other?.id != sec.id && tasks.isNotEmpty() })
                NsSheetOption("Move tasks here…", { close { fillSection = sec } }, icon = NsIcons.FolderOpen)
            NsSheetOption("Rename", { close { renameSection = sec } }, icon = NsIcons.Pencil)
            val idx = project.sections.sortedBy { it.order }.indexOfFirst { it.id == sec.id }
            if (idx > 0) NsSheetOption("Move up", { close { model.saveProject(project.copy(sections = swap(project.sections, idx, idx - 1))) } }, icon = NsIcons.ChevronUp)
            if (idx in 0 until project.sections.size - 1) NsSheetOption("Move down", { close { model.saveProject(project.copy(sections = swap(project.sections, idx, idx + 1))) } }, icon = NsIcons.ChevronDown)
            NsSheetOption("Delete section", { close { nav.undoable("Section deleted; tasks kept", model.deleteSection(project, sec.id)) } }, icon = NsIcons.Trash2, tint = Ns.colors.danger)
        }
    }
    fillSection?.let { sec ->
        MoveIntoSectionSheet(sec, sections, { fillSection = null }) { picked ->
            val n = picked.size
            nav.undoable(if (n == 1) "Moved to ${sec.name}" else "$n moved to ${sec.name}", model.bulkEdit(picked, "Moved") { it.copy(sectionId = sec.id) })
        }
    }
    renameSection?.let { sec ->
        NameSheet("Rename section", sec.name, "Section name", "Save", { renameSection = null }) { name ->
            model.saveProject(project.copy(sections = project.sections.map { if (it.id == sec.id) it.copy(name = name) else it }))
        }
    }
}

/** Pick tasks from the project's other sections (and "No section") to move into [target]. */
@Composable
private fun MoveIntoSectionSheet(target: Section, sections: List<Pair<Section?, List<Task>>>, onDismiss: () -> Unit, onMove: (List<Task>) -> Unit) {
    val c = Ns.colors
    var picked by remember { mutableStateOf(setOf<String>()) }
    OptionsSheet(onDismiss) { close ->
        Text("Move to ${target.name}", style = Ns.type.title3, color = c.text, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
        Column(Modifier.weight(1f, fill = false).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            sections.filter { (s, tasks) -> s?.id != target.id && tasks.isNotEmpty() }.forEach { (s, tasks) ->
                Text((s?.name ?: "No section").uppercase(), style = Ns.type.overline, color = c.textTertiary, modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp))
                tasks.forEach { t ->
                    val on = t.id in picked
                    NsSheetOption(t.title, { picked = if (on) picked - t.id else picked + t.id }, selected = on,
                        icon = if (on) NsIcons.CircleCheck else NsIcons.Circle, tint = if (on) c.accentInk else c.textTertiary)
                }
            }
        }
        val all = sections.filter { it.first?.id != target.id }.flatMap { it.second }
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NsButton(if (picked.size == all.size) "Clear" else "Select all", { picked = if (picked.size == all.size) emptySet() else all.map { it.id }.toSet() }, kind = NsButtonKind.Secondary, modifier = Modifier.weight(1f))
            NsButton(if (picked.isEmpty()) "Move" else "Move ${picked.size}", { val list = all.filter { it.id in picked }; close { onMove(list) } }, enabled = picked.isNotEmpty(), modifier = Modifier.weight(1f))
        }
    }
}

/** Swaps two sections in display order and rewrites their order values. */
private fun swap(sections: List<Section>, a: Int, b: Int): List<Section> {
    val sorted = sections.sortedBy { it.order }.toMutableList()
    java.util.Collections.swap(sorted, a, b)
    return sorted.mapIndexed { i, s -> s.copy(order = i.toDouble()) }
}

/** A sheet of options; [content] gets a `close { then }` that animates the sheet away first. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun OptionsSheet(onDismiss: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.(close: (() -> Unit) -> Unit) -> Unit) {
    val state = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val close: (() -> Unit) -> Unit = { then -> scope.launch { state.hide() }.invokeOnCompletion { onDismiss(); then() } }
    NsSheet(onDismiss, state = state) { content(close) }
}

/** Board: one column per section, cards scroll vertically, the board scrolls sideways. */
@Composable
private fun Board(model: AppModel, project: com.muthukumar.northstar.model.Project, sections: List<Pair<Section?, List<Task>>>, today: java.time.LocalDate, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val nav = nav()
    val c = Ns.colors
    LazyRow(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(sections.filter { it.first != null || it.second.isNotEmpty() }, key = { it.first?.id ?: "loose" }) { (section, tasks) ->
            Column(
                Modifier.animateItem().width(280.dp).fillMaxHeight().padding(bottom = contentPadding.calculateBottomPadding())
                    .clip(RoundedCornerShape(NsRadius.radiusLg)).background(c.surface).border(1.dp, c.lineSubtle, RoundedCornerShape(NsRadius.radiusLg)),
            ) {
                NsSectionHeader(section?.name ?: "No section", trailing = tasks.size.toString())
                LazyColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tasks, key = { it.id }) { t ->
                        Box(Modifier.animateItem().clip(RoundedCornerShape(NsRadius.radiusMd)).background(c.raised).border(1.dp, c.line, RoundedCornerShape(NsRadius.radiusMd))) {
                            TaskRow(
                                t.title, t.isDone || t.id in ui.holdingIds, { d -> val ch = model.setDone(t, d); if (d) nav.undoable("Completed", ch) }, { nav.openTask(t.id) },
                                priority = t.priority, meta = taskMeta(t, ui.snapshot, today, RowContext(showProject = false)), background = c.raised,
                            )
                        }
                    }
                    item(key = "add") {
                        NsButton("Add", { nav.quickAdd(QuickAddDefaults(projectId = project.id, areaId = project.areaId, sectionId = section?.id)) }, kind = NsButtonKind.Ghost, small = true, icon = NsIcons.Plus)
                    }
                }
            }
        }
    }
}

/** Calendar: month grid with load dots; the selected day's tasks list below. */
@Composable
private fun ProjectCalendar(model: AppModel, project: com.muthukumar.northstar.model.Project, today: java.time.LocalDate, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val nav = nav()
    var selected by remember { mutableStateOf(today) }
    val tasks = remember(ui) { ui.viewTasks.filter { it.projectId == project.id && it.status == TaskStatus.Open && it.due != null } }
    val marks = remember(tasks) { tasks.groupingBy { it.due!! }.eachCount() }
    val undated = remember(ui) { ui.viewTasks.count { it.projectId == project.id && it.status == TaskStatus.Open && it.due == null } }
    val onCheck: (Task, Boolean) -> Unit = { t, d -> val ch = model.setDone(t, d); if (d) nav.undoable("Completed", ch) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item(key = "grid") { Box(Modifier.padding(horizontal = 12.dp)) { MonthGrid(today, today, selected, marks = marks, allowPast = true) { selected = it } } }
        item(key = "h") { NsSectionHeader(DateLabels.longDate(selected), trailing = if (undated > 0) "$undated without a date" else null) }
        val day = tasks.filter { it.due == selected }
        taskItems(day, ui, today, RowContext(showProject = false, showDate = false), { nav.openTask(it.id) }, onCheck, keyPrefix = "cal")
        if (day.isEmpty()) item(key = "none") {
            NsButton("Add on this day", { nav.quickAdd(QuickAddDefaults(projectId = project.id, areaId = project.areaId, due = selected)) }, Modifier.padding(8.dp), kind = NsButtonKind.Ghost, small = true, icon = NsIcons.Plus)
        }
    }
}

private enum class AreaSheet { None, Menu, Edit, NewProject }

@Composable
fun AreaScreen(model: AppModel, areaId: String, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val nav = nav()
    val area = ui.snapshot.areas.firstOrNull { it.id == areaId }
    if (area == null) { Missing("This area was deleted."); return }
    val projects = ui.snapshot.projects.filter { it.areaId == area.id && !it.completed }
    val progress = remember(ui) { com.muthukumar.northstar.domain.allProjectProgress(ui.snapshot.tasks.values) }
    val nextOpen = remember(ui) { ui.viewTasks.filter { it.status == TaskStatus.Open && it.projectId != null }.groupBy { it.projectId }.mapValues { e -> e.value.minByOrNull { it.order } } }
    val loose = remember(ui) { ui.viewTasks.filter { it.areaId == area.id && it.projectId == null && it.status == TaskStatus.Open && it.parentId == null && !it.someday }.sortedBy { it.order } }
    val onCheck: (Task, Boolean) -> Unit = { t, d -> val ch = model.setDone(t, d); if (d) nav.undoable("Completed", ch) }
    var sheet by remember { mutableStateOf(AreaSheet.None) }
    val listState = rememberLazyListState()
    val reorder = rememberReorderState(listState) { _, ids -> model.reorder(ids, today = false) }
    Column(Modifier.fillMaxSize().background(Ns.colors.canvas)) {
        NsHeader(area.name, subtitle = "${projects.size} projects · ${loose.size} loose tasks", onBack = nav::pop,
            titleLeading = { ColorDot(Ns.colors.of(area.color), size = 12.dp) },
            actions = { NsIconButton(NsIcons.Ellipsis, "Area options", { sheet = AreaSheet.Menu }) })
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
            items(projects, key = { "p-" + it.id }) { p ->
                val (done, total) = progress[p.id] ?: (0 to 0)
                val next = nextOpen[p.id]
                NsListRow(p.name, Modifier.animateItem(), leading = { NsProgressRing(if (total == 0) 0f else done.toFloat() / total, size = 20.dp) },
                    value = next?.let { "Next: " + it.title.take(24) } ?: "$done of $total", onClick = { nav.push(Route.Project(p.id)) })
            }
            item(key = "newp") { NsButton("New project", { sheet = AreaSheet.NewProject }, Modifier.padding(horizontal = 8.dp), kind = NsButtonKind.Ghost, small = true, icon = NsIcons.Plus) }
            item(key = "h-loose") { NsSectionHeader("Loose tasks") }
            taskItems(loose, ui, today, RowContext(showProject = false), { nav.openTask(it.id) }, onCheck, reorder = ReorderSpec(reorder, "area-${area.id}"))
            item(key = "add") { NsButton("Add task", { nav.quickAdd(QuickAddDefaults(areaId = area.id)) }, Modifier.padding(8.dp), kind = NsButtonKind.Ghost, small = true, icon = NsIcons.Plus) }
        }
    }
    when (sheet) {
        AreaSheet.None -> Unit
        AreaSheet.Menu -> OptionsSheet({ sheet = AreaSheet.None }) { close ->
            NsSheetOption("Edit area", { close { sheet = AreaSheet.Edit } }, icon = NsIcons.Pencil)
            NsSheetOption("New project in ${area.name}", { close { sheet = AreaSheet.NewProject } }, icon = NsIcons.Folder)
            NsSheetOption("Delete area", { close { val undo = model.deleteArea(area); nav.pop(); nav.undoable("Area deleted; projects and tasks kept", undo) } }, icon = NsIcons.Trash2, tint = Ns.colors.danger)
        }
        AreaSheet.Edit -> AreaEditorSheet(area, model::newId, { sheet = AreaSheet.None }) { model.saveArea(it) }
        AreaSheet.NewProject -> ProjectEditorSheet(null, ui.snapshot.areas, area.id, today, model::newId, { sheet = AreaSheet.None }) { p ->
            model.saveProject(p); nav.push(Route.Project(p.id))
        }
    }
}

@Composable
fun TagScreen(model: AppModel, tag: String, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val nav = nav()
    val list = remember(ui) { ui.viewTasks.filter { tag in it.tags && it.status == TaskStatus.Open }.sortedWith(compareBy({ it.due ?: java.time.LocalDate.MAX }, { it.priority })) }
    val onCheck: (Task, Boolean) -> Unit = { t, d -> val ch = model.setDone(t, d); if (d) nav.undoable("Completed", ch) }
    Column(Modifier.fillMaxSize().background(Ns.colors.canvas)) {
        NsHeader("#$tag", subtitle = "${list.size} open", onBack = nav::pop)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
            taskItems(list, ui, today, RowContext(), { nav.openTask(it.id) }, onCheck)
            item(key = "add") { NsButton("Add task", { nav.quickAdd(QuickAddDefaults(tag = tag)) }, Modifier.padding(8.dp), kind = NsButtonKind.Ghost, small = true, icon = NsIcons.Plus) }
        }
    }
}

@Composable
fun Missing(text: String) {
    val nav = nav()
    Column(Modifier.fillMaxSize().background(Ns.colors.canvas)) {
        NsHeader("", onBack = nav::pop, large = false)
        NsEmptyState("Not here anymore", text)
    }
}
