package com.muthukumar.northstar.ui.common

import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.data.StoreSnapshot
import com.muthukumar.northstar.design.components.MetaTone
import com.muthukumar.northstar.design.components.TaskMeta
import com.muthukumar.northstar.design.components.TaskRow
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.design.tokens.NorthstarColors
import com.muthukumar.northstar.domain.DateLabels
import com.muthukumar.northstar.domain.daysUntil
import com.muthukumar.northstar.model.ProjectColor
import com.muthukumar.northstar.model.Task
import java.time.LocalDate
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.zIndex
import com.muthukumar.northstar.design.components.NorthStarGlyph
import com.muthukumar.northstar.design.components.NsSheet
import com.muthukumar.northstar.design.components.NsSheetOption
import com.muthukumar.northstar.design.components.SwipeActions
import com.muthukumar.northstar.design.components.rememberNsHaptics
import com.muthukumar.northstar.design.tokens.NsRadius
import com.muthukumar.northstar.model.TaskStatus
import com.muthukumar.northstar.ui.LocalAppModel
import com.muthukumar.northstar.ui.nav
import com.muthukumar.northstar.ui.sheets.DateSheet

fun NorthstarColors.of(c: ProjectColor): Color = when (c) {
    ProjectColor.Sky -> projectSky; ProjectColor.Mint -> projectMint; ProjectColor.Lilac -> projectLilac; ProjectColor.Rose -> projectRose
    ProjectColor.Sand -> projectSand; ProjectColor.Sage -> projectSage; ProjectColor.Coral -> projectCoral; ProjectColor.Slate -> projectSlate
}

/** Which metadata a row shows depends on where it is (no "Today" label inside Today, etc.). */
data class RowContext(
    val showDate: Boolean = true,
    val showProject: Boolean = true,
)

@Composable
fun taskMeta(task: Task, snapshot: StoreSnapshot, today: LocalDate, ctx: RowContext): List<TaskMeta> {
    val c = Ns.colors
    val out = mutableListOf<TaskMeta>()
    if (ctx.showProject) {
        val project = task.projectId?.let { id -> snapshot.projects.firstOrNull { it.id == id } }
        val area = (task.areaId ?: project?.areaId)?.let { id -> snapshot.areas.firstOrNull { it.id == id } }
        val parent = task.parentId?.let { snapshot.tasks[it] }
        when {
            parent != null -> out += TaskMeta(parent.title, NsIcons.CornerDownRight, description = "Subtask of ${parent.title}")
            project != null -> out += TaskMeta(project.name, dot = c.of(project.color))
            area != null -> out += TaskMeta(area.name, dot = c.of(area.color))
        }
    }
    val due = task.due
    if (due != null && ctx.showDate) {
        val diff = daysUntil(today, due)
        val label = if (diff < 0) DateLabels.overdue(due, today) else DateLabels.relative(due, today)
        val tone = when { diff < 0 -> MetaTone.Late; diff == 0L -> MetaTone.Today; else -> MetaTone.Normal }
        out += TaskMeta(label + (task.dueTime?.let { " " + DateLabels.time(it) } ?: ""), NsIcons.Calendar, tone = tone)
    } else if (task.dueTime != null) {
        out += TaskMeta(DateLabels.time(task.dueTime!!), NsIcons.Clock)
    }
    task.deadline?.let { d ->
        val diff = daysUntil(today, d)
        out += TaskMeta(DateLabels.deadline(d, today), NsIcons.Flag, tone = if (diff < 0) MetaTone.Late else if (diff <= 2) MetaTone.Accent else MetaTone.Normal, description = "Deadline ${DateLabels.longDate(d)}")
    }
    if (task.recurrence != null) out += TaskMeta("", NsIcons.Repeat, description = "Repeats")
    if (task.checklist.isNotEmpty()) out += TaskMeta("${task.checklist.count { it.done }}/${task.checklist.size}", NsIcons.ListChecks, description = "Checklist")
    if (task.notes.isNotBlank()) out += TaskMeta("", NsIcons.FileText, description = "Has notes")
    if (task.reminders.isNotEmpty()) out += TaskMeta("", NsIcons.Bell, description = "Reminder set")
    task.tags.forEach { out += TaskMeta("#$it") }
    return out
}

/** How a group of rows can be reordered: [group] names it, [today] picks Today's own order field. */
data class ReorderSpec(val state: ReorderState, val group: String, val today: Boolean = false)

/**
 * Renders task rows with swipe actions, long-press drag (when [reorder] is set), multi-select,
 * the completion hold and item animations.
 */
fun LazyListScope.taskItems(
    tasks: List<Task>,
    ui: AppModel.Ui,
    today: LocalDate,
    ctx: RowContext,
    onOpen: (Task) -> Unit,
    onCheck: (Task, Boolean) -> Unit,
    keyPrefix: String = "",
    northStarId: String? = null,
    reorder: ReorderSpec? = null,
) {
    val group = reorder?.group ?: keyPrefix
    val shown = reorder?.let { it.state.ordered(it.group, tasks) } ?: tasks
    items(shown, key = { rowKey(group, it.id) }, contentType = { "task" }) { task ->
        TaskItem(task, ui, today, ctx, onOpen, onCheck, northStarId == task.id, reorder, shown)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LazyItemScope.TaskItem(
    task: Task,
    ui: AppModel.Ui,
    today: LocalDate,
    ctx: RowContext,
    onOpen: (Task) -> Unit,
    onCheck: (Task, Boolean) -> Unit,
    northStar: Boolean = false,
    reorder: ReorderSpec? = null,
    groupTasks: List<Task> = emptyList(),
) {
    val motion = Ns.motion
    val c = Ns.colors
    val model = LocalAppModel.current
    val nav = nav()
    val selection = nav.selection
    val done = task.isDone || task.id in ui.holdingIds
    var menu by remember { mutableStateOf(false) }
    var schedule by remember { mutableStateOf(false) }
    val haptics = rememberNsHaptics()
    if (menu) TaskQuickMenu(task, today, onSelect = { selection.start(task.id) }) { menu = false }
    if (schedule) DateSheet("Due", task.due, today, allowSomeday = true, onDismiss = { schedule = false }) { d, someday ->
        nav.undoable(if (someday) "Moved to Someday" else d?.let { "Scheduled " + DateLabels.relative(it, today) } ?: "Date removed",
            model.edit(task, task.copy(due = d, someday = someday, evening = false), "Date changed"))
    }
    val dragging = reorder != null && reorder.state.draggingId == task.id
    val lift by androidx.compose.animation.core.animateFloatAsState(if (dragging) 1f else 0f, motion.gentle(), label = "lift")
    val open = task.status == TaskStatus.Open
    SwipeActions(
        enabled = open && !selection.active,
        onComplete = { val ch = model.setDone(task, true, hold = false); nav.undoable("Completed", ch) },
        onSchedule = { schedule = true },
        onDelete = { nav.undoable("Deleted", model.trash(task)) },
        modifier = Modifier
            .zIndex(if (dragging) 1f else 0f)
            .then(
                if (dragging) Modifier.animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = null)
                else Modifier.animateItem(fadeInSpec = motion.enter(), placementSpec = motion.gentle(), fadeOutSpec = motion.exit()),
            )
            .graphicsLayer {
                translationY = if (dragging) reorder!!.state.offset else 0f
                val s = 1f + 0.03f * lift
                scaleX = s; scaleY = s
            }
            .then(
                if (reorder != null && open && !selection.active) Modifier.pointerInput(task.id, reorder.group) {
                    longPressDrag(
                        onStart = { reorder.state.start(reorder.group, task.id, groupTasks.map { it.id }) },
                        onDrag = { reorder.state.drag(it) },
                        onEnd = {
                            val moved = reorder.state.moved
                            reorder.state.end()
                            if (!moved) menu = true
                        },
                        onCancel = { reorder.state.end() },
                    )
                } else Modifier,
            ),
    ) {
        Box(
            Modifier.padding(horizontal = 4.dp)
                .then(if (lift > 0f) Modifier.shadow((8 * lift).dp, RoundedCornerShape(NsRadius.radiusMd)).clip(RoundedCornerShape(NsRadius.radiusMd)).background(c.overlay) else Modifier),
        ) {
            TaskRow(
                title = task.title,
                done = done,
                onCheck = { onCheck(task, it) },
                onClick = { if (selection.active) { haptics.tick(); selection.toggle(task.id) } else onOpen(task) },
                onLongClick = if (reorder == null || !open || selection.active) ({ if (selection.active) selection.toggle(task.id) else { haptics.pickUp(); menu = true } }) else null,
                priority = task.priority,
                meta = taskMeta(task, ui.snapshot, today, ctx),
                northStar = northStar,
                selected = task.id in selection.ids,
                recurring = task.recurrence != null,
                background = if (dragging) c.overlay else androidx.compose.ui.graphics.Color.Unspecified,
                trailing = com.muthukumar.northstar.domain.Links.titleLink(task.title)?.let { url -> { OpenLinkButton(url, Modifier.offset(x = 12.dp, y = Ns.density.rowTop - 15.dp)) } },
            )
        }
    }
}

/** Long-press menu on a row: the quick actions from the "Plan the day" flow. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskQuickMenu(task: Task, today: LocalDate, onSelect: () -> Unit, onDismiss: () -> Unit) {
    val model = LocalAppModel.current
    val nav = nav()
    val c = Ns.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var move by remember { mutableStateOf(false) }
    val close = { action: () -> Unit -> action(); scope.launch { state.hide() }.invokeOnCompletion { if (!move) onDismiss() } }
    if (move) {
        androidx.compose.runtime.LaunchedEffect(Unit) {
            move = false; onDismiss()
            com.muthukumar.northstar.ui.sheets.pickPlace(model, nav, task.projectId, task.areaId, task.sectionId) { p, a, s ->
                nav.undoable("Moved", model.edit(task, task.copy(projectId = p, areaId = a, sectionId = s), "Moved"))
            }
        }
        return
    }
    NsSheet(onDismiss, state = state) {
        Text(task.title, style = Ns.type.bodyStrong, color = c.text, maxLines = 2, modifier = Modifier.padding(bottom = 8.dp, start = 8.dp))
        val isNs = task.northStarOn == today
        NsSheetOption(if (isNs) "Clear north star" else "Make today's north star", { close { model.toggleNorthStar(task) } }, leading = { NorthStarGlyph(size = 20.dp) })
        if (task.due != today) NsSheetOption("Do today", { close { nav.undoable("Moved to today", model.edit(task, task.copy(due = today, someday = false), "Moved to today")) } }, icon = NsIcons.Sun)
        NsSheetOption("Tomorrow", { close { nav.undoable("Moved to tomorrow", model.edit(task, task.copy(due = today.plusDays(1), someday = false, evening = false), "Moved to tomorrow")) } }, icon = NsIcons.Sunrise)
        if (task.due == today && !task.evening) NsSheetOption("This evening", { close { nav.undoable("Moved to this evening", model.edit(task, task.copy(evening = true), "Moved to this evening")) } }, icon = NsIcons.Moon)
        NsSheetOption("Move to…", { move = true; scope.launch { state.hide() } }, icon = NsIcons.FolderOpen)
        if (!task.someday) NsSheetOption("Move to Someday", { close { nav.undoable("Moved to Someday", model.edit(task, task.copy(someday = true, due = null), "Moved to Someday")) } }, icon = NsIcons.Archive)
        NsSheetOption("Select", { close(onSelect) }, icon = NsIcons.SquareCheckBig)
        NsSheetOption("Delete", { close { nav.undoable("Deleted", model.trash(task)) } }, icon = NsIcons.Trash2, tint = c.danger)
    }
}

/**
 * Long-press then drag, observed in the Initial pass so the row's own click handling can't swallow
 * it. Once the press qualifies, every later event is consumed: the row won't click and the swipe
 * won't start.
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.longPressDrag(
    onStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit,
) {
    val pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = pass)
        val slop = viewConfiguration.touchSlop
        val qualified = try {
            withTimeout(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val e = awaitPointerEvent(pass)
                    val ch = e.changes.firstOrNull { it.id == down.id } ?: return@withTimeout false
                    if (!ch.pressed || ch.isConsumed) return@withTimeout false
                    if ((ch.position - down.position).getDistance() > slop) return@withTimeout false
                }
                @Suppress("UNREACHABLE_CODE") false
            }
        } catch (_: androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException) { true }
        if (!qualified) return@awaitEachGesture
        onStart()
        while (true) {
            val e = awaitPointerEvent(pass)
            val ch = e.changes.firstOrNull { it.id == down.id }
            if (ch == null) { onCancel(); return@awaitEachGesture }
            ch.consume()
            if (!ch.pressed) { onEnd(); return@awaitEachGesture }
            // positionChange is measured in the current layout, so the row moving under the finger doesn't skew it.
            val dy = ch.position.y - ch.previousPosition.y
            if (dy != 0f) onDrag(dy)
        }
    }
}

/** Opens a task's link-only title in the browser (rows, detail, review). */
@Composable
fun OpenLinkButton(url: String, modifier: Modifier = Modifier) {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    com.muthukumar.northstar.design.components.NsIconButton(
        com.muthukumar.northstar.design.icons.NsIcons.ArrowUpRight, "Open link", { runCatching { uri.openUri(url) } }, modifier, tint = Ns.colors.accentInk,
    )
}
