package com.muthukumar.northstar.ui.review

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.design.components.NsButton
import com.muthukumar.northstar.design.components.NsButtonKind
import com.muthukumar.northstar.design.components.NsEmptyState
import com.muthukumar.northstar.design.components.NsHeader
import com.muthukumar.northstar.design.components.NsProgressRing
import com.muthukumar.northstar.design.components.rememberNsHaptics
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.design.tokens.NsRadius
import com.muthukumar.northstar.domain.Change
import com.muthukumar.northstar.domain.inboxView
import com.muthukumar.northstar.domain.todayView
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.TaskStatus
import com.muthukumar.northstar.ui.common.RowContext
import com.muthukumar.northstar.ui.common.taskMeta
import com.muthukumar.northstar.ui.nav
import com.muthukumar.northstar.ui.sheets.DateSheet

/**
 * E4: one card at a time with one-tap decisions. Used for "From earlier" (overdue) and for
 * processing the Inbox. The queue is fixed when the screen opens so cards don't reshuffle.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewScreen(model: AppModel, inbox: Boolean) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val nav = nav()
    val haptics = rememberNsHaptics()
    val motion = Ns.motion
    // The session lives on the model, not in `remember`: the Move screen covers this one, which drops its
    // composition, and the move is reported after it comes back. The saveable key survives being covered,
    // so returning finds the same session; opening Process again gets a fresh one.
    val key = androidx.compose.runtime.saveable.rememberSaveable { java.util.UUID.randomUUID().toString() }
    val session = remember(key) {
        model.screenState.getOrPut("review-$key") {
            ReviewSession((if (inbox) inboxView(ui.viewTasks).reversed() else todayView(ui.viewTasks, today).fromEarlier).map { it.id })
        } as ReviewSession
    }
    val queue = session.queue
    var sheet by remember { mutableStateOf<String?>(null) }
    // The card shown is the first open task in the queue that hasn't been decided. A decision is
    // remembered with the task as it was; if Undo puts the task back that way, it counts as undecided
    // again and returns to its place. Tasks completed or deleted elsewhere drop out on their own.
    fun pending(id: String): Boolean {
        val t = ui.snapshot.tasks[id] ?: return false
        if (t.status != TaskStatus.Open || id in session.skipped) return false
        return session.decided[id]?.let { before -> sameDecision(before, t) } ?: true
    }
    val current: Task? = queue.firstOrNull { pending(it) }?.let { ui.snapshot.tasks[it] }
    val position = current?.let { queue.indexOf(it.id) } ?: queue.size
    val handled = session.decided.count { (id, before) -> ui.snapshot.tasks[id]?.let { !sameDecision(before, it) } ?: true }

    fun next(message: String?, change: Change?) {
        haptics.tick()
        val task = current ?: return
        if (change != null && message != null) nav.undoable(message, change)
        if (change != null) session.decided[task.id] = task else session.skipped += task.id
    }

    Column(Modifier.fillMaxSize().background(Ns.colors.canvas)) {
        NsHeader(
            if (inbox) "Process Inbox" else "From earlier",
            subtitle = if (current != null) "${position + 1} of ${queue.size}" else null,
            onBack = nav::pop,
            leading = { NsProgressRing(if (queue.isEmpty()) 1f else position.toFloat() / queue.size) },
        )
        AnimatedContent(
            current?.id,
            transitionSpec = {
                (slideInHorizontally(motion.gentle()) { it / 3 } + fadeIn() + scaleIn(initialScale = 0.96f)) togetherWith
                    (slideOutHorizontally { -it / 2 } + fadeOut())
            },
            label = "card",
            modifier = Modifier.weight(1f),
        ) { id ->
            val task = id?.let { ui.snapshot.tasks[it] }
            if (task == null) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                    NsEmptyState(
                        if (inbox) "Inbox zero" else "All caught up",
                        if (handled == 0) "Nothing to review." else "$handled decided. Nothing was moved without you choosing.",
                        action = { NsButton("Done", nav::pop, kind = NsButtonKind.Secondary, small = true) },
                    )
                }
            } else {
                Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = 180.dp).clip(RoundedCornerShape(NsRadius.radiusLg)).background(Ns.colors.surface)
                            .border(1.dp, Ns.colors.line, RoundedCornerShape(NsRadius.radiusLg)).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.Top) {
                            Text(task.title, style = Ns.type.title2, color = Ns.colors.text, modifier = Modifier.weight(1f))
                            com.muthukumar.northstar.domain.Links.titleLink(task.title)?.let { url ->
                                com.muthukumar.northstar.ui.common.OpenLinkButton(url, Modifier.offset(x = 12.dp, y = (-12).dp))
                            }
                        }
                        val meta = taskMeta(task, ui.snapshot, today, RowContext())
                        if (meta.isNotEmpty()) Text(meta.filter { it.text.isNotEmpty() }.joinToString("  ·  ") { it.text }, style = Ns.type.footnote, color = Ns.colors.textSecondary)
                        if (task.notes.isNotBlank()) Text(task.notes, style = Ns.type.callout, color = Ns.colors.textSecondary, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        NsButton("Today", { next("Moved to today", model.edit(task, task.copy(due = today, someday = false), "Moved to today")) }, icon = NsIcons.Star)
                        NsButton("Tomorrow", { next("Moved to tomorrow", model.edit(task, task.copy(due = today.plusDays(1), someday = false, evening = false), "Moved to tomorrow")) }, kind = NsButtonKind.Secondary, icon = NsIcons.Sun)
                        NsButton("Pick date", { sheet = "date" }, kind = NsButtonKind.Secondary, icon = NsIcons.Calendar)
                        if (inbox) NsButton("Move", { sheet = "move" }, kind = NsButtonKind.Secondary, icon = NsIcons.FolderOpen)
                        NsButton("Someday", { next("Moved to Someday", model.edit(task, task.copy(someday = true, due = null), "Moved to Someday")) }, kind = NsButtonKind.Secondary, icon = NsIcons.Archive)
                        NsButton("Done", { next("Completed", model.setDone(task, true, hold = false)) }, kind = NsButtonKind.Secondary, icon = NsIcons.Check)
                    }
                    Spacer(Modifier.weight(1f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        NsButton("Delete", { next("Deleted", model.trash(task)) }, kind = NsButtonKind.Destructive, small = true, icon = NsIcons.Trash2)
                        NsButton("Skip", { next(null, null) }, kind = NsButtonKind.Ghost, small = true, icon = NsIcons.SkipForward)
                    }
                    Box(Modifier.height(88.dp))
                }
                when (sheet) {
                    "date" -> DateSheet("Due", task.due, today, allowSomeday = true, onDismiss = { sheet = null }) { d, someday ->
                        next("Scheduled", model.edit(task, task.copy(due = d, someday = someday, evening = false), "Date changed"))
                    }
                    "move" -> androidx.compose.runtime.LaunchedEffect(Unit) {
                        sheet = null
                        com.muthukumar.northstar.ui.sheets.pickPlace(model, nav, task.projectId, task.areaId, task.sectionId) { p, a, s ->
                            next("Moved", model.edit(task, task.copy(projectId = p, areaId = a, sectionId = s), "Moved"))
                        }
                    }
                }
            }
        }
    }
}


/** One run through the review cards; see [ReviewScreen] for why it isn't kept in `remember`. */
class ReviewSession(val queue: List<String>) {
    /** Task id → the task before the decision. */
    val decided = androidx.compose.runtime.mutableStateMapOf<String, Task>()
    /** Skipped this run (no change was made). */
    val skipped = androidx.compose.runtime.mutableStateListOf<String>()
}

/** True while [now] still looks like [before] in everything a review card can change. */
private fun sameDecision(before: Task, now: Task) =
    now.status == before.status && now.due == before.due && now.someday == before.someday && now.evening == before.evening &&
        now.projectId == before.projectId && now.areaId == before.areaId && now.sectionId == before.sectionId
