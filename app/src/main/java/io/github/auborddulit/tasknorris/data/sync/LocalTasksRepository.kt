package io.github.auborddulit.tasknorris.data.sync

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import io.github.auborddulit.tasknorris.domain.AppendPlan
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.domain.TasksRepository
import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import io.github.auborddulit.tasknorris.domain.sync.SyncRow
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Les listes et les tâches, gardées dans [SyncDatabase].
 *
 * Tout marche hors ligne : une écriture change la base tout de suite, marque la
 * tâche « à envoyer » et prévient [onLocalChange], qui programme une synchro.
 * L'ordre (`sorting`) reste sur le téléphone, comme dans Agendula : le changer
 * n'envoie rien.
 *
 * Exceptions : `UnsupportedOperationException` pour une
 * liste en lecture seule, `IllegalArgumentException` pour une demande refusée.
 */
class LocalTasksRepository(
    private val db: SyncDatabase,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val newUid: () -> String = { UUID.randomUUID().toString() },
    private val onLocalChange: () -> Unit = {},
) : TasksRepository {

    override fun observeLists(): Flow<List<TaskList>> =
        db.changes.map { queryLists() }.conflate().flowOn(ioDispatcher).distinctUntilChanged()

    override fun observeTasks(listIds: Set<Long>): Flow<List<Task>> =
        db.changes.map { queryTasks(listIds) }.conflate().flowOn(ioDispatcher).distinctUntilChanged()

    internal fun queryLists(): List<TaskList> {
        val accounts = db.accounts().associateBy { it.id }
        return db.lists().map { list ->
            TaskList(
                id = list.id,
                name = list.name,
                color = list.color,
                visible = true,
                accountName = accounts[list.accountId]?.name.orEmpty(),
                readOnly = list.readOnly,
            )
        }
    }

    internal fun queryTasks(listIds: Set<Long>): List<Task> = listIds.flatMap { listId ->
        val rows = db.rows(listId).filterNot { it.isDeleted }
        val idByUid = rows.associate { it.uid to it.id }
        rows.map { row ->
            Task(
                id = row.id,
                listId = row.listId,
                title = row.title,
                isDone = row.isDone,
                sorting = row.sorting,
                // Une mère absente (supprimée, ou dans une autre liste) : la tâche s'affiche seule.
                parentId = row.parentUid?.let(idByUid::get)?.takeIf { it != row.id },
                isRecurring = row.isRecurring,
                aisle = Aisle.fromTag(row.aisleTag),
            )
        }
    }

    override suspend fun setDone(taskId: Long, done: Boolean) = write {
        val row = editable(taskId) ?: return@write false
        if (row.isDone == done) return@write false
        edit(row) { put("done", done) }
        true
    }

    override suspend fun appendTask(listId: Long, title: String, plan: AppendPlan) = write {
        requireWritable(listId)
        applySortings(plan.sortingFixes)
        insertOrThrow(
            "tasks", null,
            rowValues(
                SyncRow(
                    listId = listId, uid = newUid(), title = title, sorting = plan.newSorting,
                    isDirty = true, revision = 1,
                ),
            ),
        )
        true
    }

    override suspend fun rename(taskId: Long, title: String) = write {
        val row = editable(taskId) ?: return@write false
        if (row.title == title) return@write false
        edit(row) { put("title", title) }
        true
    }

    override suspend fun setAisle(taskId: Long, tag: String) = write {
        val aisle = requireNotNull(Aisle.fromTag(tag)) { "Rayon inconnu : $tag" }
        val row = editable(taskId) ?: return@write false
        if (Aisle.fromTag(row.aisleTag) == aisle) return@write false
        edit(row) { put("aisle_tag", tag) }
        true
    }

    override suspend fun move(taskId: Long, targetListId: Long, plan: AppendPlan, detachFromParent: Boolean) = write {
        val root = editable(taskId) ?: return@write false
        if (root.listId == targetListId) return@write false
        requireWritable(targetListId)
        applySortings(plan.sortingFixes)
        val family = listOf(root) + descendantsOf(root)
        family.forEach { row ->
            val isRoot = row.id == root.id
            moveRow(
                row = row,
                targetListId = targetListId,
                sorting = if (isRoot) plan.newSorting else row.sorting,
                parentUid = if (isRoot && detachFromParent) null else row.parentUid,
            )
        }
        true
    }

    override suspend fun reorder(sortings: Map<Long, Long>) {
        if (sortings.isEmpty()) return
        withContext(ioDispatcher) {
            db.transaction { applySortings(sortings) }
            db.notifyChanged()
        }
    }

    override suspend fun delete(taskIds: Set<Long>) = write {
        var changed = false
        taskIds.forEach { id ->
            val root = editable(id) ?: return@forEach
            (listOf(root) + descendantsOf(root)).forEach { row ->
                if (row.href == null) {
                    // Jamais envoyée : il n'y a rien à supprimer sur le serveur.
                    delete("tasks", "id = ?", arrayOf(row.id.toString()))
                } else {
                    edit(row) { put("deleted", true) }
                }
                changed = true
            }
        }
        changed
    }

    /** Une transaction d'écriture. [block] rend `true` s'il y a quelque chose à envoyer au serveur. */
    private suspend fun write(block: SQLiteDatabase.() -> Boolean) {
        val toSend = withContext(ioDispatcher) { db.transaction(block) }
        db.notifyChanged()
        if (toSend) onLocalChange()
    }

    /** La tâche à modifier, ou `null` si elle a disparu entre-temps (rien à faire, pas une erreur). */
    private fun SQLiteDatabase.editable(taskId: Long): SyncRow? {
        val row = row(taskId)?.takeIf { !it.isDeleted } ?: return null
        requireWritable(row.listId)
        // Une série récurrente se gère dans une appli qui connaît les récurrences.
        if (row.isRecurring) throw IllegalArgumentException("Tâche récurrente : non modifiable ici")
        return row
    }

    private fun SQLiteDatabase.requireWritable(listId: Long) {
        val readOnly = query("lists", arrayOf("read_only"), "id = ?", arrayOf(listId.toString()), null, null, null)
            .use { c -> if (c.moveToFirst()) c.getInt(0) != 0 else throw IllegalArgumentException("Liste inconnue : $listId") }
        if (readOnly) throw UnsupportedOperationException("Liste en lecture seule sur le serveur")
    }

    /** Modifie [row] et la marque « à envoyer ». */
    private fun SQLiteDatabase.edit(row: SyncRow, values: ContentValues.() -> Unit) {
        val content = ContentValues().apply(values).apply {
            put("dirty", true)
            put("revision", row.revision + 1)
        }
        update("tasks", content, "id = ?", arrayOf(row.id.toString()))
    }

    /** L'ordre est local : l'écrire ne marque rien « à envoyer ». */
    private fun SQLiteDatabase.applySortings(sortings: Map<Long, Long>) {
        sortings.forEach { (id, sorting) ->
            update("tasks", ContentValues().apply { put("sorting", sorting) }, "id = ?", arrayOf(id.toString()))
        }
    }

    /** Les sous-tâches de [root], et les leurs, dans la même liste. */
    private fun SQLiteDatabase.descendantsOf(root: SyncRow): List<SyncRow> {
        val rows = query("tasks", null, "list_id = ? AND deleted = 0", arrayOf(root.listId.toString()), null, null, "id")
            .use { it.map(::row) }
        val byParent = rows.filter { it.parentUid != null }.groupBy { it.parentUid }
        val found = LinkedHashMap<Long, SyncRow>()
        val queue = ArrayDeque(listOf(root.uid))
        while (queue.isNotEmpty()) {
            byParent[queue.removeFirst()].orEmpty().forEach { child ->
                if (child.id != root.id && found.put(child.id, child) == null) queue += child.uid
            }
        }
        return found.values.toList()
    }

    /**
     * Change une tâche de liste, comme Agendula : sur le serveur, c'est une
     * suppression dans l'ancienne collection et une création dans la nouvelle.
     * Une « tombe » reste donc dans l'ancienne liste jusqu'à la prochaine synchro.
     */
    private fun SQLiteDatabase.moveRow(row: SyncRow, targetListId: Long, sorting: Long?, parentUid: String?) {
        val waiting = rowByUid(targetListId, row.uid)
        if (waiting != null && !waiting.isDeleted) {
            throw IllegalArgumentException("Cette tâche existe déjà dans la liste d'arrivée")
        }
        // Revenue dans une liste qu'elle venait de quitter : elle reprend son
        // fichier là-bas, au lieu d'y être supprimée puis recréée.
        if (waiting != null) delete("tasks", "id = ?", arrayOf(waiting.id.toString()))
        val moved = row.copy(
            listId = targetListId,
            href = waiting?.href,
            eTag = waiting?.eTag,
            sorting = sorting,
            parentUid = parentUid,
            isDirty = true,
            revision = row.revision + 1,
        )
        update("tasks", rowValues(moved), "id = ?", arrayOf(row.id.toString()))
        if (row.href != null) {
            insertOrThrow(
                "tasks", null,
                rowValues(row.copy(id = 0L, isDeleted = true, isDirty = true, revision = row.revision + 1)),
            )
        }
    }
}
