package com.muthukumar.northstar.data

import com.muthukumar.northstar.domain.Change
import com.muthukumar.northstar.model.Area
import com.muthukumar.northstar.model.Project
import com.muthukumar.northstar.model.SavedFilter
import com.muthukumar.northstar.model.Task
import kotlinx.coroutines.flow.StateFlow

/** Everything the app shows, held in memory from one listener per collection (single user). */
data class StoreSnapshot(
    val tasks: Map<String, Task> = emptyMap(),
    val areas: List<Area> = emptyList(),
    val projects: List<Project> = emptyList(),
    val filters: List<SavedFilter> = emptyList(),
    val loaded: Boolean = false,
)

/** Offline / pending-write state for the sync indicator. */
data class SyncState(val online: Boolean = true, val pendingWrites: Boolean = false, val error: String? = null)

/**
 * The single source of truth for user data. Writes are optimistic: [snapshot] reflects them
 * immediately, and the backend catches up (Firestore's local cache, or memory for the demo).
 */
interface TaskStore {
    val snapshot: StateFlow<StoreSnapshot>
    val sync: StateFlow<SyncState>

    /** Start listening for [uid]'s data. Idempotent. */
    fun start(uid: String)
    fun stop()

    fun apply(change: Change)
    fun saveArea(area: Area)
    fun deleteArea(id: String)
    fun saveProject(project: Project)
    fun deleteProject(id: String)
    fun saveFilter(filter: SavedFilter)
    fun deleteFilter(id: String)

    /** Deletes every document for the signed-in user (Delete account). */
    suspend fun wipe()

    /** Every task, including the whole Logbook (for export). */
    suspend fun allTasks(): List<Task> = snapshot.value.tasks.values.toList()

    /** Uploads a file for [taskId] and returns its storage path (25 MB cap, see storage.rules). */
    suspend fun uploadAttachment(taskId: String, attachmentId: String, mime: String, bytes: ByteArray): String

    /** Downloads (or reuses) the file into [dir] and returns it, ready to hand to a viewer. */
    suspend fun fetchAttachment(path: String, dir: java.io.File, fileName: String): java.io.File

    suspend fun deleteAttachment(path: String)
}

fun StoreSnapshot.task(id: String): Task? = tasks[id]
