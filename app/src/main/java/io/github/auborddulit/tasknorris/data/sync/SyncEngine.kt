/*
 * Adapté d'Agendula (https://codeberg.org/jlmakiola/agendula), fichiers
 * app/src/full/java/de/jeanlucmakiola/agendula/data/sync/SyncEngine.kt,
 * SyncCadenceStore.kt et KeyedMutex.kt.
 * Copyright (c) 2026 Jean-Luc Makiola. Licence MIT : texte dans NOTICE.md,
 * à la racine du dépôt.
 * SPDX-License-Identifier: MIT
 *
 * Changements pour Task Norris : l'état de la synchro (dernier passage complet,
 * compteurs, avis, « reconnecte-toi ») est gardé dans la base locale au lieu de
 * plusieurs fichiers DataStore ; pas de notifications poussées.
 */
package io.github.auborddulit.tasknorris.data.sync

import de.jeanlucmakiola.caldav.RemoteCalendar
import io.github.auborddulit.tasknorris.domain.sync.CollectionSyncer
import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import io.github.auborddulit.tasknorris.domain.sync.Quarantine
import io.github.auborddulit.tasknorris.domain.sync.SyncReport
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.ConcurrentHashMap

/** Synchronise un compte : chacune de ses listes, l'une après l'autre. */
class SyncEngine(
    private val db: SyncDatabase,
    private val cipher: SecretCipher,
    private val gateway: CalDavGateway,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    /** Ce qui empêche un compte de se synchroniser ; remplacé dans les essais, dont le serveur local est en http. */
    private val stopOf: (AccountRecord) -> AccountStop? = AccountStop::of,
    onAisleReceived: (listId: Long, title: String, aisle: Aisle) -> Unit = { _, _, _ -> },
) {

    /** Why an account could not be synced at all, as opposed to one of its lists. */
    sealed interface Result {
        data class Synced(val reports: List<SyncReport>) : Result

        /** The credential is refused, gone or undecryptable: only re-authentication helps. */
        data class NeedsSignIn(val accountId: Long, val reason: String) : Result

        data class Misconfigured(val reason: String) : Result
    }

    private val store = SqliteSyncStore(db, onAisleReceived)

    /**
     * One run per account at a time. The one-time and the periodic work have
     * different names, so WorkManager happily runs both at once — and two runs
     * downloading the same new resource would race each other.
     */
    private val running = ConcurrentHashMap<Long, Mutex>()

    /** Synchronise tous les comptes. Un compte en panne n'arrête pas les autres. */
    suspend fun syncAll(): Map<Long, Result> =
        withContext(io) { db.accounts() }.associate { it.id to sync(it.id) }

    suspend fun sync(accountId: Long): Result =
        running.getOrPut(accountId) { Mutex() }.withLock { withContext(io) { syncLocked(accountId) } }

    private fun syncLocked(accountId: Long): Result {
        val account = db.account(accountId) ?: return Result.Misconfigured("no such account: $accountId")

        // ⚠️ Before anything reaches the network. A periodic request that outlives
        // the stop — or a manual trigger on a stopped account — must not spend a
        // request on a credential we already know the server rejects: Nextcloud
        // throttles then 429s per source IP, and that lands on the user's other
        // clients rather than on us.
        if (account.needsSignIn) return Result.NeedsSignIn(accountId, "waiting for you to sign in again")

        // Un compte d'avant la connexion du kit, que Task Norris ne sait plus joindre : rien ne part,
        // rien n'est effacé, et l'écran du compte dit pourquoi.
        stopOf(account)?.let { return Result.NeedsSignIn(accountId, "account stopped: $it") }

        val origin = account.principalUrl.toHttpUrlOrNull()
            ?: return Result.Misconfigured("account has no principal URL").also {
                db.recordSync(accountId, at = null, error = it.reason)
            }
        val password = when (val secret = cipher.decrypt(account.secret)) {
            is SecretCipher.Secret.Present -> secret.value
            SecretCipher.Secret.Absent -> return stopForSignIn(accountId, "no stored password")
            is SecretCipher.Secret.Unrecoverable -> return stopForSignIn(accountId, secret.reason)
        }
        val credentials = CalDavGateway.Credentials(account.username, password, origin)

        val reports = syncCollections(account) { url -> gateway.collection(url, credentials) }

        // ⚠️ Before the auth check, not after it. A 401 on one collection does
        // not un-discard an edit another collection already destroyed.
        recordNotices(account, reports)

        if (reports.any { it.authFailure }) {
            // ⚠️ Stop the account rather than let the schedule keep trying: there
            // is nothing here to retry, the fix is a sign-in only the user can do.
            return stopForSignIn(accountId, "the server rejected the credentials")
        }
        return Result.Synced(reports)
    }

    /**
     * Marks an account as stopped until the user signs in again. The flag does
     * the work: [sync] refuses before touching the network, so a scheduled run
     * that survives costs nothing.
     */
    private fun stopForSignIn(accountId: Long, reason: String): Result {
        db.setNeedsSignIn(accountId, true)
        db.recordSync(accountId, at = null, error = reason)
        return Result.NeedsSignIn(accountId, reason)
    }

    /** Split out from [sync] so the reconciliation can be driven without a network. */
    internal fun syncCollections(account: AccountRecord, remoteFor: (HttpUrl) -> RemoteCalendar): List<SyncReport> {
        // Lists owing a DELETE first: a task moved between two of this account's
        // collections then leaves the old one before it arrives in the new one,
        // which a server that keeps UIDs unique per account needs.
        val owing = db.listsWithTombstones()
        val lists = db.lists(account.id).sortedBy { it.id !in owing }
        val listIds = lists.map { it.id }.toSet()

        // Only this account's keys are read and written back: another account
        // may be syncing at the same time.
        fun mine(key: String) = key.substringBefore('|').toLongOrNull() in listIds
        val counts = db.quarantine().filterKeys(::mine).toMutableMap()
        val syncer = CollectionSyncer(store, nowMillis)
        val now = nowMillis()

        // Never reconciled, or the token has been trusted long enough.
        val due = lists.associate { list ->
            val since = list.lastFullSyncAt
            list.id to (since == null || now - since >= FULL_RECONCILIATION_INTERVAL_MILLIS)
        }

        val reports = lists.map { list ->
            val url = list.url.toHttpUrlOrNull()
                ?: return@map SyncReport(list.id, list.name, failure = "list has no collection URL")
            syncer.sync(
                list = list.toSyncList(),
                remote = remoteFor(url),
                quarantine = counts,
                fullReconciliationDue = due[list.id] == true,
            )
        }

        // ⚠️ Only the runs that were *due*. A server without `sync-collection`
        // reconciles in full every single time, so recording each one would keep
        // the clock permanently fresh and silently disable everything hung off
        // the periodic mark — the download-side quarantine probe above all.
        reports.filter { it.reconciledInFull && it.failure == null && due[it.listId] == true }
            .forEach { db.setLastFullSync(it.listId, now) }

        db.replaceQuarantine(listIds, counts)
        db.recordSync(account.id, at = now, error = reports.firstNotNullOfOrNull { it.failure })
        return reports
    }

    /** Garde une trace de ce que la synchro a détruit ou mis de côté, pour le dire à l'utilisateur. */
    private fun recordNotices(account: AccountRecord, reports: List<SyncReport>) {
        val now = nowMillis()
        val fresh = reports.flatMap { report ->
            val discarded = report.discardedEdits.map { edit ->
                NoticeRecord(
                    accountId = account.id,
                    kind = NoticeRecord.Kind.DISCARDED_EDIT,
                    listName = report.listName,
                    title = edit.title.orEmpty(),
                    detail = edit.cause.name,
                    at = now,
                )
            }
            // Seulement ce qui a atteint le seuil : un échec isolé se répare souvent seul.
            val stuck = report.quarantined.filter { it.failures >= Quarantine.THRESHOLD }
            val titles = if (stuck.isEmpty()) emptyMap() else {
                db.rows(report.listId).associate { it.key to it.title }
            }
            discarded + stuck.map { resource ->
                NoticeRecord(
                    accountId = account.id,
                    kind = NoticeRecord.Kind.QUARANTINED,
                    listName = report.listName,
                    // Le titre connu ici ; sinon le nom du fichier, qui est tout ce qu'on a.
                    title = titles[resource.href]?.takeIf { it.isNotBlank() }
                        ?: resource.href.substringAfterLast('/'),
                    detail = resource.reason,
                    at = now,
                )
            }
        }
        db.addNotices(account.id, fresh)
    }

    companion object {
        /**
         * How long a sync token is trusted before the collection is compared in
         * full again: a token the server accepts over a pruned change log answers
         * "nothing changed" with no error.
         */
        const val FULL_RECONCILIATION_INTERVAL_MILLIS = 24L * 60 * 60 * 1000
    }
}
