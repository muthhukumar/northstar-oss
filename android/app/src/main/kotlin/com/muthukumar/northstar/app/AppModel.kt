package com.muthukumar.northstar.app

import com.muthukumar.northstar.data.AuthService
import com.muthukumar.northstar.data.AuthState
import com.muthukumar.northstar.data.StoreSnapshot
import com.muthukumar.northstar.data.TaskStore
import com.muthukumar.northstar.domain.Change
import com.muthukumar.northstar.domain.TaskOps
import com.muthukumar.northstar.model.Area
import com.muthukumar.northstar.model.Project
import com.muthukumar.northstar.model.Settings
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.TaskStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** How long a completed row stays in place before it collapses (design-system §9.4). */
const val COMPLETION_HOLD_MS = 1200L

/**
 * App-wide state and actions. Screens read [ui] and call the action methods; every action returns
 * the [Change] it applied so the caller can offer Undo.
 */
class AppModel(
    val store: TaskStore,
    val auth: AuthService,
    val ops: TaskOps,
    private val settingsRepo: SettingsRepo,
    private val scope: CoroutineScope,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    fun now(): Instant = Instant.now()

    private val _today = MutableStateFlow(LocalDate.now(zone))
    val today: StateFlow<LocalDate> = _today

    val settings: StateFlow<Settings?> = settingsRepo.settings.stateIn(scope, SharingStarted.Eagerly, null)

    /**
     * Tasks completed in the last [COMPLETION_HOLD_MS], keyed by id, holding the *open* copy so views keep
     * listing them in place (rendered as done) until the hold ends.
     */
    private val holding = MutableStateFlow<Map<String, Task>>(emptyMap())
    private val holdJobs = mutableMapOf<String, Job>()

    data class Ui(val snapshot: StoreSnapshot, val viewTasks: Collection<Task>, val holdingIds: Set<String>)

    val ui: StateFlow<Ui> = combine(store.snapshot, holding) { s, h ->
        Ui(s, (s.tasks + h).values, h.keys)
    }.stateIn(scope, SharingStarted.Eagerly, Ui(StoreSnapshot(), emptyList(), emptySet()))

    init {
        scope.launch {
            auth.state.collect { st ->
                when (st) {
                    is AuthState.SignedIn -> store.start(st.account.uid)
                    AuthState.SignedOut -> store.stop()
                    AuthState.Loading -> Unit
                }
            }
        }
        // Auto rollover (Settings): once the data is loaded each day, overdue tasks move to today.
        scope.launch {
            combine(store.snapshot, settings, _today) { snap, st, day -> Triple(snap.loaded, st?.autoRollover == true, day) }
                .collect { (loaded, on, day) ->
                    if (!loaded || !on || lastRollover == day) return@collect
                    lastRollover = day
                    val tasks = store.snapshot.value.tasks.values
                    if (com.muthukumar.northstar.domain.todayView(tasks, day).fromEarlier.isNotEmpty()) store.apply(ops.rollover(tasks, day, now()))
                }
        }
        // Midnight tick so Today rolls over while the app is open.
        scope.launch {
            while (true) {
                val now = LocalDateTime.now(zone)
                val next = now.toLocalDate().plusDays(1).atStartOfDay()
                delay(Duration.between(now, next).toMillis().coerceAtLeast(1000) + 500)
                _today.value = LocalDate.now(zone)
            }
        }
    }

    private var lastRollover: LocalDate? = null

    fun refreshToday() { _today.value = LocalDate.now(zone) }

    /** Set by a notification tap; the shell opens it (null task id = go to Today) and clears it. */
    data class OpenRequest(val taskId: String?, val quickAdd: String? = null, val search: Boolean = false, val at: Long = System.nanoTime())
    private val _openRequest = kotlinx.coroutines.flow.MutableStateFlow<OpenRequest?>(null)
    val openRequest: StateFlow<OpenRequest?> = _openRequest
    fun requestOpen(taskId: String?) { _openRequest.value = OpenRequest(taskId) }
    /** Widget, launcher shortcut or share sheet: open Quick Add, optionally prefilled. */
    fun requestQuickAdd(text: String = "") { _openRequest.value = OpenRequest(null, quickAdd = text) }
    fun requestSearch() { _openRequest.value = OpenRequest(null, search = true) }
    fun consumeOpen() { _openRequest.value = null }

    /** Title left in New task when it was closed without saving; restored next time. */
    var newTaskDraft: String = ""
    /** The pending Move screen request (see ui/sheets/MovePickerScreen.kt). */
    var moveRequest: com.muthukumar.northstar.ui.sheets.MoveRequest? = null
    /** Screen state that must outlive the screen being covered by another route (e.g. a review session under Move). */
    val screenState = HashMap<String, Any>()
    /** Runs [block] once the current screen slide has finished. */
    fun afterTransition(block: () -> Unit) { scope.launch { kotlinx.coroutines.delay(340); block() } }

    fun task(id: String): Task? = store.snapshot.value.tasks[id]

    fun apply(change: Change) = store.apply(change)

    fun undo(change: Change) {
        change.undo.forEach { cancelHold(it.id) }
        // Fresh updatedAt: the Mac app syncs by "changed since", so a restored old version must look new.
        val at = now()
        store.apply(Change(writes = change.undo.map { it.copy(updatedAt = at) }, undo = emptyList(), deletes = change.undoDeletes))
    }

    // ------------------------------------------------------------ actions

    /** [hold] = keep the row in place for the completion hold (false for swipe, where the row already flew out). */
    fun setDone(task: Task, done: Boolean, hold: Boolean = true): Change {
        val current = task(task.id) ?: task
        return if (done) {
            val change = ops.complete(current, now())
            if (hold && current.status == TaskStatus.Open) hold(current)
            store.apply(change)
            change
        } else {
            cancelHold(task.id)
            val change = if (current.status == TaskStatus.Open) Change(emptyList(), emptyList()) else ops.uncomplete(current, now())
            store.apply(change)
            change
        }
    }

    fun skip(task: Task): Change = ops.complete(task, now(), skip = true).also { store.apply(it) }

    private fun hold(open: Task) {
        holding.update { it + (open.id to open) }
        holdJobs.remove(open.id)?.cancel()
        holdJobs[open.id] = scope.launch {
            delay(COMPLETION_HOLD_MS)
            holding.update { it - open.id }
            holdJobs.remove(open.id)
        }
    }

    private fun cancelHold(id: String) {
        holdJobs.remove(id)?.cancel()
        holding.update { it - id }
    }

    fun create(task: Task): Change = ops.create(task, now()).also { store.apply(it) }
    fun edit(before: Task, after: Task, what: String = "Edited"): Change = ops.edit(before, after, now(), what).also { store.apply(it) }
    fun trash(task: Task): Change = ops.trash(task, now()).also { cancelHold(task.id); store.apply(it) }
    fun restore(task: Task): Change = ops.restore(task, now()).also { store.apply(it) }
    fun deleteForever(task: Task): Change = Change(emptyList(), listOf(task), deletes = listOf(task.id)).also { store.apply(it) }
    fun emptyTrash(): Change {
        val trashed = store.snapshot.value.tasks.values.filter { it.status == TaskStatus.Trashed }
        return Change(emptyList(), trashed, deletes = trashed.map { it.id }).also { store.apply(it) }
    }
    fun toggleNorthStar(task: Task): Change =
        ops.setNorthStar(task, store.snapshot.value.tasks.values, today.value, now()).also { store.apply(it) }
    fun rollover(): Change = ops.rollover(store.snapshot.value.tasks.values, today.value, now()).also { store.apply(it) }

    // ------------------------------------------------------------ bulk & order

    /** Applies [transform] to many tasks as one change (one Undo). */
    fun bulkEdit(tasks: List<Task>, what: String, transform: (Task) -> Task): Change {
        val t = now()
        val writes = tasks.map { ops.edit(it, transform(it), t, what).writes.single() }
        return Change(writes, tasks).also { store.apply(it) }
    }

    fun bulkComplete(tasks: List<Task>): Change {
        val changes = tasks.map { ops.complete(it, now()) }
        return Change(changes.flatMap { it.writes }, changes.flatMap { it.undo }, undoDeletes = changes.flatMap { it.undoDeletes }).also { store.apply(it) }
    }

    fun bulkTrash(tasks: List<Task>): Change {
        val changes = tasks.map { ops.trash(it, now()) }
        return Change(changes.flatMap { it.writes }, changes.flatMap { it.undo }).also { store.apply(it) }
    }

    /**
     * Writes a new manual order for [ids] (in that order). [today] = Today's own order field,
     * so reordering Today doesn't disturb project order.
     */
    fun reorder(ids: List<String>, today: Boolean): Change {
        val all = store.snapshot.value.tasks
        val before = ids.mapNotNull { all[it] }
        val base = System.currentTimeMillis().toDouble()
        val writes = before.mapIndexed { i, t ->
            if (today) t.copy(todayOrder = i.toDouble(), updatedAt = now()) else t.copy(order = base + i, updatedAt = now())
        }
        return Change(writes, before).also { store.apply(it) }
    }

    // ------------------------------------------------------------ structure (areas, projects, sections)

    fun newId() = ops.newId()

    fun saveFilter(filter: com.muthukumar.northstar.model.SavedFilter) = store.saveFilter(filter)

    fun deleteFilter(filter: com.muthukumar.northstar.model.SavedFilter): () -> Unit {
        store.deleteFilter(filter.id)
        return { store.saveFilter(filter) }
    }

    /** Context for running filter queries against the current data. */
    fun filterContext(): com.muthukumar.northstar.domain.FilterQuery.Context {
        val s = store.snapshot.value
        return com.muthukumar.northstar.domain.FilterQuery.Context(
            today.value, s.projects, s.areas, s.tasks.values.mapNotNull { it.parentId }.toSet(),
        )
    }

    fun saveArea(area: Area): () -> Unit {
        val before = store.snapshot.value.areas.firstOrNull { it.id == area.id }
        store.saveArea(area)
        return { if (before == null) store.deleteArea(area.id) else store.saveArea(before) }
    }

    /** Deleting an area keeps its projects and tasks; they just lose the area. */
    fun deleteArea(area: Area): () -> Unit {
        val s = store.snapshot.value
        val projects = s.projects.filter { it.areaId == area.id }
        val tasks = s.tasks.values.filter { it.areaId == area.id }
        projects.forEach { store.saveProject(it.copy(areaId = null)) }
        val change = Change(tasks.map { it.copy(areaId = null, updatedAt = now()) }, tasks)
        store.apply(change)
        store.deleteArea(area.id)
        return { store.saveArea(area); projects.forEach { store.saveProject(it) }; undo(change) }
    }

    fun saveProject(project: Project): () -> Unit {
        val before = store.snapshot.value.projects.firstOrNull { it.id == project.id }
        store.saveProject(project)
        return { if (before == null) store.deleteProject(project.id) else store.saveProject(before) }
    }

    /** Deleting a project moves its open tasks to Trash (restorable for 30 days). */
    fun deleteProject(project: Project): () -> Unit {
        val tasks = store.snapshot.value.tasks.values.filter { it.projectId == project.id && it.status == TaskStatus.Open }
        val change = bulkTrash(tasks)
        store.deleteProject(project.id)
        return { store.saveProject(project); undo(change) }
    }

    /** Completing a project completes its open tasks too. */
    fun completeProject(project: Project): () -> Unit {
        val tasks = store.snapshot.value.tasks.values.filter { it.projectId == project.id && it.status == TaskStatus.Open }
        val change = bulkComplete(tasks)
        store.saveProject(project.copy(completed = true))
        return { store.saveProject(project); undo(change) }
    }

    /** Deleting a section keeps its tasks in the project (no section). */
    fun deleteSection(project: Project, sectionId: String): () -> Unit {
        val tasks = store.snapshot.value.tasks.values.filter { it.projectId == project.id && it.sectionId == sectionId }
        val change = bulkEdit(tasks, "Section removed") { it.copy(sectionId = null) }
        store.saveProject(project.copy(sections = project.sections.filter { it.id != sectionId }))
        return { store.saveProject(project); undo(change) }
    }

    fun updateSettings(transform: (Settings) -> Settings) { scope.launch { settingsRepo.update(transform) } }
    /** Same, but waits for the write (used before sign-up so Setup isn't skipped by the old flag). */
    suspend fun updateSettingsNow(transform: (Settings) -> Settings) = settingsRepo.update(transform)

    // ------------------------------------------------------------ import / export

    suspend fun exportData(): com.muthukumar.northstar.data.Transfer.Data {
        val s = store.snapshot.value
        return com.muthukumar.northstar.data.Transfer.Data(store.allTasks(), s.areas, s.projects, s.filters)
    }

    fun planImport(text: String, fileName: String?): com.muthukumar.northstar.data.Transfer.Plan {
        val s = store.snapshot.value
        val existing = com.muthukumar.northstar.data.Transfer.Data(s.tasks.values.toList(), s.areas, s.projects, s.filters)
        val plan = com.muthukumar.northstar.data.Transfer.plan(text, fileName, existing, today.value, now(), ::newId)
        // Todoist exports one project per file and leave its name out: use the file's name.
        val base = fileName?.substringBeforeLast('.')?.trim()?.takeIf { it.isNotEmpty() }
        return if (base != null) com.muthukumar.northstar.data.Transfer.renameProject(plan, com.muthukumar.northstar.data.Transfer.TODOIST_PROJECT, base) else plan
    }

    /** Writes the plan; returns an undo that removes what was added and restores what was replaced. */
    fun applyImport(plan: com.muthukumar.northstar.data.Transfer.Plan): () -> Unit {
        val s = store.snapshot.value
        val oldAreas = plan.areas.mapNotNull { a -> s.areas.firstOrNull { it.id == a.id } }
        val oldProjects = plan.projects.mapNotNull { p -> s.projects.firstOrNull { it.id == p.id } }
        plan.areas.forEach(store::saveArea)
        plan.projects.forEach(store::saveProject)
        plan.filters.forEach(store::saveFilter)
        val replaced = plan.tasks.mapNotNull { s.tasks[it.id] }
        val replacedIds = replaced.map { it.id }.toSet()
        val change = Change(writes = plan.tasks, undo = replaced, undoDeletes = plan.tasks.map { it.id }.filter { it !in replacedIds })
        store.apply(change)
        return {
            undo(change)
            plan.filters.forEach { store.deleteFilter(it.id) }
            plan.projects.forEach { p -> oldProjects.firstOrNull { it.id == p.id }?.let(store::saveProject) ?: store.deleteProject(p.id) }
            plan.areas.forEach { a -> oldAreas.firstOrNull { it.id == a.id }?.let(store::saveArea) ?: store.deleteArea(a.id) }
        }
    }

    // ------------------------------------------------------------ attachments

    /** Ids of attachments still uploading, for the spinner in Task detail. */
    private val _uploading = MutableStateFlow<Set<String>>(emptySet())
    val uploading: StateFlow<Set<String>> = _uploading

    /** Adds the attachment right away (with a local copy), then uploads; the row shows progress until done. */
    fun attach(task: Task, name: String, mime: String, bytes: ByteArray, cacheDir: java.io.File, onError: (String) -> Unit) {
        val id = newId()
        val local = java.io.File(java.io.File(java.io.File(cacheDir, "attachments"), id), name.replace('/', '_')).apply { parentFile?.mkdirs(); writeBytes(bytes) }
        val pending = com.muthukumar.northstar.model.Attachment(id, name, bytes.size.toLong(), mime, storagePath = null, localUri = local.absolutePath)
        task(task.id)?.let { cur -> store.apply(ops.edit(cur, cur.copy(attachments = cur.attachments + pending), now(), "Attached $name")) }
        _uploading.update { it + id }
        scope.launch {
            val path = runCatching { store.uploadAttachment(task.id, id, mime, bytes) }
            _uploading.update { it - id }
            val cur = task(task.id) ?: return@launch
            path.onSuccess { p ->
                store.apply(Change(listOf(cur.copy(attachments = cur.attachments.map { if (it.id == id) it.copy(storagePath = p) else it }, updatedAt = now())), listOf(cur)))
            }.onFailure { e ->
                store.apply(Change(listOf(cur.copy(attachments = cur.attachments.filter { it.id != id }, updatedAt = now())), listOf(cur)))
                local.delete()
                onError("Couldn't upload $name" + (e.message?.let { " · $it" } ?: ""))
            }
        }
    }

    suspend fun openAttachment(a: com.muthukumar.northstar.model.Attachment, cacheDir: java.io.File): java.io.File {
        a.localUri?.let { java.io.File(it) }?.takeIf { it.exists() }?.let { return it }
        val path = a.storagePath ?: throw java.io.FileNotFoundException("Still uploading")
        return store.fetchAttachment(path, java.io.File(cacheDir, "attachments"), a.name)
    }

    /** Removes from the task now; the stored file is deleted once the undo window has passed (and undo wasn't used). */
    fun detach(task: Task, a: com.muthukumar.northstar.model.Attachment): Change {
        val cur = task(task.id) ?: task
        val change = ops.edit(cur, cur.copy(attachments = cur.attachments.filter { it.id != a.id }), now(), "Removed ${a.name}")
        store.apply(change)
        a.storagePath?.let { p ->
            scope.launch {
                delay(15_000)
                if (task(task.id)?.attachments?.none { it.id == a.id } != false) store.deleteAttachment(p)
            }
        }
        return change
    }
}
