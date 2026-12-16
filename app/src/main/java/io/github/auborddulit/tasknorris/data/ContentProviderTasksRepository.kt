package io.github.auborddulit.tasknorris.data

import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import androidx.core.net.toUri
import io.github.auborddulit.tasknorris.data.AgendulaContract.TaskLists
import io.github.auborddulit.tasknorris.data.AgendulaContract.Tasks
import io.github.auborddulit.tasknorris.domain.AgendulaBuild
import io.github.auborddulit.tasknorris.domain.AppendPlan
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.domain.TasksRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Lit les listes et les tâches par le fournisseur de contenu d'Agendula.
 *
 * Les requêtes ne demandent pas de colonnes précises : une colonne absente d'une
 * version d'Agendula ferait échouer toute la requête. Seuls `_id`, `list_name`,
 * `list_id` et `title` sont obligatoires ; les autres ont une valeur par défaut.
 */
class ContentProviderTasksRepository(
    private val resolver: ContentResolver,
    private val build: AgendulaBuild,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : TasksRepository {

    private val rootUri: Uri = "content://${build.authority}".toUri()
    private val listsUri: Uri = Uri.withAppendedPath(rootUri, AgendulaContract.TASKLISTS)
    private val tasksUri: Uri = Uri.withAppendedPath(rootUri, AgendulaContract.TASKS)

    override fun observeLists(): Flow<List<TaskList>> =
        changes().map { queryLists() }.flowOn(ioDispatcher).distinctUntilChanged()

    override fun observeTasks(listIds: Set<Long>): Flow<List<Task>> =
        changes().map { queryTasks(listIds) }.flowOn(ioDispatcher).distinctUntilChanged()

    override suspend fun setDone(taskId: Long, done: Boolean) {
        val values = ContentValues().apply {
            put(Tasks.STATUS, if (done) Tasks.STATUS_COMPLETED else Tasks.STATUS_NEEDS_ACTION)
        }
        withContext(ioDispatcher) {
            resolver.update(ContentUris.withAppendedId(tasksUri, taskId), values, null, null)
        }
    }

    override suspend fun appendTask(listId: Long, title: String, plan: AppendPlan) {
        val operations = ArrayList<ContentProviderOperation>()
        plan.sortingFixes.forEach { (taskId, sorting) ->
            operations += ContentProviderOperation.newUpdate(ContentUris.withAppendedId(tasksUri, taskId))
                .withValue(Tasks.SORTING, sorting)
                .build()
        }
        operations += ContentProviderOperation.newInsert(tasksUri)
            .withValue(Tasks.LIST_ID, listId)
            .withValue(Tasks.TITLE, title)
            .withValue(Tasks.SORTING, plan.newSorting)
            .build()
        withContext(ioDispatcher) { resolver.applyBatch(build.authority, operations) }
    }

    override suspend fun rename(taskId: Long, title: String) {
        val values = ContentValues().apply { put(Tasks.TITLE, title) }
        withContext(ioDispatcher) {
            resolver.update(ContentUris.withAppendedId(tasksUri, taskId), values, null, null)
        }
    }

    override suspend fun move(taskId: Long, targetListId: Long, plan: AppendPlan, detachFromParent: Boolean) {
        val operations = ArrayList<ContentProviderOperation>()
        plan.sortingFixes.forEach { (id, sorting) ->
            operations += ContentProviderOperation.newUpdate(ContentUris.withAppendedId(tasksUri, id))
                .withValue(Tasks.SORTING, sorting)
                .build()
        }
        operations += ContentProviderOperation.newUpdate(ContentUris.withAppendedId(tasksUri, taskId))
            .withValue(Tasks.LIST_ID, targetListId)
            .withValue(Tasks.SORTING, plan.newSorting)
            .apply { if (detachFromParent) withValue(Tasks.PARENT_ID, null) }
            .build()
        withContext(ioDispatcher) { resolver.applyBatch(build.authority, operations) }
    }

    override suspend fun reorder(sortings: Map<Long, Long>) {
        if (sortings.isEmpty()) return
        val operations = sortings.mapTo(ArrayList()) { (id, sorting) ->
            ContentProviderOperation.newUpdate(ContentUris.withAppendedId(tasksUri, id))
                .withValue(Tasks.SORTING, sorting)
                .build()
        }
        withContext(ioDispatcher) { resolver.applyBatch(build.authority, operations) }
    }

    override suspend fun delete(taskIds: Set<Long>) {
        if (taskIds.isEmpty()) return
        val operations = taskIds.mapTo(ArrayList()) { id ->
            ContentProviderOperation.newDelete(ContentUris.withAppendedId(tasksUri, id)).build()
        }
        withContext(ioDispatcher) { resolver.applyBatch(build.authority, operations) }
    }

    /** Émet tout de suite, puis à chaque changement signalé sous l'autorité d'Agendula. */
    private fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        resolver.registerContentObserver(rootUri, true, observer)
        send(Unit)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    internal fun queryLists(): List<TaskList> =
        query(listsUri, selection = null, args = null) { cursor ->
            TaskList(
                id = cursor.requireLong(TaskLists.ID),
                name = cursor.requireString(TaskLists.NAME),
                color = cursor.intOrNull(TaskLists.COLOR) ?: DEFAULT_LIST_COLOR,
                visible = (cursor.intOrNull(TaskLists.VISIBLE) ?: 1) != 0,
                accountName = cursor.stringOrNull(TaskLists.ACCOUNT_NAME).orEmpty(),
            )
        }

    internal fun queryTasks(listIds: Set<Long>): List<Task> {
        if (listIds.isEmpty()) return emptyList()
        val placeholders = listIds.joinToString(",") { "?" }
        val args = listIds.map { it.toString() }.toTypedArray()
        return query(tasksUri, selection = "${Tasks.LIST_ID} IN ($placeholders)", args = args) { cursor ->
            if ((cursor.intOrNull(Tasks.DELETED) ?: 0) != 0) return@query null
            val status = cursor.intOrNull(Tasks.STATUS)
            Task(
                id = cursor.requireLong(Tasks.ID),
                listId = cursor.requireLong(Tasks.LIST_ID),
                title = cursor.stringOrNull(Tasks.TITLE).orEmpty(),
                isDone = cursor.intOrNull(Tasks.IS_CLOSED)?.let { it != 0 }
                    ?: (status == Tasks.STATUS_COMPLETED || status == Tasks.STATUS_CANCELLED),
                sorting = cursor.longOrNull(Tasks.SORTING),
                parentId = cursor.longOrNull(Tasks.PARENT_ID),
                isRecurring = !cursor.stringOrNull(Tasks.RRULE).isNullOrBlank() ||
                    cursor.longOrNull(Tasks.ORIGINAL_INSTANCE_ID) != null,
            )
        }
    }

    private fun <T : Any> query(
        uri: Uri,
        selection: String?,
        args: Array<String>?,
        map: (Cursor) -> T?,
    ): List<T> {
        val cursor = resolver.query(uri, null, selection, args, null)
            ?: throw IllegalStateException("Agendula n'a pas répondu à la requête sur $uri")
        return cursor.use { c -> buildList { while (c.moveToNext()) map(c)?.let(::add) } }
    }

    private companion object {
        /** Gris neutre pour une liste sans couleur. */
        const val DEFAULT_LIST_COLOR = 0xFF9E9E9E.toInt()
    }
}

private fun Cursor.index(column: String): Int? = getColumnIndex(column).takeIf { it >= 0 }

private fun Cursor.longOrNull(column: String): Long? =
    index(column)?.let { i -> if (isNull(i)) null else getLong(i) }

private fun Cursor.intOrNull(column: String): Int? =
    index(column)?.let { i -> if (isNull(i)) null else getInt(i) }

private fun Cursor.stringOrNull(column: String): String? =
    index(column)?.let { i -> if (isNull(i)) null else getString(i) }

private fun Cursor.requireLong(column: String): Long =
    longOrNull(column) ?: throw IllegalStateException("Colonne $column absente ou vide")

private fun Cursor.requireString(column: String): String =
    stringOrNull(column) ?: throw IllegalStateException("Colonne $column absente ou vide")
