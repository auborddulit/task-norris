package io.github.auborddulit.tasknorris.data.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/** La synchro en arrière-plan : seulement avec du réseau, et jamais en double. */
@RunWith(AndroidJUnit4::class)
class WorkManagerSyncSchedulerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var workManager: WorkManager
    private lateinit var scheduler: WorkManagerSyncScheduler

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        workManager = WorkManager.getInstance(context)
        scheduler = WorkManagerSyncScheduler(context)
    }

    private fun works(name: String): List<WorkInfo> = workManager.getWorkInfosForUniqueWork(name).get()

    private fun waiting(name: String) = works(name).filter { !it.state.isFinished }

    @Test
    fun syncNowWaitsForTheNetwork() {
        scheduler.syncNow()

        val work = waiting("caldav-sync").single()
        assertEquals(WorkInfo.State.ENQUEUED, work.state)
        assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)
    }

    @Test
    fun aChangeIsSentAfterAShortWaitAndLaterChangesDoNotPileUp() {
        scheduler.pushSoon()
        scheduler.pushSoon()
        scheduler.pushSoon()

        val work = waiting("caldav-sync-push").single()
        assertEquals(TimeUnit.SECONDS.toMillis(30), work.initialDelayMillis)
    }

    @Test
    fun theBackgroundSyncRunsAtTheChosenFrequencyWithNetworkOnly() {
        scheduler.setPeriodic(240)

        val work = waiting("caldav-sync-periodic").single()
        assertEquals(TimeUnit.MINUTES.toMillis(240), work.periodicityInfo!!.repeatIntervalMillis)
        assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)

        // Rouvrir l'appli ne remet pas le compteur à zéro…
        scheduler.setPeriodic(240)
        assertEquals(work.id, waiting("caldav-sync-periodic").single().id)

        // … mais changer la fréquence s'applique.
        scheduler.setPeriodic(15, intervalChanged = true)
        assertEquals(TimeUnit.MINUTES.toMillis(15), waiting("caldav-sync-periodic").single().periodicityInfo!!.repeatIntervalMillis)
    }

    @Test
    fun neverMeansNoBackgroundSync() {
        scheduler.setPeriodic(240)
        scheduler.setPeriodic(0)
        assertTrue(waiting("caldav-sync-periodic").isEmpty())
    }

    @Test
    fun stoppingCancelsEverything() {
        scheduler.syncNow()
        scheduler.pushSoon()
        scheduler.setPeriodic(60)

        scheduler.cancelAll()

        listOf("caldav-sync", "caldav-sync-push", "caldav-sync-periodic").forEach { name ->
            assertTrue(name, waiting(name).isEmpty())
        }
    }
}
