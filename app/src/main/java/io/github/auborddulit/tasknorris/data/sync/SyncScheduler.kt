/*
 * Adapté d'Agendula (https://codeberg.org/jlmakiola/agendula), fichiers
 * app/src/full/java/de/jeanlucmakiola/agendula/data/sync/SyncTrigger.kt,
 * SyncWorker.kt et SyncPushWorker.kt.
 * Copyright (c) 2026 Jean-Luc Makiola. Licence MIT : texte dans NOTICE.md,
 * à la racine du dépôt.
 * SPDX-License-Identifier: MIT
 *
 * Changements pour Task Norris : un seul travail synchronise tous les comptes ;
 * pas de travail « prioritaire » (il demanderait une notification) ; pas de
 * compte Android système ni de notifications poussées ; une panne de réseau en
 * pleine synchro est retentée deux fois.
 */
package io.github.auborddulit.tasknorris.data.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.auborddulit.tasknorris.TaskNorrisApplication
import io.github.auborddulit.tasknorris.domain.sync.SyncFailure
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.concurrent.TimeUnit

/** Quand synchroniser. Derrière une interface : les tests n'ont pas de WorkManager. */
interface SyncScheduler {
    /** Tout de suite (dès qu'il y a du réseau) : à l'ouverture, sur demande, après un changement de compte. */
    fun syncNow()

    /** Peu après une modification locale. Des modifications rapprochées ne font qu'une synchro. */
    fun pushSoon()

    /** Synchro régulière en arrière-plan toutes les [minutes] minutes ; 0 l'arrête. */
    fun setPeriodic(minutes: Int, intervalChanged: Boolean = false)

    /** Arrête tout : on repasse par Agendula. */
    fun cancelAll()

    /** Vrai pendant qu'une synchro tourne, pour le dire à l'écran. */
    val running: Flow<Boolean>
}

/**
 * La planification par WorkManager.
 *
 * Seule contrainte : être connecté. C'est ce qui fait partir les modifications
 * faites en mode avion dès que le réseau revient, même appli fermée.
 */
class WorkManagerSyncScheduler(private val context: Context) : SyncScheduler {

    private val workManager: WorkManager get() = WorkManager.getInstance(context)

    override fun syncNow() {
        workManager.enqueueUniqueWork(
            SYNC,
            // Une synchro déjà en cours est suivie d'une autre : ce qui a changé
            // pendant qu'elle tournait ne reste pas en attente.
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(CONNECTED).build(),
        )
    }

    override fun pushSoon() {
        workManager.enqueueUniqueWork(
            PUSH,
            // REPLACE : chaque nouvelle modification repousse le départ.
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<SyncPushWorker>()
                .setInitialDelay(PUSH_DELAY_SECONDS, TimeUnit.SECONDS)
                .build(),
        )
    }

    override fun setPeriodic(minutes: Int, intervalChanged: Boolean) {
        if (minutes <= 0) {
            workManager.cancelUniqueWork(PERIODIC)
            return
        }
        val flex = (minutes / 4L).coerceIn(MIN_FLEX_MINUTES, MAX_FLEX_MINUTES)
        workManager.enqueueUniquePeriodicWork(
            PERIODIC,
            if (intervalChanged) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(minutes.toLong(), TimeUnit.MINUTES, flex, TimeUnit.MINUTES)
                .setConstraints(CONNECTED)
                .build(),
        )
    }

    override fun cancelAll() {
        workManager.cancelUniqueWork(SYNC)
        workManager.cancelUniqueWork(PUSH)
        workManager.cancelUniqueWork(PERIODIC)
    }

    override val running: Flow<Boolean>
        get() = combine(
            workManager.getWorkInfosForUniqueWorkFlow(SYNC),
            workManager.getWorkInfosForUniqueWorkFlow(PERIODIC),
        ) { once, periodic -> (once + periodic).any { it.state == WorkInfo.State.RUNNING } }.distinctUntilChanged()

    private companion object {
        const val SYNC = "caldav-sync"
        const val PUSH = "caldav-sync-push"
        const val PERIODIC = "caldav-sync-periodic"

        /** Délai après une modification, comme dans Agendula. */
        const val PUSH_DELAY_SECONDS = 30L
        const val MIN_FLEX_MINUTES = 5L
        const val MAX_FLEX_MINUTES = 60L

        val CONNECTED = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    }
}

/** Synchronise tous les comptes. Le résultat (date, erreur) est écrit dans la base, pas ici. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val sync = (applicationContext as? TaskNorrisApplication)?.sync ?: return Result.failure()
        if (!sync.isBuiltInMode()) return Result.success()
        val results = sync.engine.syncAll()
        // Le réseau a lâché en route : WorkManager réessaie un peu plus tard.
        // Tout autre échec attend le prochain passage (il ne se répare pas seul).
        val unreachable = results.values.any { result ->
            result is SyncEngine.Result.Synced && result.reports.any { report ->
                report.failure?.let { SyncFailure.of(it).kind == SyncFailure.Kind.UNREACHABLE } == true
            }
        }
        return if (unreachable && runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
    }

    private companion object {
        const val MAX_RETRIES = 2
    }
}

/**
 * Le départ différé après une modification. Il ne synchronise pas lui-même : une
 * nouvelle modification le remplace, et remplacer une synchro en cours la
 * couperait en plein envoi.
 */
class SyncPushWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        (applicationContext as? TaskNorrisApplication)?.sync?.scheduler?.syncNow()
        return Result.success()
    }
}
