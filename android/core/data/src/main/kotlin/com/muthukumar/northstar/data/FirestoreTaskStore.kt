package com.muthukumar.northstar.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestoreSettings
import com.muthukumar.northstar.domain.Change
import com.muthukumar.northstar.model.Area
import com.muthukumar.northstar.model.Project
import com.muthukumar.northstar.model.SavedFilter
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.TaskStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.util.Date

/**
 * Firestore-backed store. Data lives at users/{uid}/{tasks,areas,projects,filters}. The persistent
 * cache makes every write land locally first (optimistic, offline-first); listeners deliver the
 * merged result. Open and trashed tasks plus the last [RECENT_DONE_DAYS] of completions are kept
 * live in memory; older Logbook pages are fetched on demand.
 */
class FirestoreTaskStore(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) : TaskStore {

    init {
        runCatching {
            db.firestoreSettings = firestoreSettings { setLocalCacheSettings(PersistentCacheSettings.newBuilder().setSizeBytes(100L * 1024 * 1024).build()) }
        }
    }

    private val codec = Codec(object : Codec.Instants {
        override fun write(i: Instant): Any = Timestamp(Date.from(i))
        override fun read(v: Any?): Instant? = when (v) {
            is Timestamp -> v.toDate().toInstant()
            is Date -> v.toInstant()
            is String -> runCatching { Instant.parse(v) }.getOrNull()
            else -> null
        }
    })

    private val _snapshot = MutableStateFlow(StoreSnapshot())
    override val snapshot: StateFlow<StoreSnapshot> = _snapshot.asStateFlow()
    private val _sync = MutableStateFlow(SyncState())
    override val sync: StateFlow<SyncState> = _sync.asStateFlow()

    private var uid: String? = null
    private val listeners = mutableListOf<ListenerRegistration>()
    private var openTasks: Map<String, Task> = emptyMap()
    private var recentDone: Map<String, Task> = emptyMap()
    private val loadedParts = mutableSetOf<String>()

    private fun user() = db.collection("users").document(uid ?: error("not started"))

    override fun start(uid: String) {
        if (this.uid == uid) return
        stop()
        this.uid = uid
        val tasks = user().collection("tasks")
        listeners += tasks.whereIn("status", listOf("open", "trashed")).addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
            if (err != null) { _sync.update { it.copy(error = err.message) }; publish("open"); return@addSnapshotListener }
            snap ?: return@addSnapshotListener
            openTasks = snap.documents.associate { it.id to codec.decodeTask(it.id, it.data.orEmpty()) }
            _sync.value = SyncState(online = !snap.metadata.isFromCache, pendingWrites = snap.metadata.hasPendingWrites(), error = null)
            publish("open")
        }
        val since = Timestamp(Date.from(Instant.now().minusSeconds(RECENT_DONE_DAYS * 86400)))
        // Single-field filter only (no composite index needed); status is filtered here.
        listeners += tasks.whereGreaterThan("completedAt", since)
            .addSnapshotListener { snap, err ->
                if (err != null) { _sync.update { it.copy(error = err.message) }; publish("done"); return@addSnapshotListener }
                snap ?: return@addSnapshotListener
                recentDone = snap.documents.map { codec.decodeTask(it.id, it.data.orEmpty()) }
                    .filter { it.status == TaskStatus.Done || it.status == TaskStatus.Skipped }.associateBy { it.id }
                publish("done")
            }
        listeners += user().collection("areas").addSnapshotListener { snap, err ->
            if (err != null) { _sync.update { it.copy(error = err.message) }; publish("areas"); return@addSnapshotListener }
            snap ?: return@addSnapshotListener
            _snapshot.update { s -> s.copy(areas = snap.documents.map { codec.decodeArea(it.id, it.data.orEmpty()) }.sortedBy { it.order }) }
            publish("areas")
        }
        listeners += user().collection("projects").addSnapshotListener { snap, err ->
            if (err != null) { _sync.update { it.copy(error = err.message) }; publish("projects"); return@addSnapshotListener }
            snap ?: return@addSnapshotListener
            _snapshot.update { s -> s.copy(projects = snap.documents.map { codec.decodeProject(it.id, it.data.orEmpty()) }.sortedBy { it.order }) }
            publish("projects")
        }
        listeners += user().collection("filters").addSnapshotListener { snap, err ->
            if (err != null) { _sync.update { it.copy(error = err.message) }; publish("filters"); return@addSnapshotListener }
            snap ?: return@addSnapshotListener
            _snapshot.update { s -> s.copy(filters = snap.documents.map { codec.decodeFilter(it.id, it.data.orEmpty()) }.sortedBy { it.order }) }
            publish("filters")
        }
    }

    private fun publish(part: String) {
        loadedParts += part
        _snapshot.update { it.copy(tasks = recentDone + openTasks, loaded = loadedParts.containsAll(PARTS)) }
    }

    override fun stop() {
        listeners.forEach { it.remove() }
        listeners.clear()
        loadedParts.clear()
        uid = null
        openTasks = emptyMap(); recentDone = emptyMap()
        _snapshot.value = StoreSnapshot()
    }

    override fun apply(change: Change) {
        val tasks = user().collection("tasks")
        // Apply locally right away too, so the UI never waits for the listener round-trip.
        _snapshot.update { s -> s.copy(tasks = s.tasks + change.writes.associateBy { it.id } - change.deletes.toSet()) }
        // Firestore batches hold 500 writes; imports can be bigger.
        val ops = change.writes.map { t -> { b: com.google.firebase.firestore.WriteBatch -> b.set(tasks.document(t.id), codec.encode(t)); Unit } } +
            change.deletes.map { id -> { b: com.google.firebase.firestore.WriteBatch -> b.delete(tasks.document(id)); Unit } }
        ops.chunked(450).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { it(batch) }
            batch.commit().addOnFailureListener { e -> _sync.update { it.copy(error = e.message) } }
        }
    }

    override suspend fun allTasks(): List<Task> =
        user().collection("tasks").get().await().documents.map { codec.decodeTask(it.id, it.data.orEmpty()) }

    private val storage by lazy { com.google.firebase.storage.FirebaseStorage.getInstance() }

    /*
     * Attachments up to 10 MB are stored in Firestore itself, as Blob chunks in users/{uid}/files/{attId}_{n}
     * (path "fs:{attId}:{chunks}"). That needs no Storage bucket (new Firebase projects need the Blaze plan for
     * one) and works offline like every other write. Bigger files go to Cloud Storage when it's set up.
     */
    override suspend fun uploadAttachment(taskId: String, attachmentId: String, mime: String, bytes: ByteArray): String {
        if (bytes.size <= FIRESTORE_FILE_MAX) {
            val chunks = (bytes.indices step FILE_CHUNK).map { bytes.copyOfRange(it, minOf(it + FILE_CHUNK, bytes.size)) }.ifEmpty { listOf(ByteArray(0)) }
            val files = user().collection("files")
            // Not awaited: the local cache has it at once and syncs when online.
            chunks.forEachIndexed { i, c ->
                files.document("${attachmentId}_$i").set(mapOf("data" to com.google.firebase.firestore.Blob.fromBytes(c), "task" to taskId, "mime" to mime))
                    .addOnFailureListener { e -> _sync.update { it.copy(error = e.message) } }
            }
            return "fs:$attachmentId:${chunks.size}"
        }
        val path = "users/${uid ?: error("not started")}/attachments/$taskId/$attachmentId"
        val meta = com.google.firebase.storage.StorageMetadata.Builder().setContentType(mime).build()
        try {
            storage.reference.child(path).putBytes(bytes, meta).await()
        } catch (e: com.google.firebase.storage.StorageException) {
            throw IllegalStateException(
                if (e.errorCode == com.google.firebase.storage.StorageException.ERROR_OBJECT_NOT_FOUND || e.errorCode == com.google.firebase.storage.StorageException.ERROR_BUCKET_NOT_FOUND)
                    "Files over 10 MB need Cloud Storage turned on in Firebase." else (e.message ?: "Upload failed"), e)
        }
        return path
    }

    override suspend fun fetchAttachment(path: String, dir: java.io.File, fileName: String): java.io.File {
        val id = if (path.startsWith("fs:")) path.split(':')[1] else path.substringAfterLast('/')
        val file = java.io.File(java.io.File(dir, id), fileName.replace('/', '_'))
        if (file.exists() && file.length() > 0) return file
        file.parentFile?.mkdirs()
        if (path.startsWith("fs:")) {
            val n = path.split(':')[2].toInt()
            val files = user().collection("files")
            val parts = (0 until n).map { i ->
                val doc = files.document("${id}_$i").get().await()
                (doc.get("data") as? com.google.firebase.firestore.Blob)?.toBytes() ?: throw java.io.FileNotFoundException("Part $i is missing")
            }
            file.outputStream().use { out -> parts.forEach(out::write) }
        } else {
            storage.reference.child(path).getFile(file).await()
        }
        return file
    }

    override suspend fun deleteAttachment(path: String) {
        if (path.startsWith("fs:")) {
            val (_, id, n) = path.split(':')
            repeat(n.toInt()) { i -> user().collection("files").document("${id}_$i").delete() }
            return
        }
        runCatching { storage.reference.child(path).delete().await() }
    }

    /** Older Logbook pages (completed before [before]). */
    suspend fun logbookPage(before: Instant, limit: Long = 100): List<Task> =
        user().collection("tasks").whereLessThan("completedAt", Timestamp(Date.from(before)))
            .orderBy("completedAt", Query.Direction.DESCENDING).limit(limit).get().await()
            .documents.map { codec.decodeTask(it.id, it.data.orEmpty()) }
            .filter { it.status == TaskStatus.Done || it.status == TaskStatus.Skipped }

    override fun saveArea(area: Area) { user().collection("areas").document(area.id).set(codec.encode(area)) }
    override fun deleteArea(id: String) { user().collection("areas").document(id).delete() }
    override fun saveProject(project: Project) { user().collection("projects").document(project.id).set(codec.encode(project)) }
    override fun deleteProject(id: String) { user().collection("projects").document(id).delete() }
    override fun saveFilter(filter: SavedFilter) { user().collection("filters").document(filter.id).set(codec.encode(filter)) }
    override fun deleteFilter(id: String) { user().collection("filters").document(id).delete() }

    override suspend fun wipe() {
        for (c in listOf("tasks", "areas", "projects", "filters", "meta", "files")) {
            val docs = user().collection(c).get().await().documents
            docs.chunked(400).forEach { chunk -> db.batch().apply { chunk.forEach { delete(it.reference) } }.commit().await() }
        }
        user().delete().await()
    }

    companion object {
        const val RECENT_DONE_DAYS = 90L
        private const val FIRESTORE_FILE_MAX = 10 * 1024 * 1024
        /** Under Firestore's 1 MiB document limit, with room for the other fields. */
        private const val FILE_CHUNK = 900_000
        private val PARTS = setOf("open", "done", "areas", "projects", "filters")
    }
}
