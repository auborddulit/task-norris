package io.github.auborddulit.tasknorris.fakes

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

/**
 * Faux fournisseur qui suit le contrat d'Agendula (OpenTasks) : tables `tasklists`
 * et `tasks`, filtre `list_id = ?`, notification sous l'autorité après un changement.
 * Les colonnes publiées sont réglables pour simuler d'autres versions d'Agendula.
 */
class FakeAgendulaProvider : ContentProvider() {

    var listColumns = arrayOf("_id", "list_name", "list_color", "visible", "account_name", "account_type", "sync_enabled")
    var taskColumns = arrayOf(
        "_id", "list_id", "title", "description", "status", "is_closed", "sorting",
        "parent_id", "rrule", "original_instance_id", "_deleted",
    )

    val lists = mutableListOf<Map<String, Any?>>()
    val tasks = mutableListOf<Map<String, Any?>>()

    /** Si non nul, chaque requête lève cette exception (permission retirée, Agendula qui démarre…). */
    var failure: RuntimeException? = null

    /** Simule une requête sans résultat (fournisseur qui répond mal). */
    var returnNullCursor = false

    lateinit var authority: String

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        failure?.let { throw it }
        if (returnNullCursor) return null
        val (columns, rows) = when (uri.pathSegments.firstOrNull()) {
            "tasklists" -> listColumns to lists
            "tasks" -> taskColumns to tasks.filter { row ->
                when (selection) {
                    null -> true
                    "list_id = ?" -> row["list_id"].toString() == selectionArgs!!.single()
                    else -> throw IllegalArgumentException("Sélection non gérée : $selection")
                }
            }
            else -> throw IllegalArgumentException("URI inconnue : $uri")
        }
        projection?.forEach { require(it in columns) { "Colonne inconnue : $it" } }
        val cursor = MatrixCursor(columns)
        rows.forEach { row -> cursor.addRow(columns.map { row[it] }) }
        return cursor
    }

    /** Signale un changement, comme Agendula après une synchro ou une modification. */
    fun notifyTaskChanged(id: Long) {
        context!!.contentResolver.notifyChange(Uri.parse("content://$authority/tasks/$id"), null)
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
}
