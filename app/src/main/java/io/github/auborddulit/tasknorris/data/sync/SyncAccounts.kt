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
 * relus sur le serveur à chaque ouverture du choix des listes ; la connexion est
 * celle du kit graphisme, et un compte qu'elle ne sait plus joindre est arrêté.
 */
package io.github.auborddulit.tasknorris.data.sync

import de.jeanlucmakiola.caldav.CalDavDiscovery
import de.jeanlucmakiola.caldav.CollectionInfo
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
    /** L'adresse du serveur, à proposer pour se reconnecter ; toujours en https. */
    val signInAddress: String,
    /** Ce qui empêche ce compte de se synchroniser, ou nul. */
    val stop: AccountStop?,
) {
    /** Se reconnecter peut remettre ce compte en route. */
    val canSignIn: Boolean get() = stop != AccountStop.NOT_NEXTCLOUD
}

/** Les comptes CalDAV. */
class SyncAccounts(
    private val db: SyncDatabase,
    private val cipher: SecretCipher,
    private val gateway: CalDavGateway,
    private val scheduler: SyncScheduler,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** Ce qui empêche un compte de se synchroniser ; remplacé dans les essais, dont le serveur local est en http. */
    private val stopOf: (AccountRecord) -> AccountStop? = AccountStop::of,
) {

    sealed interface Outcome {
        data class Saved(val accountId: Long) : Outcome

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
            val principal = account.principalUrl.toHttpUrlOrNull()
            AccountSummary(
                id = account.id,
                name = account.name,
                host = principal?.host.orEmpty(),
                username = account.username,
                listNames = lists[account.id].orEmpty().map { it.name },
                needsSignIn = account.needsSignIn,
                lastSyncAt = account.lastSyncAt,
                lastSyncError = account.lastSyncError,
                pendingChanges = db.pendingCount(accountId = account.id),
                noticeCount = notices[account.id] ?: 0,
                signInAddress = principal?.let(::signInAddressOf).orEmpty(),
                stop = stopOf(account),
            )
        }
    }

    /** Vrai si cette connexion est celle d'un compte déjà là : ses listes sont alors gardées telles quelles. */
    suspend fun isKnown(username: String, found: CalDavDiscovery.Outcome.Found): Boolean =
        withContext(io) { existing(username, principalOf(found)) != null }

    /**
     * Garde un compte après une connexion réussie, avec les listes de [selected]. Si le compte est
     * déjà là, son mot de passe est remplacé et il repart : ses listes et ses modifications en
     * attente ne bougent pas, même s'il passe d'une adresse http:// à https://.
     *
     * Le mot de passe n'est écrit que chiffré. Tout se fait dans une transaction :
     * un échec ne laisse ni compte à moitié créé, ni liste orpheline.
     */
    suspend fun save(
        username: String,
        password: String,
        found: CalDavDiscovery.Outcome.Found,
        selected: Collection<CollectionInfo>,
    ): Outcome = withContext(io + NonCancellable) {
        val principal = principalOf(found)
        val secret = cipher.encrypt(password) ?: return@withContext Outcome.KeystoreRefused

        val accountId = runCatching {
            val current = existing(username, principal)
            val taken = db.accounts().filter { it.id != current?.id }.map { it.name }.toSet()
            db.transaction {
                val record = AccountRecord(
                    id = current?.id ?: 0L,
                    // Deux Nextcloud dans deux dossiers du même serveur : l'adresse entière les distingue.
                    name = accountName(username, principal).takeIf { it !in taken }
                        ?: "$username@${serverAddressOf(principal).substringAfter("://")}",
                    principalUrl = principal.toString(),
                    username = username,
                    secret = secret,
                    needsSignIn = false,
                    lastSyncAt = current?.lastSyncAt,
                    lastSyncError = null,
                )
                val id = if (current == null) {
                    db.insertAccount(record)
                } else {
                    db.updateAccount(record)
                    current.principalUrl.toHttpUrlOrNull()
                        ?.let { db.moveAddresses(current.id, originOf(it), originOf(principal)) }
                    current.id
                }
                attach(id, selected)
                id
            }
        }.getOrElse { return@withContext Outcome.NotSaved }

        db.notifyChanged()
        scheduler.syncNow()
        Outcome.Saved(accountId)
    }

    /**
     * Le compte du téléphone qui est celui-ci sur le serveur : la même adresse technique (elle ne
     * dépend ni du http, ni du nom tapé à la connexion, qui peut être une adresse e-mail).
     */
    private fun existing(username: String, principal: HttpUrl): AccountRecord? {
        val all = db.accounts()
        return all.firstOrNull { samePrincipal(it, principal) }
            ?: all.firstOrNull { it.username.equals(username, ignoreCase = true) && sameServer(it, principal) }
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
        if (account.needsSignIn || stopOf(account) != null) return@withContext Collections.NeedsSignIn
        val credentials = credentialsOf(account) ?: return@withContext Collections.NeedsSignIn
        when (val outcome = gateway.discover(account.principalUrl, credentials)) {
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
        if (credentials != null && !account.needsSignIn && stopOf(account) == null) {
            try {
                gateway.revokeAppPassword(credentials)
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

    private fun samePrincipal(account: AccountRecord, principal: HttpUrl): Boolean {
        val stored = account.principalUrl.toHttpUrlOrNull() ?: return false
        return stored.host == principal.host && stored.encodedPath.trimEnd('/') == principal.encodedPath.trimEnd('/') &&
            sameOrFormerPort(stored, principal)
    }

    private fun sameServer(account: AccountRecord, principal: HttpUrl): Boolean {
        val stored = account.principalUrl.toHttpUrlOrNull() ?: return false
        return serverAddressOf(stored).substringAfter("://") == serverAddressOf(principal).substringAfter("://")
    }

    /** Un compte en http peut revenir en https sur un autre port ; sinon, un autre port est un autre serveur. */
    private fun sameOrFormerPort(stored: HttpUrl, principal: HttpUrl): Boolean =
        stored.port == principal.port || (!stored.isHttps && principal.isHttps)

    private fun principalOf(found: CalDavDiscovery.Outcome.Found): HttpUrl = found.movedTo ?: found.principal

    companion object {
        /** Couleur d'une liste que le serveur donne sans couleur (celle d'Agendula). */
        const val DEFAULT_LIST_COLOR = 0xFF4C6FFF.toInt()

        /** « https://exemple.fr:8443/ » : ce qui change quand un serveur passe de http à https. */
        private fun originOf(url: HttpUrl): String = url.newBuilder().encodedPath("/").query(null).fragment(null).build().toString()

        /** L'adresse du Nextcloud telle qu'on la tape, retrouvée depuis l'adresse technique du compte. */
        internal fun serverAddressOf(principal: HttpUrl): String {
            val url = principal.toString()
            val dav = url.indexOf("/remote.php/")
            return if (dav >= 0) url.substring(0, dav) else originOf(principal).trimEnd('/')
        }

        /** La même, en https. Le port d'une adresse en http ne sert à rien en https : il est retiré. */
        internal fun signInAddressOf(principal: HttpUrl): String = serverAddressOf(
            if (principal.isHttps) principal else principal.newBuilder().scheme("https").port(443).build(),
        )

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
