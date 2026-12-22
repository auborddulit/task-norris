package io.github.auborddulit.tasknorris.data.sync

import android.content.Context
import io.github.auborddulit.tasknorris.data.share.SharedTasks
import io.github.auborddulit.tasknorris.domain.AppSettings
import io.github.auborddulit.tasknorris.domain.BuiltInLists
import io.github.auborddulit.tasknorris.domain.BuiltInStatus
import io.github.auborddulit.tasknorris.domain.syncAlertFor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import io.github.auborddulit.tasknorris.domain.SyncMode
import io.github.auborddulit.tasknorris.domain.TasksRepository
import kotlinx.coroutines.flow.first

/**
 * Tout ce qui fait la synchro intégrée, construit à la main et seulement quand
 * on s'en sert : en mode Agendula, rien d'ici n'est créé (ni base, ni client réseau).
 */
class BuiltInSync(
    context: Context,
    private val settings: AppSettings,
    /** Nom de l'appli envoyé au serveur ; il devient le nom du mot de passe d'appli dans Nextcloud. */
    userAgent: String,
) : BuiltInLists {
    private val app: Context = context.applicationContext

    // Chaque écriture prévient les applis qui lisent les listes (widget d'agenda…).
    val db: SyncDatabase by lazy { SyncDatabase(app, onChanged = { SharedTasks.notifyChange(app) }) }
    val cipher: SecretCipher by lazy { KeystoreSecretCipher() }
    val gateway: CalDavGateway by lazy { OkHttpCalDavGateway(userAgent) }
    val scheduler: SyncScheduler by lazy { WorkManagerSyncScheduler(context.applicationContext) }
    val engine: SyncEngine by lazy { SyncEngine(db, cipher, gateway) }
    val accounts: SyncAccounts by lazy { SyncAccounts(db, cipher, gateway, scheduler) }

    /** Les listes gardées sur le téléphone. Chaque modification programme un envoi au serveur. */
    override val repository: TasksRepository by lazy { LocalTasksRepository(db, onLocalChange = { scheduler.pushSoon() }) }

    override val status: Flow<BuiltInStatus>
        get() = accounts.observe().map { all ->
            BuiltInStatus(
                hasAccounts = all.isNotEmpty(),
                alert = syncAlertFor(all.any { it.needsSignIn }, all.sumOf { it.noticeCount }),
            )
        }.distinctUntilChanged()

    override fun syncNow() = scheduler.syncNow()

    override suspend fun start() = scheduler.setPeriodic(settings.syncIntervalMinutes.first())

    override fun stop() = scheduler.cancelAll()

    /** En mode Agendula, le fournisseur de listes ne montre plus rien ; en synchro intégrée, il les montre. */
    override fun modeChanged() = SharedTasks.notifyChange(app)

    /** Un travail de fond resté programmé ne synchronise rien si on est repassé par Agendula. */
    suspend fun isBuiltInMode(): Boolean = settings.syncMode.first() == SyncMode.BuiltIn
}
