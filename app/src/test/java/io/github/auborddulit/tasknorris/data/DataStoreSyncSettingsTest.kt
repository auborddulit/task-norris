package io.github.auborddulit.tasknorris.data

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.auborddulit.tasknorris.domain.CheckedMode
import io.github.auborddulit.tasknorris.domain.SyncIntervals
import io.github.auborddulit.tasknorris.domain.SyncMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Le mode de synchro, la fréquence, et ce que devient une installation d'avant les deux modes. */
@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreSyncSettingsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { folder.newFile("settings.preferences_pb").also { it.delete() } }

    private fun TestScope.store(vararg migrations: DataMigration<Preferences>) =
        PreferenceDataStoreFactory.create(migrations = migrations.toList(), scope = backgroundScope) { file }

    private fun migration(installedBefore: Boolean, calls: MutableList<Unit> = mutableListOf()) =
        DataStoreAppSettings.SyncModeMigration { calls += Unit; installedBefore }

    // --- Mode et fréquence ---

    @Test
    fun noModeUntilOneIsChosen() = runTest(UnconfinedTestDispatcher()) {
        val settings = DataStoreAppSettings(store())
        assertNull(settings.syncMode.first())
        assertEquals(SyncIntervals.DEFAULT_MINUTES, settings.syncIntervalMinutes.first())
    }

    @Test
    fun remembersTheModeAndTheInterval() = runTest(UnconfinedTestDispatcher()) {
        val settings = DataStoreAppSettings(store())
        settings.setSyncMode(SyncMode.BuiltIn)
        settings.setSyncIntervalMinutes(60)
        assertEquals(SyncMode.BuiltIn, settings.syncMode.first())
        assertEquals(60, settings.syncIntervalMinutes.first())

        settings.setSyncMode(SyncMode.Agendula)
        settings.setSyncIntervalMinutes(SyncIntervals.MANUAL)
        assertEquals(SyncMode.Agendula, settings.syncMode.first())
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

    @Test
    fun anUnknownStoredModeIsNoMode() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.edit { it[stringPreferencesKey("sync_mode")] = "Pigeon" }
        assertNull(DataStoreAppSettings(store).syncMode.first())
    }

    // --- Les réglages par liste ne passent pas d'un mode à l'autre ---

    @Test
    fun forgettingListsOfOneModeLeavesTheOtherModeAlone() = runTest(UnconfinedTestDispatcher()) {
        val settings = DataStoreAppSettings(store())
        val builtIn = SyncMode.FIRST_BUILT_IN_LIST_ID
        settings.setCheckedMode(7, CheckedMode.Hide)
        settings.setCheckedMode(8, CheckedMode.Hide)
        settings.setCheckedMode(builtIn, CheckedMode.Hide)
        settings.setCheckedMode(builtIn + 1, CheckedMode.Hide)
        settings.setListShown(7, false)
        settings.setListShown(builtIn + 1, false)
        settings.setTabOrder(listOf(8, builtIn + 1, 7, builtIn))
        settings.markReadOnly(8)
        settings.setLastListId(8)

        // En synchro intégrée, il ne reste que la première liste.
        settings.forgetListsExcept(setOf(builtIn), SyncMode.BuiltIn.listIds)

        assertEquals(setOf(7L, 8L, builtIn), settings.checkedModes.first().keys)
        assertEquals(setOf(7L), settings.tabPreferences.first().choices.keys)
        assertEquals(listOf(8L, 7L, builtIn), settings.tabPreferences.first().order)
        assertEquals(setOf(8L), settings.readOnlyListIds.first())
        assertEquals("la dernière liste ouverte chez Agendula est gardée", 8L, settings.lastListId.first())

        // Chez Agendula, la liste 8 a disparu.
        settings.forgetListsExcept(setOf(7), SyncMode.Agendula.listIds)

        assertEquals(setOf(7L, builtIn), settings.checkedModes.first().keys)
        assertEquals(listOf(7L, builtIn), settings.tabPreferences.first().order)
        assertEquals(emptySet<Long>(), settings.readOnlyListIds.first())
        assertNull(settings.lastListId.first())
    }

    // --- Mise à jour depuis une version d'avant les deux modes ---

    @Test
    fun anInstallThatAlreadyHasSettingsStaysOnAgendula() = runTest(UnconfinedTestDispatcher()) {
        store().edit { it[longPreferencesKey("last_list_id")] = 8 }

        // Même si Android ne dit pas que l'appli a été mise à jour.
        val settings = DataStoreAppSettings(testStoreAfterRestart(migration(installedBefore = false)))

        assertEquals(SyncMode.Agendula, settings.syncMode.first())
        assertEquals(8L, settings.lastListId.first())
    }

    @Test
    fun anUpdatedInstallWithoutAnySettingStaysOnAgendula() = runTest(UnconfinedTestDispatcher()) {
        val settings = DataStoreAppSettings(store(migration(installedBefore = true)))
        assertEquals(SyncMode.Agendula, settings.syncMode.first())
    }

    @Test
    fun aFreshInstallHasToChoose() = runTest(UnconfinedTestDispatcher()) {
        val settings = DataStoreAppSettings(store(migration(installedBefore = false)))
        assertNull(settings.syncMode.first())
    }

    @Test
    fun theDecisionIsTakenOnlyOnce() = runTest(UnconfinedTestDispatcher()) {
        // Première ouverture après une installation neuve : rien n'est choisi…
        val first = store(migration(installedBefore = false))
        assertNull(DataStoreAppSettings(first).syncMode.first())
        first.edit { it[longPreferencesKey("last_list_id")] = 8 }

        // … et l'ouverture suivante ne décide pas à la place de l'utilisateur,
        // même après une mise à jour.
        val calls = mutableListOf<Unit>()
        val settings = DataStoreAppSettings(testStoreAfterRestart(migration(installedBefore = true, calls)))

        assertNull(settings.syncMode.first())
        assertEquals(0, calls.size)
    }

    @Test
    fun aChosenModeIsNeverReplaced() = runTest(UnconfinedTestDispatcher()) {
        store().edit { it[stringPreferencesKey("sync_mode")] = SyncMode.BuiltIn.name }

        val settings = DataStoreAppSettings(testStoreAfterRestart(migration(installedBefore = true)))

        assertEquals(SyncMode.BuiltIn, settings.syncMode.first())
    }

    /**
     * Un second DataStore sur le même fichier, comme après un redémarrage de
     * l'appli. DataStore refuse deux instances actives sur un fichier : le
     * fichier est donc copié.
     */
    private fun TestScope.testStoreAfterRestart(vararg migrations: DataMigration<Preferences>) =
        PreferenceDataStoreFactory.create(migrations = migrations.toList(), scope = backgroundScope) {
            folder.newFile("restart-${System.nanoTime()}.preferences_pb").also { copy ->
                file.copyTo(copy, overwrite = true)
            }
        }
}
