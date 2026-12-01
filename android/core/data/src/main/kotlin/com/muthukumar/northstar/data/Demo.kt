package com.muthukumar.northstar.data

import com.muthukumar.northstar.domain.Change
import com.muthukumar.northstar.model.Area
import com.muthukumar.northstar.model.ChecklistItem
import com.muthukumar.northstar.model.Frequency
import com.muthukumar.northstar.model.Project
import com.muthukumar.northstar.model.ProjectColor
import com.muthukumar.northstar.model.Recurrence
import com.muthukumar.northstar.model.Reminder
import com.muthukumar.northstar.model.RepeatMode
import com.muthukumar.northstar.model.SavedFilter
import com.muthukumar.northstar.model.Section
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.TaskStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** In-memory store with sample data. Used by the `-Pbackend=demo` build for emulator checks. */
class DemoTaskStore(private val clock: () -> Instant = Instant::now, private val zone: ZoneId = ZoneId.systemDefault()) : TaskStore {
    private val _snapshot = MutableStateFlow(StoreSnapshot())
    override val snapshot: StateFlow<StoreSnapshot> = _snapshot.asStateFlow()
    private val _sync = MutableStateFlow(SyncState())
    override val sync: StateFlow<SyncState> = _sync.asStateFlow()

    override fun start(uid: String) {
        if (_snapshot.value.loaded) return
        // A demo "Create account" starts empty, so first-run setup can be seen.
        _snapshot.value = if (uid == "new") StoreSnapshot(loaded = true) else DemoData.build(LocalDate.ofInstant(clock(), zone), clock())
    }
    override fun stop() { _snapshot.value = StoreSnapshot() }

    override fun apply(change: Change) = _snapshot.update { s ->
        s.copy(tasks = s.tasks + change.writes.associateBy { it.id } - change.deletes.toSet())
    }
    override fun saveArea(area: Area) = _snapshot.update { s -> s.copy(areas = (s.areas.filter { it.id != area.id } + area).sortedBy { it.order }) }
    override fun deleteArea(id: String) = _snapshot.update { s -> s.copy(areas = s.areas.filter { it.id != id }) }
    override fun saveProject(project: Project) = _snapshot.update { s -> s.copy(projects = (s.projects.filter { it.id != project.id } + project).sortedBy { it.order }) }
    override fun deleteProject(id: String) = _snapshot.update { s -> s.copy(projects = s.projects.filter { it.id != id }) }
    override fun saveFilter(filter: SavedFilter) = _snapshot.update { s -> s.copy(filters = (s.filters.filter { it.id != filter.id } + filter).sortedBy { it.order }) }
    override fun deleteFilter(id: String) = _snapshot.update { s -> s.copy(filters = s.filters.filter { it.id != id }) }
    override suspend fun wipe() { _snapshot.value = StoreSnapshot(loaded = true) }

    // Demo attachments live in memory (gone on restart, like the rest of the demo data).
    private val files = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
    override suspend fun uploadAttachment(taskId: String, attachmentId: String, mime: String, bytes: ByteArray): String {
        kotlinx.coroutines.delay(600) // feel the upload state
        return "demo/$taskId/$attachmentId".also { files[it] = bytes }
    }
    override suspend fun fetchAttachment(path: String, dir: java.io.File, fileName: String): java.io.File {
        val f = java.io.File(java.io.File(dir, path.substringAfterLast('/')), fileName.replace('/', '_')).apply { parentFile?.mkdirs() }
        if (!f.exists()) f.writeBytes(files[path] ?: throw java.io.FileNotFoundException("Demo file is gone (demo data resets on restart)."))
        return f
    }
    override suspend fun deleteAttachment(path: String) { files.remove(path) }
}

/** Demo sign-in: any email and a password of 8+ characters. Starts signed in so screenshots are quick. */
class DemoAuthService(startSignedIn: Boolean = true) : AuthService {
    private val demo = Account("demo", "you@example.com", verified = true)
    private val _state = MutableStateFlow<AuthState>(if (startSignedIn) AuthState.SignedIn(demo) else AuthState.SignedOut)
    override val state: StateFlow<AuthState> = _state.asStateFlow()
    override suspend fun signIn(email: String, password: String) {
        if (password.length < 8) throw AuthError("Email or password is wrong.", AuthError.Field.Password)
        _state.value = AuthState.SignedIn(demo.copy(email = email))
    }
    override suspend fun createAccount(email: String, password: String) {
        if (password.length < 8) throw AuthError("Use at least 8 characters.", AuthError.Field.Password)
        _state.value = AuthState.SignedIn(demo.copy(uid = "new", email = email, verified = false))
    }
    override suspend fun sendReset(email: String) = Unit
    override suspend fun sendVerification() = Unit
    override suspend fun reload() { (state.value as? AuthState.SignedIn)?.let { _state.value = it.copy(account = it.account.copy(verified = true)) } }
    override fun signOut() { _state.value = AuthState.SignedOut }
    override suspend fun deleteAccount(password: String) { _state.value = AuthState.SignedOut }
}

object DemoData {
    fun build(today: LocalDate, now: Instant): StoreSnapshot {
        val areas = listOf(
            Area("home", "Home", ProjectColor.Sand, 1.0),
            Area("work", "Work", ProjectColor.Sky, 2.0),
            Area("health", "Health", ProjectColor.Sage, 3.0),
        )
        val projects = listOf(
            Project("move", "Move flat", "home", ProjectColor.Mint, deadline = today.plusDays(19), order = 1.0,
                sections = listOf(Section("pack", "Packing", 1.0), Section("admin", "Admin", 2.0))),
            Project("q4", "Q4 report", "work", ProjectColor.Lilac, deadline = today.plusDays(2), order = 2.0),
            Project("site", "Portfolio site", "work", ProjectColor.Coral, order = 3.0),
            Project("run", "Half marathon", "health", ProjectColor.Rose, deadline = today.plusDays(68), order = 4.0),
        )
        var n = 0
        fun t(
            title: String, due: LocalDate? = null, project: String? = null, area: String? = null, p: Int = 4,
            tags: List<String> = emptyList(), notes: String = "", evening: Boolean = false, someday: Boolean = false,
            time: LocalTime? = null, deadline: LocalDate? = null, start: LocalDate? = null, section: String? = null,
            checklist: List<ChecklistItem> = emptyList(), rec: Recurrence? = null, north: Boolean = false,
            status: TaskStatus = TaskStatus.Open, doneDaysAgo: Long? = null, ageHours: Long = 6, parent: String? = null,
            reminders: List<Reminder> = emptyList(),
        ): Task {
            n++
            val created = now.minusSeconds(ageHours * 3600 + n * 60L)
            return Task(
                id = "demo$n", title = title, notes = notes, status = status, priority = p, due = due, dueTime = time,
                start = start, deadline = deadline, evening = evening, someday = someday, areaId = area, projectId = project,
                sectionId = section, parentId = parent, tags = tags, checklist = checklist, recurrence = rec, reminders = reminders,
                order = n.toDouble(), northStarOn = if (north) today else null, createdAt = created, updatedAt = created,
                completedAt = doneDaysAgo?.let { now.minusSeconds(it * 86400 + n * 900L) },
                trashedAt = if (status == TaskStatus.Trashed) now.minusSeconds(3 * 86400) else null,
                trashedFrom = if (status == TaskStatus.Trashed) TaskStatus.Open else null,
            )
        }
        val c = { text: String, done: Boolean -> ChecklistItem("c" + text.hashCode(), text, done) }
        val tasks = listOf(
            t("Draft the Q4 narrative section", today, "q4", p = 1, north = true, time = LocalTime.of(10, 0),
                notes = "Lead with the **retention** numbers, then the two launches.\n\n- Keep it under 2 pages\n- Link the dashboard",
                checklist = listOf(c("Pull retention numbers", true), c("Outline", true), c("First draft", false), c("Send to Priya", false)),
                reminders = listOf(Reminder.Before(30))),
            t("Book the van for moving day", today.minusDays(2), "move", section = "admin", p = 2, tags = listOf("calls")),
            t("Reply to the landlord about the deposit", today.minusDays(1), "move", section = "admin", tags = listOf("email")),
            t("Review Sam's design PR", today, "site", p = 2, time = LocalTime.of(14, 30), tags = listOf("deep-work")),
            t("Pick up dry cleaning", today, area = "home", tags = listOf("errands")),
            t("30 min easy run", today, "run", rec = Recurrence(Frequency.Weekly, weekdays = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SATURDAY))),
            t("Water the plants", today, area = "home", rec = Recurrence(Frequency.Daily, interval = 3, mode = RepeatMode.AfterCompletion)),
            t("Call Mum", today, evening = true, tags = listOf("calls")),
            t("Read 20 pages", today, area = "health", evening = true, rec = Recurrence(Frequency.Daily)),
            t("Finalise slide deck", today.plusDays(1), "q4", p = 1, deadline = today.plusDays(2)),
            t("Submit expense report", null, area = "work", deadline = today.plusDays(1), p = 2),
            t("Order packing boxes", today.plusDays(1), "move", section = "pack"),
            t("Label kitchen boxes", today.plusDays(3), "move", section = "pack", checklist = listOf(c("Plates", false), c("Glasses", false), c("Pans", false))),
            t("Dentist check-up", today.plusDays(4), area = "health", time = LocalTime.of(9, 15)),
            t("Write case study: onboarding redesign", today.plusDays(6), "site", tags = listOf("deep-work")),
            t("Long run 14 km", today.plusDays(5), "run", p = 2),
            t("Renew passport", today.plusDays(23), area = "home", deadline = today.plusDays(40)),
            t("Quarterly planning offsite", today.plusDays(45), area = "work"),
            t("Update CV", null, area = "work"),
            t("Fix the squeaky door", null, area = "home", tags = listOf("errands")),
            t("Research foam rollers", null, "run"),
            t("Set up new router", null, "move", section = "admin", start = today.plusDays(10)),
            t("Learn to make sourdough", someday = true),
            t("Trip to Lisbon", someday = true, notes = "Spring? Check flights in January."),
            t("Try the climbing gym", someday = true, area = "health"),
            t("Idea: weekly newsletter for the team", ageHours = 80),
            t("Look into a standing desk", ageHours = 30),
            t("Buy birthday present for Alex", ageHours = 2),
            t("Send invoice #142", status = TaskStatus.Done, doneDaysAgo = 0, area = "work"),
            t("Book physio", status = TaskStatus.Done, doneDaysAgo = 0, area = "health"),
            t("Measure the new bedroom", status = TaskStatus.Done, doneDaysAgo = 1, project = "move", section = "admin"),
            t("Interval session 6×400m", status = TaskStatus.Done, doneDaysAgo = 2, project = "run"),
            t("Collect references", status = TaskStatus.Done, doneDaysAgo = 3, project = "site"),
            t("Old shopping list", status = TaskStatus.Trashed),
        )
        val sub = listOf(
            t("Get quotes from 3 companies", today.minusDays(2), "move", section = "admin", parent = "demo2"),
        )
        val filters = listOf(
            SavedFilter("f1", "Deep work this week", "@deep-work due:<=7d", 1.0),
            SavedFilter("f2", "Calls", "@calls", 2.0),
        )
        // Twelve weeks of finished work so Insights and the Logbook look lived-in. Seeded: same every launch.
        val rnd = java.util.Random(7)
        val history = (4L..83L).flatMap { daysAgo ->
            val busy = if (rnd.nextInt(10) < 2) 0 else 1 + rnd.nextInt(if (daysAgo < 28) 6 else 4)
            (0 until busy).map { i ->
                val hour = listOf(8, 10, 11, 14, 16, 19, 21)[rnd.nextInt(7)]
                val at = today.minusDays(daysAgo).atTime(hour, rnd.nextInt(60)).atZone(java.time.ZoneId.systemDefault()).toInstant()
                Task(id = "hist$daysAgo-$i", title = listOf("Inbox sweep", "Workout", "Reply to emails", "Groceries", "Review PRs", "Read 20 pages", "Laundry")[rnd.nextInt(7)],
                    status = TaskStatus.Done, areaId = listOf("work", "home", "health")[rnd.nextInt(3)], completedAt = at, createdAt = at, updatedAt = at)
            }
        }
        return StoreSnapshot((tasks + sub + history).associateBy { it.id }, areas, projects, filters, loaded = true)
    }
}
