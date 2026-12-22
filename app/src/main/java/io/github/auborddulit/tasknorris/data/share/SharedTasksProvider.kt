package io.github.auborddulit.tasknorris.data.share

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import io.github.auborddulit.tasknorris.TaskNorrisApplication
import io.github.auborddulit.tasknorris.data.sync.LocalTasksRepository
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import kotlinx.coroutines.runBlocking

/**
 * Fournisseur en lecture seule des listes de la synchro intégrée ([SharedTasks]).
 *
 * Protégé par la permission `<paquet>.permission.READ_TASKS`, que l'utilisateur
 * accorde à chaque appli. Aucune écriture n'est possible. Le filtre SQL (`selection`)
 * et l'ordre (`sortOrder`) des autres applis sont refusés : rien de ce qu'elles
 * envoient n'arrive jusqu'à la base, qui garde aussi les comptes.
 */
class SharedTasksProvider : ContentProvider() {

    /**
     * Les listes à montrer : celles de la synchro intégrée, ou null en mode Agendula
     * (ou tant qu'aucun mode n'est choisi). Remplacé dans les tests.
     */
    internal var source: () -> LocalTasksRepository? = {
        val app = context?.applicationContext as? TaskNorrisApplication
        // En mode Agendula, la base de la synchro intégrée n'est pas créée.
        if (app != null && runBlocking { app.sync.isBuiltInMode() }) LocalTasksRepository(app.sync.db) else null
    }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        require(selection == null && selectionArgs.isNullOrEmpty() && sortOrder == null) {
            "Filtre et ordre non pris en charge : utilise le paramètre « ${SharedTasks.PARAM_LIST_ID} »."
        }
        val table = uri.pathSegments.singleOrNull()
        val columns = when (table) {
            SharedTasks.TABLE_LISTS -> SharedTasks.LIST_COLUMNS
            SharedTasks.TABLE_TASKS -> SharedTasks.TASK_COLUMNS
            else -> throw IllegalArgumentException("Adresse inconnue : $uri")
        }
        val wanted: Array<String> = projection?.toList()?.toTypedArray() ?: columns
        val unknown = wanted.filterNot { it in columns }
        require(unknown.isEmpty()) { "Colonnes inconnues : ${unknown.joinToString()}" }
        val onlyLists = uri.getQueryParameters(SharedTasks.PARAM_LIST_ID).map {
            requireNotNull(it.toLongOrNull()) { "Numéro de liste invalide : $it" }
        }.toSet()

        val cursor = MatrixCursor(wanted)
        val repository = source()
        if (repository != null) {
            val lists = repository.queryLists().filter { onlyLists.isEmpty() || it.id in onlyLists }
            when (table) {
                SharedTasks.TABLE_LISTS -> lists.forEach { list ->
                    cursor.addRow(wanted.map { listValue(list, it) })
                }
                else -> {
                    val byId = lists.associateBy(TaskList::id)
                    repository.queryTasks(byId.keys).forEach { task ->
                        cursor.addRow(wanted.map { taskValue(task, byId.getValue(task.listId), it) })
                    }
                }
            }
        }
        context?.let { cursor.setNotificationUri(it.contentResolver, SharedTasks.contentUri(it)) }
        return cursor
    }

    private fun listValue(list: TaskList, column: String): Any? = when (column) {
        "_id" -> list.id
        "list_name" -> list.name
        "list_color" -> list.color
        "account_name" -> list.accountName
        "read_only" -> list.readOnly.toInt()
        else -> null
    }

    private fun taskValue(task: Task, list: TaskList, column: String): Any? = when (column) {
        "_id" -> task.id
        "list_id" -> task.listId
        "list_color" -> list.color
        "title" -> task.title
        "is_closed" -> task.isDone.toInt()
        "parent_id" -> task.parentId
        "sorting" -> task.sorting
        "is_recurring" -> task.isRecurring.toInt()
        else -> null
    }

    private fun Boolean.toInt() = if (this) 1 else 0

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = readOnly()

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        readOnly()

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = readOnly()

    private fun readOnly(): Nothing = throw UnsupportedOperationException("Task Norris ne partage ses listes qu'en lecture.")
}
