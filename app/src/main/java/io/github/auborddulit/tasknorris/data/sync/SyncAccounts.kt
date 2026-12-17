/*
 * Adapté d'Agendula (https://codeberg.org/jlmakiola/agendula), fichier
 * app/src/full/java/de/jeanlucmakiola/agendula/data/sync/AccountRepository.kt.
 * Copyright (c) 2026 Jean-Luc Makiola. Licence MIT : texte dans NOTICE.md,
 * à la racine du dépôt.
 * SPDX-License-Identifier: MIT
 *
 * Changements pour Task Norris : les comptes vivent dans la base de l'appli
 * (pas de compte Android système, pas de notifications poussées) ; une liste
 * qu'on arrête de synchroniser quitte le téléphone, Task Norris n'ayant pas de
 * listes « sur l'appareil seulement » ; le nom et la couleur d'une liste sont
 * relus sur le serveur à chaque ouverture du choix des listes.
 */
package io.github.auborddulit.tasknorris.data.sync

import de.jeanlucmakiola.caldav.CalDavDiscovery
import de.jeanlucmakiola.caldav.CollectionInfo
import de.jeanlucmakiola.caldav.ServerTrust
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Un compte, avec ce que l'écran des réglages en montre. */
data class AccountSummary(
    val id: Long,
    val name: String,
    val host: String,
    val username: String,
    val listNames: List<String>,
    val needsSignIn: Boolean,
    val lastSyncAt: Long?,
    val lastSyncError: String?,
    /** Modifications faites ici et pas encore envoyées. */
    val pendingChanges: Int,
    /** Modifications abandonnées ou tâches mises de côté, à lire dans le détail du compte. */
    val noticeCount: Int,
    val usesCleartext: Boolean,
    val trustedCertificates: Set<String>,
)

/** Les comptes CalDAV de la synchro intégrée. */
class SyncAccounts(
    private val db: SyncDatabase,
    private val cipher: SecretCipher,
    private val gateway: CalDavGateway,
    private val scheduler: SyncScheduler,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {

    sealed interface Outcome {
        data class Created(val accountId: Long) : Outcome

        /** Ce compte est déjà là et il marche. */
        data object AlreadyExists : Outcome

        /** Le Keystore du téléphone a refusé de chiffrer le mot de passe. */
        data object KeystoreRefused : Outcome

        /** La base n'a pas pu être écrite. */
        data object NotSaved : Outcome
    }

    /** What the server offers an existing account, beside what it already syncs. */
    sealed interface Collections {
        data class Found(
            val collections: List<CollectionInfo>,
            /** Adresses des collections que ce compte synchronise déjà. */
            val attached: Set<String>,
        ) : Collections

        /** The account is stopped, or has no credential we can use. */
        data object NeedsSignIn : Collections

        data class Failed(val cause: CalDavDiscovery.Outcome.Cause?) : Collections
    }

    fun observe(): Flow<List<AccountSummary>> =
        db.changes.map { summaries() }.conflate().flowOn(io).distinctUntilChanged()

    suspend fun hasAccounts(): Boolean = withContext(io) { db.accounts().isNotEmpty() }

    suspend fun account(accountId: Long): AccountRecord? = withContext(io) { db.account(accountId) }

    fun observeNotices(accountId: Long): Flow<List<NoticeRecord>> =
        db.changes.map { db.notices(accountId) }.conflate().flowOn(io).distinctUntilChanged()

    private fun summaries(): List<AccountSummary> {
        val lists = db.lists().groupBy { it.accountId }
        val notices = db.noticeCounts()
        return db.accounts().map { account ->
            AccountSummary(
                id = account.id,
                name = account.name,
                host = account.principalUrl.toHttpUrlOrNull()?.host.orEmpty(),
                username = account.username,
                listNames = lists[account.id].orEmpty().map { it.name },
                needsSignIn = account.needsSignIn,
                lastSyncAt = account.lastSyncAt,
                lastSyncError = account.lastSyncError,
                pendingChanges = db.pendingCount(accountId = account.id),
                noticeCount = notices[account.id] ?: 0,
                usesCleartext = account.allowCleartext,
                trustedCertificates = account.trustedCertificates,
            )
        }
    }

    /**
     * Enregistre un compte après une connexion réussie, ou remet en route
     * [reauthenticating] s'il s'agit du même serveur.
     *
     * Le mot de passe n'est écrit que chiffré. Tout se fait dans une transaction :
     * un échec ne laisse ni compte à moitié créé, ni liste orpheline.
     */
    suspend fun create(
        username: String,
        password: String,
        found: CalDavDiscovery.Outcome.Found,
        selected: Collection<CollectionInfo>,
        trust: ServerTrust,
        reauthenticating: Long? = null,
    ): Outcome = withContext(io + NonCancellable) {
        val principal = found.movedTo ?: found.principal
        val name = accountName(username, principal)
        val secret = cipher.encrypt(password) ?: return@withContext Outcome.KeystoreRefused

        val all = db.accounts()
        val target = reauthenticating?.let { id -> all.firstOrNull { it.id == id } }
            ?.takeIf { sameServer(it, principal) }
            // Le même compte, arrêté parce que son mot de passe ne marchait plus.
            ?: all.firstOrNull { it.name == name && it.needsSignIn }
        if (target == null && all.any { it.name == name }) return@withContext Outcome.AlreadyExists

        val accountId = runCatching {
            db.transaction {
                val record = AccountRecord(
                    id = target?.id ?: 0L,
                    name = if (target == null || all.none { it.name == name && it.id != target.id }) name else target.name,
                    principalUrl = principal.toString(),
                    username = username,
                    secret = secret,
                    trustedCertificates = trust.pinnedCertificates,
                    allowCleartext = trust.allowCleartext,
                    needsSignIn = false,
                    lastSyncAt = target?.lastSyncAt,
                    lastSyncError = null,
                )
                val id = if (target == null) db.insertAccount(record) else record.id.also { db.updateAccount(record) }
                attach(id, selected)
                id
            }
        }.getOrElse { return@withContext Outcome.NotSaved }

        db.notifyChanged()
        scheduler.syncNow()
        Outcome.Created(accountId)
    }

    /** Ajoute les collections de [selected] que le compte ne synchronise pas encore. */
    private fun attach(accountId: Long, selected: Collection<CollectionInfo>) {
        val known = db.lists(accountId).associateBy { it.url }
        selected.forEach { collection ->
            val url = collection.url.toString()
            val current = known[url]
            if (current == null) {
                db.insertList(
                    ListRecord(
                        accountId = accountId,
                        url = url,
                        name = displayNameOf(collection),
                        color = collection.color ?: DEFAULT_LIST_COLOR,
                        readOnly = collection.readOnly,
                    ),
                )
            } else {
                db.updateListInfo(current.id, displayNameOf(collection), collection.color ?: current.color, collection.readOnly)
            }
        }
    }

    /**
     * Re-runs discovery for [accountId], so lists added on the server after
     * setup can be picked up and ones that are synced can be dropped.
     */
    suspend fun collections(accountId: Long): Collections = withContext(io) {
        val account = db.account(accountId) ?: return@withContext Collections.Failed(null)
        if (account.needsSignIn) return@withContext Collections.NeedsSignIn
        val credentials = credentialsOf(account) ?: return@withContext Collections.NeedsSignIn
        when (val outcome = gateway.discover(account.principalUrl, credentials, trustOf(account))) {
            is CalDavDiscovery.Outcome.Found -> {
                // Un nom ou une couleur changés sur le serveur arrivent ici.
                val offered = outcome.collections.associateBy { it.url.toString() }
                db.lists(accountId).forEach { list ->
                    offered[list.url]?.let { info ->
                        db.updateListInfo(list.id, displayNameOf(info), info.color ?: list.color, info.readOnly)
                    }
                }
                Collections.Found(outcome.collections, db.lists(accountId).map { it.url }.toSet())
            }
            is CalDavDiscovery.Outcome.NeedsAuthentication,
            CalDavDiscovery.Outcome.Unauthenticated,
            -> Collections.NeedsSignIn
            is CalDavDiscovery.Outcome.NotCalDav -> Collections.Failed(outcome.cause)
            is CalDavDiscovery.Outcome.Failed -> Collections.Failed(outcome.cause)
            is CalDavDiscovery.Outcome.UntrustedCertificate -> Collections.Failed(CalDavDiscovery.Outcome.Cause.TLS)
        }
    }

    /** Modifications pas encore envoyées dans les listes de ce compte que [selected] ne garde pas. */
    suspend fun pendingInDropped(accountId: Long, offered: List<CollectionInfo>, selected: Set<HttpUrl>): Int =
        withContext(io) { dropped(accountId, offered, selected).sumOf { db.pendingCount(listId = it.id) } }

    /**
     * Makes [selected] the synced subset of [offered] for [accountId]. Newly
     * ticked collections are attached and synced; unticked ones leave this
     * device with their tasks. Nothing is deleted on the server either way.
     */
    suspend fun setSyncedCollections(accountId: Long, offered: List<CollectionInfo>, selected: Set<HttpUrl>) =
        withContext(io + NonCancellable) {
            if (db.account(accountId) == null) return@withContext
            val synced = db.lists(accountId).map { it.url }.toSet()
            val toAttach = offered.filter { it.url in selected && it.url.toString() !in synced }
            db.transaction { attach(accountId, toAttach) }
            dropped(accountId, offered, selected).forEach { db.deleteList(it.id) }
            db.notifyChanged()
            if (toAttach.isNotEmpty()) scheduler.syncNow()
        }

    /** Only collections that are still offered are judged: one the server stopped listing is left alone. */
    private fun dropped(accountId: Long, offered: List<CollectionInfo>, selected: Set<HttpUrl>): List<ListRecord> {
        val offeredUrls = offered.map { it.url.toString() }.toSet()
        val selectedUrls = selected.map { it.toString() }.toSet()
        return db.lists(accountId).filter { it.url in offeredUrls && it.url !in selectedUrls }
    }

    /**
     * Retire le compte du téléphone, avec ses listes et ses tâches. Rien n'est
     * supprimé sur le serveur. Le mot de passe d'appli créé par Nextcloud lui est
     * rendu (révoqué), au mieux : sans réseau, il reste dans la liste des
     * appareils du serveur.
     */
    suspend fun remove(accountId: Long) = withContext(io) {
        val account = db.account(accountId) ?: return@withContext
        val credentials = credentialsOf(account)
        if (credentials != null && !account.needsSignIn) {
            try {
                gateway.revokeAppPassword(credentials, trustOf(account))
            } catch (_: CancellationException) {
                // Best effort : la suppression locale a lieu de toute façon.
            } catch (_: Exception) {
            }
        }
        withContext(NonCancellable) { db.deleteAccount(accountId) }
    }

    /** Redonne sa chance à tout ce que la synchro avait mis de côté, et resynchronise. */
    suspend fun retryQuarantined(accountId: Long) = withContext(io) {
        db.clearQuarantine(accountId)
        scheduler.syncNow()
    }

    suspend fun dismissNotices(accountId: Long) = withContext(io) { db.clearNotices(accountId) }

    private fun credentialsOf(account: AccountRecord): CalDavGateway.Credentials? {
        val origin = account.principalUrl.toHttpUrlOrNull() ?: return null
        val password = (cipher.decrypt(account.secret) as? SecretCipher.Secret.Present)?.value ?: return null
        return CalDavGateway.Credentials(account.username, password, origin)
    }

    private fun sameServer(account: AccountRecord, principal: HttpUrl): Boolean {
        val stored = account.principalUrl.toHttpUrlOrNull() ?: return true
        return stored.host.equals(principal.host, ignoreCase = true)
    }

    companion object {
        /** Couleur d'une liste que le serveur donne sans couleur (celle d'Agendula). */
        const val DEFAULT_LIST_COLOR = 0xFF4C6FFF.toInt()

        fun trustOf(account: AccountRecord) = ServerTrust(account.trustedCertificates, account.allowCleartext)

        /** « utilisateur@serveur », avec le port s'il n'est pas celui par défaut. */
        fun accountName(username: String, principal: HttpUrl): String {
            val port = principal.port.takeIf { it != HttpUrl.defaultPort(principal.scheme) }
            return "$username@${principal.host}${port?.let { ":$it" }.orEmpty()}"
        }

        fun displayNameOf(collection: CollectionInfo): String =
            collection.displayName?.takeIf { it.isNotBlank() }
                ?: collection.url.pathSegments.lastOrNull { it.isNotEmpty() }.orEmpty()
    }
}
