package io.github.auborddulit.tasknorris.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import io.github.auborddulit.tasknorris.domain.SyncIntervals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** La fréquence de la synchro. */
@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreSyncSettingsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { folder.newFile("settings.preferences_pb").also { it.delete() } }

    private fun TestScope.store() = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }

    @Test
    fun remembersTheInterval() = runTest(UnconfinedTestDispatcher()) {
        val settings = DataStoreAppSettings(store())
        assertEquals(SyncIntervals.DEFAULT_MINUTES, settings.syncIntervalMinutes.first())

        settings.setSyncIntervalMinutes(SyncIntervals.MANUAL)

        assertEquals(SyncIntervals.MANUAL, settings.syncIntervalMinutes.first())
    }

    @Test
    fun anUnknownIntervalFallsBackToTheDefault() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        val settings = DataStoreAppSettings(store)
        settings.setSyncIntervalMinutes(7)
        assertEquals(SyncIntervals.DEFAULT_MINUTES, settings.syncIntervalMinutes.first())

        store.edit { it[intPreferencesKey("sync_interval_minutes")] = 3 }
        assertEquals(SyncIntervals.DEFAULT_MINUTES, settings.syncIntervalMinutes.first())
    }
}
