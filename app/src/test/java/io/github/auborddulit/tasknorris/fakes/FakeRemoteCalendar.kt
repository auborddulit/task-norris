/*
 * Adapté d'Agendula (https://codeberg.org/jlmakiola/agendula), fichier
 * app/src/testFull/java/de/jeanlucmakiola/agendula/data/sync/SyncFakes.kt.
 * Copyright (c) 2026 Jean-Luc Makiola. Licence MIT : texte dans NOTICE.md,
 * à la racine du dépôt.
 * SPDX-License-Identifier: MIT
 *
 * Changements pour Task Norris : le nom du paquet ; le faux stockage suit le
 * modèle de Task Norris (une ligne par ressource).
 */
package io.github.auborddulit.tasknorris.fakes

import io.github.auborddulit.tasknorris.domain.sync.Applied
import de.jeanlucmakiola.caldav.CalendarCollection
import de.jeanlucmakiola.caldav.CalendarComponent
import de.jeanlucmakiola.caldav.ChangeSet
import de.jeanlucmakiola.caldav.CollectionInfo
import de.jeanlucmakiola.caldav.DeleteOutcome
import de.jeanlucmakiola.caldav.ETag
import de.jeanlucmakiola.caldav.FetchResult
import de.jeanlucmakiola.caldav.PutOutcome
import de.jeanlucmakiola.caldav.RemoteCalendar
import de.jeanlucmakiola.caldav.RemoteRef
import de.jeanlucmakiola.caldav.RemoteResource
import io.github.auborddulit.tasknorris.domain.sync.SyncRow
import io.github.auborddulit.tasknorris.domain.sync.SyncStore
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** Un [SyncStore] en mémoire, avec les mêmes règles de révision que la vraie base. */
class InMemorySyncStore(rows: List<SyncRow> = emptyList()) : SyncStore {

    val rows = rows.toMutableList()
    val readOnlyWrites = mutableListOf<Pair<Long, Boolean>>()

    /** In order, so a test can prove the token was stored *after* its bodies. */
    val tokenWrites = mutableListOf<String?>()
    private var nextId = 1L

    /** Joue une modification de l'utilisateur pendant la synchro, juste avant l'écriture suivante. */
    var beforeWrite: (() -> Unit)? = null

    override fun rowsIn(listId: Long) = rows.filter { it.listId == listId }

    fun insert(row: SyncRow): Long {
        nextId = maxOf(nextId, (rows.maxOfOrNull { it.id } ?: 0L) + 1)
        val id = nextId++
        rows += row.copy(id = id)
        return id
    }

    fun edit(id: Long, transform: (SyncRow) -> SyncRow) {
        val index = rows.indexOfFirst { it.id == id }
        rows[index] = transform(rows[index]).copy(isDirty = true, revision = rows[index].revision + 1)
    }

    fun byUid(uid: String): SyncRow? = rows.firstOrNull { it.uid == uid }

    override fun applyDownload(row: SyncRow): Applied {
        beforeWrite?.also { beforeWrite = null }?.invoke()
        if (row.id == 0L) return Applied(insert(row))
        val index = rows.indexOfFirst { it.id == row.id }
        if (index < 0) return Applied(row.id)
        val current = rows[index]
        rows[index] = if (current.revision == row.revision) {
            row
        } else {
            current.copy(href = row.href, eTag = row.eTag, body = row.body)
        }
        return Applied(row.id)
    }

    override fun markSynced(row: SyncRow, href: String, eTag: String?, body: String) {
        beforeWrite?.also { beforeWrite = null }?.invoke()
        val index = rows.indexOfFirst { it.id == row.id }
        if (index < 0) return
        val current = rows[index]
        rows[index] = current.copy(
            href = href,
            eTag = eTag,
            body = body,
            isDirty = current.isDirty && current.revision != row.revision,
        )
    }

    override fun clearTombstone(id: Long) {
        val index = rows.indexOfFirst { it.id == id }
        if (index >= 0) rows[index] = rows[index].copy(isDeleted = false, isDirty = false)
    }

    override fun deleteAll(ids: List<Long>) {
        rows.removeAll { it.id in ids }
    }

    override fun setListReadOnly(listId: Long, readOnly: Boolean) {
        readOnlyWrites += listId to readOnly
    }

    override fun setSyncToken(listId: Long, token: String?) {
        tokenWrites += token
    }
}

/** An in-memory CalDAV collection that answers like a server rather than a mock. */
class FakeRemoteCalendar(override val url: HttpUrl = "http://server/dav/tasks/".toHttpUrl()) : RemoteCalendar {

    data class Stored(var eTag: ETag?, var body: String)

    val resources = linkedMapOf<String, Stored>()
    val log = mutableListOf<String>()

    var readOnly = false
    var shared = false
    var supportsSyncCollection = false
    var syncToken: String? = null

    /** Pages the next `changes()` calls will return, in order. */
    val changePages = ArrayDeque<ChangeSet>()
    var stateFailure: Throwable? = null
    var listFailure: String? = null
    var fetchFailure: String? = null

    /** Returns non-null to pre-empt the default behaviour for that href. */
    var onPut: ((HttpUrl) -> PutOutcome?)? = null
    var onDelete: ((HttpUrl) -> DeleteOutcome?)? = null
    var onFetch: ((List<HttpUrl>) -> Result<FetchResult>?)? = null

    fun href(name: String): String = url.newBuilder().addPathSegment(name).build().toString()

    fun put(name: String, body: String, eTag: String? = "e-$name") {
        resources[href(name)] = Stored(eTag?.let { ETag(it, weak = false) }, body)
    }

    fun body(name: String): String? = resources[href(name)]?.body

    override fun state(): Result<CalendarCollection.State> {
        stateFailure?.let { return Result.failure(it) }
        return Result.success(
            CalendarCollection.State(
                collection = CollectionInfo(
                    url = url,
                    displayName = "Tasks",
                    color = null,
                    components = CalendarComponent.TASKS,
                    readOnly = readOnly,
                    isShared = shared,
                    supportsSyncCollection = supportsSyncCollection,
                    maxResourceSize = null,
                    push = null,
                ),
                ctag = "ctag",
                syncToken = syncToken,
            ),
        )
    }

    override fun changes(token: String?): ChangeSet {
        log += "CHANGES $token"
        return changePages.removeFirstOrNull()
            ?: ChangeSet.Failed("the test queued no page for token $token")
    }

    override fun list(): Result<List<RemoteRef>> {
        listFailure?.let { return Result.failure(IllegalStateException(it)) }
        log += "LIST"
        return Result.success(
            resources.map { (href, stored) -> RemoteRef(href.toHttpUrl(), stored.eTag) },
        )
    }

    override fun fetch(hrefs: List<HttpUrl>): Result<FetchResult> {
        log += "FETCH ${hrefs.joinToString(",") { it.pathSegments.last() }}"
        onFetch?.invoke(hrefs)?.let { return it }
        fetchFailure?.let { return Result.failure(IllegalStateException(it)) }
        val found = hrefs.mapNotNull { href ->
            resources[href.toString()]?.let { RemoteResource(href, it.eTag, it.body) }
        }
        return Result.success(
            FetchResult(
                resources = found,
                missing = hrefs.filterNot { it.toString() in resources },
                failed = emptyList(),
                unsolicited = emptyList(),
            ),
        )
    }

    override fun create(name: String, iCalendar: String): PutOutcome {
        val href = url.newBuilder().addPathSegment(name).build()
        log += "CREATE $name"
        onPut?.invoke(href)?.let { return it }
        if (href.toString() in resources) return PutOutcome.NameTaken(href)
        val eTag = ETag("e-$name", weak = false)
        resources[href.toString()] = Stored(eTag, iCalendar)
        return PutOutcome.Stored(href, eTag)
    }

    override fun update(href: HttpUrl, eTag: String?, iCalendar: String): PutOutcome {
        log += "UPDATE ${href.pathSegments.last()} if-match=$eTag"
        onPut?.invoke(href)?.let { return it }
        val stored = resources[href.toString()] ?: return PutOutcome.Vanished
        if (eTag != null && stored.eTag?.value != eTag) return PutOutcome.ServerNewer
        val fresh = ETag("e-${resources.size}-${iCalendar.hashCode()}", weak = false)
        stored.eTag = fresh
        stored.body = iCalendar
        return PutOutcome.Stored(href, fresh)
    }

    override fun delete(href: HttpUrl, eTag: String?): DeleteOutcome {
        log += "DELETE ${href.pathSegments.last()} if-match=$eTag"
        onDelete?.invoke(href)?.let { return it }
        val stored = resources[href.toString()] ?: return DeleteOutcome.Deleted
        if (eTag != null && stored.eTag?.value != eTag) return DeleteOutcome.ServerNewer
        resources.remove(href.toString())
        return DeleteOutcome.Deleted
    }
}
