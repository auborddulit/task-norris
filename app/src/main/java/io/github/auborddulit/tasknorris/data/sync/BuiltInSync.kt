package io.github.auborddulit.tasknorris.data.sync

import android.content.Context
import io.github.auborddulit.tasknorris.data.share.SharedTasks
import io.github.auborddulit.tasknorris.domain.AppSettings
import io.github.auborddulit.tasknorris.domain.BuiltInLists
import io.github.auborddulit.tasknorris.domain.BuiltInStatus
import io.github.auborddulit.tasknorris.domain.syncAlertFor
import io.github.auborddulit.kit.nextcloud.HttpJava
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import io.github.auborddulit.tasknorris.domain.TasksRepository
import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import io.github.auborddulit.tasknorris.domain.aisle.itemKey
import kotlinx.coroutines.flow.first

/** Tout ce qui fait la synchro, construit à la main et seulement quand on s'en sert. */
class BuiltInSync(
    context: Context,
    private val settings: AppSettings,
    /** Nom et version de l'appli, envoyés au serveur à chaque synchro. */
    userAgent: String,
    /** Portée qui vit aussi longtemps que l'appli : une connexion attend la réponse du navigateur. */
    private val scope: CoroutineScope,
) : BuiltInLists {
    private val app: Context = context.applicationContext

    // Chaque écriture prévient les applis qui lisent les listes (widget d'agenda…).
    val db: SyncDatabase by lazy {
        SyncDatabase(app, onChanged = { SharedTasks.notifyChange(app) }, onAisleFound = ::learnAisle)
    }
    val cipher: SecretCipher by lazy { KeystoreSecretCipher() }
    val gateway: CalDavGateway by lazy { OkHttpCalDavGateway(userAgent) }
    val scheduler: SyncScheduler by lazy { WorkManagerSyncScheduler(context.applicationContext) }
    val engine: SyncEngine by lazy { SyncEngine(db, cipher, gateway, onAisleReceived = ::learnAisle) }
    val accounts: SyncAccounts by lazy { SyncAccounts(db, cipher, gateway, scheduler) }

    /** Ajouter un compte ou se reconnecter. Une connexion commencée avant la fermeture de l'appli reprend ici. */
    val connection: AccountConnection by lazy {
        AccountConnection(
            accounts, gateway, AccountConnection.coffre(app), HttpJava(APP_PASSWORD_NAME),
            // Une erreur imprévue pendant une connexion ne doit jamais fermer l'appli.
            CoroutineScope(scope.coroutineContext + CoroutineExceptionHandler { _, _ -> }),
        )
    }

    /** Les listes gardées sur le téléphone. Chaque modification programme un envoi au serveur. */
    override val repository: TasksRepository by lazy { LocalTasksRepository(db, onLocalChange = { scheduler.pushSoon() }) }

    override val status: Flow<BuiltInStatus>
        get() = accounts.observe().map { all ->
            BuiltInStatus(
                hasAccounts = all.isNotEmpty(),
                alert = syncAlertFor(all.any { it.needsSignIn || it.stop != null }, all.sumOf { it.noticeCount }),
            )
        }.distinctUntilChanged()

    override fun syncNow() = scheduler.syncNow()

    override suspend fun start() = scheduler.setPeriodic(settings.syncIntervalMinutes.first())

    /** Une étiquette de rayon venue d'ailleurs entre dans la mémoire. Appelé hors de l'écran, attendre évite de la perdre. */
    private fun learnAisle(listId: Long, title: String, aisle: Aisle) {
        runBlocking { settings.rememberAisle(listId, itemKey(title), aisle) }
    }

    private companion object {
        /** Le nom de l'accès dans Nextcloud : Paramètres, Sécurité, « Appareils et sessions ». */
        const val APP_PASSWORD_NAME = "Task Norris (Android)"
    }
}

