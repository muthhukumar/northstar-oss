package com.muthukumar.northstar.ui.common

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.muthukumar.northstar.design.components.NsHaptics
import com.muthukumar.northstar.design.components.rememberNsHaptics
import com.muthukumar.northstar.model.Task
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Lazy-list key for a task inside a reorderable group. */
fun rowKey(group: String, id: String) = "$group|$id"

/**
 * Long-press-and-drag reordering inside one group of a LazyColumn (design-system §9.5): lift on
 * pickup (LongPress haptic), neighbours move aside, a SegmentTick per slot crossed, GestureEnd on
 * drop. While dragging, [ordered] returns the preview order; on drop [onCommit] gets the new ids.
 */
@Stable
class ReorderState internal constructor(
    val list: LazyListState,
    private val scope: CoroutineScope,
    private val haptics: NsHaptics,
    private val onCommit: (group: String, ids: List<String>) -> Unit,
) {
    var draggingId by mutableStateOf<String?>(null)
        private set
    var offset by mutableFloatStateOf(0f)
        private set
    private var group: String? = null
    private var preview by mutableStateOf<List<String>?>(null)
    private var original: List<String> = emptyList()
    private var travelled = 0f
    private var scrollJob: Job? = null

    /** True once the row has actually moved (a long-press without a drag is a menu, not a reorder). */
    val moved get() = travelled > 24f

    fun ordered(group: String, tasks: List<Task>): List<Task> {
        val p = preview ?: return tasks
        if (group != this.group) return tasks
        val byId = tasks.associateBy { it.id }
        return p.mapNotNull { byId[it] } + tasks.filter { it.id !in p }
    }

    fun start(group: String, id: String, ids: List<String>) {
        this.group = group
        draggingId = id
        original = ids
        preview = ids
        offset = 0f
        travelled = 0f
        haptics.pickUp()
    }

    fun drag(dy: Float) {
        val id = draggingId ?: return
        val g = group ?: return
        offset += dy
        travelled += kotlin.math.abs(dy)
        val info = list.layoutInfo
        val current = info.visibleItemsInfo.firstOrNull { it.key == rowKey(g, id) } ?: return
        val center = current.offset + offset + current.size / 2f
        val target = info.visibleItemsInfo.firstOrNull { item ->
            val k = item.key as? String ?: return@firstOrNull false
            k != rowKey(g, id) && k.startsWith("$g|") && center > item.offset && center < item.offset + item.size
        }
        if (target != null) {
            val targetId = (target.key as String).substringAfter('|')
            val list = preview.orEmpty().toMutableList()
            val from = list.indexOf(id)
            val to = list.indexOf(targetId)
            if (from >= 0 && to >= 0) {
                list.removeAt(from); list.add(to, id)
                preview = list
                offset -= (target.offset - current.offset).toFloat()
                haptics.tick()
            }
        }
        autoScroll(center, info.viewportStartOffset.toFloat(), info.viewportEndOffset.toFloat())
    }

    private fun autoScroll(center: Float, start: Float, end: Float) {
        val edge = 120f
        val speed = when {
            center < start + edge -> -18f
            center > end - edge -> 18f
            else -> 0f
        }
        if (speed == 0f) { scrollJob?.cancel(); scrollJob = null; return }
        if (scrollJob?.isActive == true) return
        scrollJob = scope.launch {
            while (isActive && draggingId != null) {
                val consumed = list.scrollBy(speed)
                if (consumed == 0f) break
                offset += consumed
                delay(16)
            }
        }
    }

    /** Returns true if the order changed (and was committed). */
    fun end(): Boolean {
        scrollJob?.cancel()
        val g = group
        val p = preview
        val changed = g != null && p != null && p != original
        if (changed) { onCommit(g!!, p!!); haptics.gestureEnd() }
        draggingId = null
        preview = null
        group = null
        offset = 0f
        return changed
    }
}

@Composable
fun rememberReorderState(list: LazyListState, onCommit: (group: String, ids: List<String>) -> Unit): ReorderState {
    val scope = rememberCoroutineScope()
    val haptics = rememberNsHaptics()
    val commit by rememberUpdatedState(onCommit)
    return remember(list, haptics) { ReorderState(list, scope, haptics) { g, ids -> commit(g, ids) } }
}
