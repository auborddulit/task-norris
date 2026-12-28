package io.github.auborddulit.tasknorris.data.sync

import android.content.ContentValues
import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import io.github.auborddulit.tasknorris.domain.sync.SyncRow
import io.github.auborddulit.tasknorris.domain.sync.TodoCodec
import io.github.auborddulit.tasknorris.domain.sync.SyncStore

/** Ce que le moteur de synchro lit et écrit dans la base locale. */
class SqliteSyncStore(
    private val db: SyncDatabase,
    /** Une étiquette de rayon posée ou changée ailleurs vient d'arriver : la mémoire l'apprend. */
    private val onAisleReceived: (listId: Long, title: String, aisle: Aisle) -> Unit = { _, _, _ -> },
) : SyncStore {

    override fun rowsIn(listId: Long): List<SyncRow> = db.rows(listId)

    override fun applyDownload(row: SyncRow): Long {
        var received: Aisle? = null
        val id = db.transaction {
            val current = if (row.id != 0L) row(row.id) ?: return@transaction row.id else rowByUid(row.listId, row.uid)
            val aisle = Aisle.fromTag(row.aisleTag)
            // Le rayon a été corrigé ici depuis le dernier fichier connu : cette correction reste à envoyer.
            val corrected = current != null && current.revision != row.revision &&
                Aisle.fromTag(current.aisleTag) != Aisle.fromTag(current.body?.let(TodoCodec::aisleTagOf))
            if (!corrected && aisle != Aisle.fromTag(current?.aisleTag)) received = aisle
            when {
                current == null -> insertOrThrow("tasks", null, rowValues(row))
                // Modifiée sur le téléphone depuis que le moteur l'a lue : on ne prend
                // que le fichier du serveur, la modification reste à envoyer par-dessus.
                current.revision != row.revision -> {
                    val values = ContentValues().apply {
                        put("href", row.href)
                        put("etag", row.eTag)
                        put("body", row.body)
                        if (!corrected) put("aisle_tag", row.aisleTag)
                    }
                    update("tasks", values, "id = ?", arrayOf(current.id.toString()))
                    current.id
                }
                else -> {
                    update("tasks", rowValues(row), "id = ?", arrayOf(current.id.toString()))
                    current.id
                }
            }
        }
        db.notifyChanged()
        received?.let { onAisleReceived(row.listId, row.title, it) }
        return id
    }

    override fun markSynced(row: SyncRow, href: String, eTag: String?, body: String) {
        db.writableDatabase.execSQL(
            "UPDATE tasks SET href = ?, etag = ?, body = ?, " +
                "dirty = CASE WHEN revision = ? THEN 0 ELSE dirty END WHERE id = ?",
            arrayOf<Any?>(href, eTag, body, row.revision, row.id),
        )
        db.notifyChanged()
    }

    override fun clearTombstone(id: Long) {
        val values = ContentValues().apply {
            put("deleted", false)
            put("dirty", false)
        }
        db.writableDatabase.update("tasks", values, "id = ?", arrayOf(id.toString()))
        db.notifyChanged()
    }

    override fun deleteAll(ids: List<Long>) {
        if (ids.isEmpty()) return
        db.transaction { ids.forEach { delete("tasks", "id = ?", arrayOf(it.toString())) } }
        db.notifyChanged()
    }

    override fun setListReadOnly(listId: Long, readOnly: Boolean) = db.setListReadOnly(listId, readOnly)

    override fun setSyncToken(listId: Long, token: String?) = db.setSyncToken(listId, token)
}
