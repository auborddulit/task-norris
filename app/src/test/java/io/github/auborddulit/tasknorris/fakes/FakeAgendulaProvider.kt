package io.github.auborddulit.tasknorris.fakes

import android.content.ContentProvider
import android.content.ContentProviderOperation
import android.content.ContentProviderResult
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

/**
 * Faux fournisseur qui suit le contrat d'Agendula (OpenTasks) : tables `tasklists`
 * et `tasks`, filtre `list_id IN (?, …)`, écritures sur `tasks` et `tasks/<id>`,
 * `applyBatch` tout ou rien, notification sous l'autorité après un changement.
 * Les colonnes publiées sont réglables pour simuler d'autres versions d'Agendula.
 */
class FakeAgendulaProvider : ContentProvider() {

    var listColumns = arrayOf("_id", "list_name", "list_color", "visible", "account_name", "account_type", "sync_enabled")
    var taskColumns = arrayOf(
        "_id", "list_id", "title", "description", "status", "is_closed", "sorting",
        "parent_id", "rrule", "original_instance_id", "_deleted",
    )

    val lists = mutableListOf<Map<String, Any?>>()
    val tasks = mutableListOf<MutableMap<String, Any?>>()

    /** Si non nul, chaque requête lève cette exception (permission retirée, Agendula qui démarre…). */
    var failure: RuntimeException? = null

    /** Si non nul, chaque écriture lève cette exception (liste en lecture seule, stockage externe…). */
    var writeFailure: RuntimeException? = null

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
                when {
                    selection == null -> true
                    LIST_IN.matches(selection) -> row["list_id"].toString() in selectionArgs!!.toSet()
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

    override fun insert(uri: Uri, values: ContentValues?): Uri {
        writeFailure?.let { throw it }
        require(uri.pathSegments == listOf("tasks")) { "Insertion refusée : $uri" }
        val row = values!!.toRow()
        require(row["list_id"] != null) { "list_id manquant" }
        val id = (tasks.maxOfOrNull { it["_id"] as Long } ?: 0L) + 1
        tasks += (taskColumns.associateWith { null } + mapOf("status" to 0, "is_closed" to 0, "_deleted" to 0) + row + ("_id" to id)).toMutableMap()
        notifyTaskChanged(id)
        return ContentUris.withAppendedId(uri, id)
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
        writeFailure?.let { throw it }
        val id = uri.pathSegments.takeIf { it.size == 2 && it[0] == "tasks" }?.get(1)?.toLong()
            ?: throw IllegalArgumentException("Mise à jour non gérée : $uri")
        val row = tasks.firstOrNull { it["_id"] == id } ?: return 0
        val changes = values!!.toRow()
        changes.keys.forEach { require(it in taskColumns) { "Colonne inconnue : $it" } }
        row.putAll(changes)
        // Comme OpenTasks : le statut décide de is_closed.
        (changes["status"] as? Int)?.let { row["is_closed"] = if (it >= 2) 1 else 0 }
        notifyTaskChanged(id)
        return 1
    }

    /** Tout ou rien, comme Agendula : on restaure les tâches si une opération échoue. */
    override fun applyBatch(operations: ArrayList<ContentProviderOperation>): Array<ContentProviderResult> {
        val snapshot = tasks.map { it.toMutableMap() }
        return try {
            super.applyBatch(operations)
        } catch (e: RuntimeException) {
            tasks.clear()
            tasks.addAll(snapshot)
            throw e
        }
    }

    /** Comme Agendula pour une liste synchronisée : la tâche et ses sous-tâches restent en `_deleted` = 1. */
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        writeFailure?.let { throw it }
        val id = uri.pathSegments.takeIf { it.size == 2 && it[0] == "tasks" }?.get(1)?.toLong()
            ?: throw IllegalArgumentException("Suppression non gérée : $uri")
        val gone = mutableSetOf(id)
        while (true) {
            val more = tasks.filter { it["parent_id"] in gone && it["_id"] !in gone }.map { it["_id"] as Long }
            if (more.isEmpty()) break
            gone += more
        }
        val rows = tasks.filter { it["_id"] in gone && (it["_deleted"] as? Number)?.toInt() != 1 }
        rows.forEach { it["_deleted"] = 1 }
        if (rows.isNotEmpty()) notifyTaskChanged(id)
        return rows.size
    }

    private fun ContentValues.toRow(): Map<String, Any?> = keySet().associateWith { key ->
        when (val value = get(key)) {
            is Int -> if (key == "status") value else value.toLong()
            else -> value
        }
    }

    private companion object {
        val LIST_IN = Regex("""list_id IN \((\?,)*\?\)""")
    }
}
