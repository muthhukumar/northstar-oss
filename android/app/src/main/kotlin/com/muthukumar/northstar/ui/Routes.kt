package com.muthukumar.northstar.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import com.muthukumar.northstar.design.components.NsSnackbarState
import com.muthukumar.northstar.domain.Change

enum class Tab { Inbox, Today, Upcoming, Browse }

sealed interface Route {
    data object Inbox : Route
    data object Today : Route
    data object Upcoming : Route
    data object Browse : Route
    data object Anytime : Route
    data object Someday : Route
    data object Logbook : Route
    data object Trash : Route
    data object Settings : Route
    data class Detail(val taskId: String) : Route
    data class Project(val projectId: String) : Route
    data class Area(val areaId: String) : Route
    data class Tag(val tag: String) : Route
    /** Card-by-card review: overdue tasks (From earlier) or the Inbox. */
    data class Review(val inbox: Boolean) : Route
    data class Search(val query: String = "") : Route
    data class Filter(val filterId: String) : Route
    /** Filter builder: edit [filterId], or a new filter seeded with [query]. */
    data class FilterEdit(val filterId: String? = null, val query: String = "") : Route
    data object Insights : Route
    /** Pick unscheduled tasks to do on [date] (Upcoming → Add on a day). */
    data class PlanDay(val date: java.time.LocalDate) : Route
    /** Full-screen "Move to" (see MovePickerScreen); the request lives on AppModel. */
    data object MovePicker : Route
    data object WeeklyReview : Route
    /** Full-screen task creation (replaces the Quick Add sheet). */
    data class NewTask(val defaults: QuickAddDefaults = QuickAddDefaults()) : Route
}

fun Tab.root(): Route = when (this) { Tab.Inbox -> Route.Inbox; Tab.Today -> Route.Today; Tab.Upcoming -> Route.Upcoming; Tab.Browse -> Route.Browse }

/** Navigation and feedback actions available to every screen. */
@Stable
interface AppNav {
    fun push(route: Route)
    fun pop()
    fun openTask(id: String) = push(Route.Detail(id))
    fun quickAdd(defaults: QuickAddDefaults = QuickAddDefaults())
    val snack: NsSnackbarState
    /** Shows "[message] · Undo" for a change. */
    fun undoable(message: String, change: Change)
    /** Same, for structure changes that undo through a callback. */
    fun undoable(message: String, undo: () -> Unit)
    /** Multi-select shared by every list; the bulk bar lives in the shell. */
    val selection: SelectionState
}

/** Prefills for Quick Add depending on where it was opened. */
data class QuickAddDefaults(
    val today: Boolean = false,
    val evening: Boolean = false,
    val projectId: String? = null,
    val areaId: String? = null,
    val sectionId: String? = null,
    val tag: String? = null,
    val due: java.time.LocalDate? = null,
    val parentId: String? = null,
    /** Prefilled text (share sheet). */
    val text: String = "",
)

val LocalAppNav = staticCompositionLocalOf<AppNav> { error("no AppNav") }

@Composable
fun nav(): AppNav = LocalAppNav.current

val LocalAppModel = staticCompositionLocalOf<com.muthukumar.northstar.app.AppModel> { error("no AppModel") }

/** Selected task ids for multi-select. Empty = not selecting. */
@Stable
class SelectionState {
    var ids by androidx.compose.runtime.mutableStateOf<Set<String>>(emptySet())
        private set
    val active get() = ids.isNotEmpty()
    fun toggle(id: String) { ids = if (id in ids) ids - id else ids + id }
    fun start(id: String) { ids = setOf(id) }
    fun clear() { ids = emptySet() }
}
