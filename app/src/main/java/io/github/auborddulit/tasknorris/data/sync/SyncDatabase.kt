package io.github.auborddulit.tasknorris.data.sync

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.auborddulit.tasknorris.domain.sync.Quarantine
import io.github.auborddulit.tasknorris.domain.sync.SyncList
import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import io.github.auborddulit.tasknorris.domain.sync.SyncRow
import io.github.auborddulit.tasknorris.domain.sync.TodoCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Un compte CalDAV, tel qu'il est gardé sur le téléphone. Le mot de passe est chiffré ([secret]). */
data class AccountRecord(
    val id: Long = 0L,
    /** « utilisateur@serveur » : sert de nom et empêche d'ajouter deux fois le même compte. */
    val name: String,
    val principalUrl: String,
    val username: String,
    /** Mot de passe chiffré par [SecretCipher], jamais en clair. */
    val secret: String?,
    /** Le serveur refuse le mot de passe : plus aucune requête tant que l'utilisateur ne se reconnecte pas. */
    val needsSignIn: Boolean = false,
    val lastSyncAt: Long? = null,
    val lastSyncError: String? = null,
)

/** Une liste synchronisée (une collection CalDAV). */
data class ListRecord(
    val id: Long = 0L,
    val accountId: Long,
    val url: String,
    val name: String,
    val color: Int,
    val readOnly: Boolean = false,
    val syncToken: String? = null,
    /** Dernière comparaison complète avec le serveur (elle est refaite une fois par jour). */
    val lastFullSyncAt: Long? = null,
) {
    fun toSyncList() = SyncList(id, name, readOnly, syncToken)
}

/** Une modification locale perdue, ou une tâche que la synchro a mise de côté. */
data class NoticeRecord(
    val id: Long = 0L,
    val accountId: Long,
    val kind: Kind,
    val listName: String,
    val title: String,
    /** Nom d'un `DiscardedEdit.Cause`, ou la raison technique d'une mise de côté. */
    val detail: String,
    val at: Long,
) {
    enum class Kind { DISCARDED_EDIT, QUARANTINED }
}

/**
 * La base locale : comptes, listes, tâches, et l'état de la synchro.
 *
 * SQLite sans surcouche : quatre tables simples ne justifient pas une bibliothèque
 * de plus. Chaque écriture augmente [changes], que les écrans observent.
 * Ce fichier n'est pas sauvegardé par Android (voir `backup_rules.xml`) : il se
 * reconstruit depuis le serveur, et les mots de passe chiffrés ne se restaurent pas.
 */
class SyncDatabase(
    context: Context,
    name: String? = NAME,
    /** Appelé après chaque écriture, en plus de [changes] : prévient les autres applis (voir SharedTasks). */
    private val onChanged: () -> Unit = {},
    /** Une étiquette de rayon trouvée dans une tâche déjà gardée, à la mise à jour. */
    private val onAisleFound: (listId: Long, title: String, aisle: Aisle) -> Unit = { _, _, _ -> },
) : SQLiteOpenHelper(context, name, null, VERSION) {

    private val _changes = MutableStateFlow(0L)

    /** Change à chaque écriture. */
    val changes: StateFlow<Long> = _changes

    fun notifyChanged() {
        _changes.update { it + 1 }
        onChanged()
    }

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        // trusted_certificates et allow_cleartext ne servent plus depuis la connexion du kit (https
        // seulement, certificats du téléphone) : les colonnes restent, pour ne pas toucher aux bases existantes.
        db.execSQL(
            """CREATE TABLE accounts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL UNIQUE,
                principal_url TEXT NOT NULL,
                username TEXT NOT NULL,
                secret TEXT,
                trusted_certificates TEXT NOT NULL DEFAULT '',
                allow_cleartext INTEGER NOT NULL DEFAULT 0,
                needs_sign_in INTEGER NOT NULL DEFAULT 0,
                last_sync_at INTEGER,
                last_sync_error TEXT
            )""",
        )
        db.execSQL(
            """CREATE TABLE lists (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
                url TEXT NOT NULL,
                name TEXT NOT NULL,
                color INTEGER NOT NULL,
                read_only INTEGER NOT NULL DEFAULT 0,
                sync_token TEXT,
                last_full_sync_at INTEGER,
                UNIQUE(account_id, url)
            )""",
        )
        db.execSQL(
            """CREATE TABLE tasks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                list_id INTEGER NOT NULL REFERENCES lists(id) ON DELETE CASCADE,
                uid TEXT NOT NULL,
                href TEXT,
                etag TEXT,
                body TEXT,
                title TEXT NOT NULL DEFAULT '',
                done INTEGER NOT NULL DEFAULT 0,
                parent_uid TEXT,
                recurring INTEGER NOT NULL DEFAULT 0,
                confidential INTEGER NOT NULL DEFAULT 0,
                sorting INTEGER,
                dirty INTEGER NOT NULL DEFAULT 0,
                deleted INTEGER NOT NULL DEFAULT 0,
                revision INTEGER NOT NULL DEFAULT 0,
                aisle_tag TEXT,
                UNIQUE(list_id, uid)
            )""",
        )
        db.execSQL("CREATE TABLE quarantine (key TEXT PRIMARY KEY, failures INTEGER NOT NULL)")
        db.execSQL(
            """CREATE TABLE notices (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
                kind TEXT NOT NULL,
                list_name TEXT NOT NULL,
                title TEXT NOT NULL,
                detail TEXT NOT NULL,
                at INTEGER NOT NULL
            )""",
        )
        // Les numéros de liste partent très haut, depuis le temps où l'appli lisait
        // aussi les listes d'Agendula (numérotées à partir de 1) : ils ne changent pas.
        db.execSQL("INSERT INTO sqlite_sequence (name, seq) VALUES ('lists', $FIRST_LIST_ID - 1)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) addAisleTags(db)
    }

    /**
     * Version 2 : l'étiquette de rayon. Les fichiers déjà gardés sont relus, car
     * le serveur ne renverra pas ceux qui n'ont pas changé. Rien d'autre n'est
     * touché : comptes, listes et modifications à envoyer restent.
     */
    private fun addAisleTags(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE tasks ADD COLUMN aisle_tag TEXT")
        val columns = arrayOf("id", "body", "list_id", "title")
        val tags = db.query("tasks", columns, "body IS NOT NULL", null, null, null, "id").use { c ->
            buildList {
                while (c.moveToNext()) {
                    val tag = TodoCodec.aisleTagOf(c.getString(1)) ?: continue
                    add(c.getLong(0) to tag)
                    Aisle.fromTag(tag)?.let { onAisleFound(c.getLong(2), c.getString(3), it) }
                }
            }
        }
        tags.forEach { (id, tag) ->
            db.update("tasks", ContentValues().apply { put("aisle_tag", tag) }, "id = ?", arrayOf(id.toString()))
        }
    }

    fun <T> transaction(block: SQLiteDatabase.() -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val result = db.block()
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    // ------------------------------------------------------------ comptes

    fun accounts(): List<AccountRecord> =
        readableDatabase.query("accounts", null, null, null, null, null, "id").use { it.map(::account) }

    fun account(id: Long): AccountRecord? =
        readableDatabase.query("accounts", null, "id = ?", arrayOf(id.toString()), null, null, null)
            .use { it.map(::account) }.firstOrNull()

    fun insertAccount(account: AccountRecord): Long =
        writableDatabase.insertOrThrow("accounts", null, accountValues(account)).also { notifyChanged() }

    fun updateAccount(account: AccountRecord) {
        writableDatabase.update("accounts", accountValues(account), "id = ?", arrayOf(account.id.toString()))
        notifyChanged()
    }

    /**
     * Les listes et les tâches d'un compte passent de l'adresse [from] à l'adresse [to]
     * (« http://nas:8080/ » à « https://nas/ »). Rien d'autre ne change : ce qui attend
     * d'être envoyé part vers la nouvelle adresse.
     */
    fun moveAddresses(accountId: Long, from: String, to: String) {
        if (from == to) return
        transaction {
            lists(accountId).forEach { forgetQuarantine(this, it.id) }
            execSQL(
                "UPDATE tasks SET href = ? || substr(href, ?) WHERE substr(href, 1, ?) = ? " +
                    "AND list_id IN (SELECT id FROM lists WHERE account_id = ?)",
                arrayOf<Any>(to, from.length + 1, from.length, from, accountId),
            )
            execSQL(
                "UPDATE lists SET url = ? || substr(url, ?) WHERE substr(url, 1, ?) = ? AND account_id = ?",
                arrayOf<Any>(to, from.length + 1, from.length, from, accountId),
            )
        }
        notifyChanged()
    }

    fun setNeedsSignIn(accountId: Long, needsSignIn: Boolean) {
        writableDatabase.update(
            "accounts",
            ContentValues().apply { put("needs_sign_in", needsSignIn) },
            "id = ? AND needs_sign_in != ?",
            arrayOf(accountId.toString(), if (needsSignIn) "1" else "0"),
        )
        notifyChanged()
    }

    /** [at] `null` : la synchro n'a pas pu avoir lieu, la date de la dernière réussite est gardée. */
    fun recordSync(accountId: Long, at: Long?, error: String?) {
        val values = ContentValues().apply {
            if (at != null) put("last_sync_at", at)
            put("last_sync_error", error)
        }
        writableDatabase.update("accounts", values, "id = ?", arrayOf(accountId.toString()))
        notifyChanged()
    }

    /** Supprime le compte, ses listes, ses tâches et leur état de synchro. Rien ne change sur le serveur. */
    fun deleteAccount(accountId: Long) {
        transaction {
            lists(accountId).forEach { forgetQuarantine(this, it.id) }
            delete("accounts", "id = ?", arrayOf(accountId.toString()))
        }
        notifyChanged()
    }

    // ------------------------------------------------------------- listes

    fun lists(accountId: Long? = null): List<ListRecord> =
        readableDatabase.query(
            "lists", null,
            accountId?.let { "account_id = ?" }, accountId?.let { arrayOf(it.toString()) },
            null, null, "id",
        ).use { it.map(::list) }

    fun list(id: Long): ListRecord? =
        readableDatabase.query("lists", null, "id = ?", arrayOf(id.toString()), null, null, null)
            .use { it.map(::list) }.firstOrNull()

    fun insertList(list: ListRecord): Long =
        writableDatabase.insertOrThrow("lists", null, listValues(list)).also { notifyChanged() }

    /** Nom, couleur et droits lus sur le serveur. Le curseur de synchro n'est pas touché. */
    fun updateListInfo(id: Long, name: String, color: Int, readOnly: Boolean) {
        val values = ContentValues().apply {
            put("name", name)
            put("color", color)
            put("read_only", readOnly)
        }
        writableDatabase.update("lists", values, "id = ?", arrayOf(id.toString()))
        notifyChanged()
    }

    fun setListReadOnly(id: Long, readOnly: Boolean) {
        writableDatabase.update(
            "lists", ContentValues().apply { put("read_only", readOnly) }, "id = ?", arrayOf(id.toString()),
        )
        notifyChanged()
    }

    fun setSyncToken(id: Long, token: String?) {
        writableDatabase.update(
            "lists", ContentValues().apply { put("sync_token", token) }, "id = ?", arrayOf(id.toString()),
        )
    }

    fun setLastFullSync(id: Long, at: Long) {
        writableDatabase.update(
            "lists", ContentValues().apply { put("last_full_sync_at", at) }, "id = ?", arrayOf(id.toString()),
        )
    }

    /** Arrête de synchroniser une liste : elle quitte le téléphone avec ses tâches. */
    fun deleteList(id: Long) {
        transaction {
            forgetQuarantine(this, id)
            delete("lists", "id = ?", arrayOf(id.toString()))
        }
        notifyChanged()
    }

    /** Listes qui ont une suppression à envoyer : elles passent en premier (voir SyncEngine). */
    fun listsWithTombstones(): Set<Long> =
        readableDatabase.rawQuery("SELECT DISTINCT list_id FROM tasks WHERE deleted = 1", null)
            .use { c -> buildSet { while (c.moveToNext()) add(c.getLong(0)) } }

    /** Nombre de modifications locales pas encore envoyées, pour un compte ou pour une liste. */
    fun pendingCount(accountId: Long? = null, listId: Long? = null): Int {
        val (where, args) = when {
            listId != null -> "list_id = ?" to arrayOf(listId.toString())
            accountId != null ->
                "list_id IN (SELECT id FROM lists WHERE account_id = ?)" to arrayOf(accountId.toString())
            else -> "1 = 1" to emptyArray()
        }
        return readableDatabase.rawQuery("SELECT COUNT(*) FROM tasks WHERE dirty = 1 AND $where", args)
            .use { if (it.moveToFirst()) it.getInt(0) else 0 }
    }

    // ------------------------------------------------------------- tâches

    fun rows(listId: Long): List<SyncRow> =
        readableDatabase.query("tasks", null, "list_id = ?", arrayOf(listId.toString()), null, null, "id")
            .use { it.map(::row) }

    fun row(id: Long): SyncRow? = readableDatabase.row(id)

    // ---------------------------------------------------------- quarantaine

    fun quarantine(): Map<String, Int> =
        readableDatabase.query("quarantine", null, null, null, null, null, null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getInt(1)) }
        }

    /** Remplace les compteurs des listes [listIds], et eux seuls. */
    fun replaceQuarantine(listIds: Set<Long>, counts: Map<String, Int>) {
        transaction {
            listIds.forEach { forgetQuarantine(this, it) }
            counts.forEach { (key, failures) ->
                insertWithOnConflict(
                    "quarantine", null,
                    ContentValues().apply {
                        put("key", key)
                        put("failures", failures)
                    },
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
            }
        }
    }

    /** Redonne sa chance à tout ce que la synchro avait mis de côté pour ce compte. */
    fun clearQuarantine(accountId: Long) {
        transaction {
            lists(accountId).forEach { forgetQuarantine(this, it.id) }
            delete("notices", "account_id = ? AND kind = ?", arrayOf(accountId.toString(), NoticeRecord.Kind.QUARANTINED.name))
        }
        notifyChanged()
    }

    private fun forgetQuarantine(db: SQLiteDatabase, listId: Long) {
        // Pas de LIKE : une adresse peut contenir « % » ou « _ ».
        val prefix = Quarantine.prefix(listId)
        db.delete("quarantine", "substr(key, 1, ?) = ?", arrayOf(prefix.length.toString(), prefix))
    }

    // --------------------------------------------------------------- avis

    fun notices(accountId: Long): List<NoticeRecord> =
        readableDatabase.query(
            "notices", null, "account_id = ?", arrayOf(accountId.toString()), null, null, "at DESC, id DESC",
        ).use { it.map(::notice) }

    fun noticeCounts(): Map<Long, Int> =
        readableDatabase.rawQuery("SELECT account_id, COUNT(*) FROM notices GROUP BY account_id", null)
            .use { c -> buildMap { while (c.moveToNext()) put(c.getLong(0), c.getInt(1)) } }

    /** Ajoute [fresh] et ne garde que les [MAX_NOTICES] avis les plus récents du compte. */
    fun addNotices(accountId: Long, fresh: List<NoticeRecord>) {
        if (fresh.isEmpty()) return
        transaction {
            fresh.forEach { notice ->
                // Une tâche mise de côté est redite à chaque synchro : un seul avis par tâche.
                if (notice.kind == NoticeRecord.Kind.QUARANTINED) {
                    delete(
                        "notices", "account_id = ? AND kind = ? AND list_name = ? AND title = ?",
                        arrayOf(accountId.toString(), notice.kind.name, notice.listName, notice.title),
                    )
                }
                insertOrThrow(
                    "notices", null,
                    ContentValues().apply {
                        put("account_id", accountId)
                        put("kind", notice.kind.name)
                        put("list_name", notice.listName)
                        put("title", notice.title)
                        put("detail", notice.detail)
                        put("at", notice.at)
                    },
                )
            }
            execSQL(
                "DELETE FROM notices WHERE account_id = ? AND id NOT IN " +
                    "(SELECT id FROM notices WHERE account_id = ? ORDER BY at DESC, id DESC LIMIT $MAX_NOTICES)",
                arrayOf(accountId, accountId),
            )
        }
        notifyChanged()
    }

    fun clearNotices(accountId: Long) {
        writableDatabase.delete("notices", "account_id = ?", arrayOf(accountId.toString()))
        notifyChanged()
    }

    // ------------------------------------------------------------ lecture

    private fun account(c: Cursor) = AccountRecord(
        id = c.long("id"),
        name = c.string("name"),
        principalUrl = c.string("principal_url"),
        username = c.string("username"),
        secret = c.stringOrNull("secret"),
        needsSignIn = c.bool("needs_sign_in"),
        lastSyncAt = c.longOrNull("last_sync_at"),
        lastSyncError = c.stringOrNull("last_sync_error"),
    )

    private fun accountValues(account: AccountRecord) = ContentValues().apply {
        put("name", account.name)
        put("principal_url", account.principalUrl)
        put("username", account.username)
        put("secret", account.secret)
        put("needs_sign_in", account.needsSignIn)
        put("last_sync_at", account.lastSyncAt)
        put("last_sync_error", account.lastSyncError)
    }

    private fun list(c: Cursor) = ListRecord(
        id = c.long("id"),
        accountId = c.long("account_id"),
        url = c.string("url"),
        name = c.string("name"),
        color = c.getInt(c.getColumnIndexOrThrow("color")),
        readOnly = c.bool("read_only"),
        syncToken = c.stringOrNull("sync_token"),
        lastFullSyncAt = c.longOrNull("last_full_sync_at"),
    )

    private fun listValues(list: ListRecord) = ContentValues().apply {
        put("account_id", list.accountId)
        put("url", list.url)
        put("name", list.name)
        put("color", list.color)
        put("read_only", list.readOnly)
        put("sync_token", list.syncToken)
        put("last_full_sync_at", list.lastFullSyncAt)
    }

    private fun notice(c: Cursor) = NoticeRecord(
        id = c.long("id"),
        accountId = c.long("account_id"),
        kind = NoticeRecord.Kind.valueOf(c.string("kind")),
        listName = c.string("list_name"),
        title = c.string("title"),
        detail = c.string("detail"),
        at = c.long("at"),
    )

    companion object {
        const val NAME = "task_norris_sync.db"
        private const val VERSION = 2

        /** Premier numéro de liste. Il ne change pas : les réglages par liste et les autres applis s'y fient. */
        const val FIRST_LIST_ID = 1_000_000_000L

        const val MAX_NOTICES = 50
    }
}

internal fun SQLiteDatabase.row(id: Long): SyncRow? =
    query("tasks", null, "id = ?", arrayOf(id.toString()), null, null, null).use { it.map(::row) }.firstOrNull()

internal fun SQLiteDatabase.rowByUid(listId: Long, uid: String): SyncRow? =
    query("tasks", null, "list_id = ? AND uid = ?", arrayOf(listId.toString(), uid), null, null, null)
        .use { it.map(::row) }.firstOrNull()

internal fun row(c: Cursor) = SyncRow(
    id = c.long("id"),
    listId = c.long("list_id"),
    uid = c.string("uid"),
    href = c.stringOrNull("href"),
    eTag = c.stringOrNull("etag"),
    body = c.stringOrNull("body"),
    title = c.string("title"),
    isDone = c.bool("done"),
    parentUid = c.stringOrNull("parent_uid"),
    isRecurring = c.bool("recurring"),
    isConfidential = c.bool("confidential"),
    sorting = c.longOrNull("sorting"),
    isDirty = c.bool("dirty"),
    isDeleted = c.bool("deleted"),
    revision = c.long("revision"),
    aisleTag = c.stringOrNull("aisle_tag"),
)

/** Toutes les colonnes de [row], sauf son id. */
internal fun rowValues(row: SyncRow) = ContentValues().apply {
    put("list_id", row.listId)
    put("uid", row.uid)
    put("href", row.href)
    put("etag", row.eTag)
    put("body", row.body)
    put("title", row.title)
    put("done", row.isDone)
    put("parent_uid", row.parentUid)
    put("recurring", row.isRecurring)
    put("confidential", row.isConfidential)
    put("sorting", row.sorting)
    put("dirty", row.isDirty)
    put("deleted", row.isDeleted)
    put("revision", row.revision)
    put("aisle_tag", row.aisleTag)
}

internal fun <T> Cursor.map(transform: (Cursor) -> T): List<T> =
    buildList { while (moveToNext()) add(transform(this@map)) }

private fun Cursor.long(column: String): Long = getLong(getColumnIndexOrThrow(column))
private fun Cursor.string(column: String): String = getString(getColumnIndexOrThrow(column))
private fun Cursor.bool(column: String): Boolean = getInt(getColumnIndexOrThrow(column)) != 0
private fun Cursor.longOrNull(column: String): Long? =
    getColumnIndexOrThrow(column).let { if (isNull(it)) null else getLong(it) }
private fun Cursor.stringOrNull(column: String): String? =
    getColumnIndexOrThrow(column).let { if (isNull(it)) null else getString(it) }
