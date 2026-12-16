package io.github.auborddulit.tasknorris.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.auborddulit.tasknorris.domain.AddMode
import io.github.auborddulit.tasknorris.domain.CheckedMode
import io.github.auborddulit.tasknorris.domain.DisplayPreferences
import io.github.auborddulit.tasknorris.domain.RowDensity
import io.github.auborddulit.tasknorris.domain.TabPreferences
import io.github.auborddulit.tasknorris.domain.ThemeMode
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

@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreAppSettingsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.settings() = DataStoreAppSettings(
        PreferenceDataStoreFactory.create(scope = backgroundScope) {
            folder.newFile("settings.preferences_pb").also { it.delete() }
        },
    )

    @Test
    fun startsEmpty() = runTest(UnconfinedTestDispatcher()) {
        val settings = settings()
        assertNull(settings.lastListId.first())
        assertEquals(emptySet<Long>(), settings.readOnlyListIds.first())
    }

    @Test
    fun remembersLastListAndReadOnlyLists() = runTest(UnconfinedTestDispatcher()) {
        val settings = settings()
        settings.setLastListId(8)
        settings.markReadOnly(3)
        settings.markReadOnly(5)
        settings.markReadOnly(3)

        assertEquals(8L, settings.lastListId.first())
        assertEquals(setOf(3L, 5L), settings.readOnlyListIds.first())
    }

    @Test
    fun forgetsVanishedLists() = runTest(UnconfinedTestDispatcher()) {
        val settings = settings()
        settings.setLastListId(8)
        settings.markReadOnly(3)
        settings.markReadOnly(5)

        settings.forgetListsExcept(setOf(5, 7))

        assertNull(settings.lastListId.first())
        assertEquals(setOf(5L), settings.readOnlyListIds.first())
    }

    @Test
    fun keepsSettingsOfListsStillThere() = runTest(UnconfinedTestDispatcher()) {
        val settings = settings()
        settings.setLastListId(7)
        settings.markReadOnly(5)

        settings.forgetListsExcept(setOf(5, 7))

        assertEquals(7L, settings.lastListId.first())
        assertEquals(setOf(5L), settings.readOnlyListIds.first())
    }

    @Test
    fun remembersCheckedModesAndDropsTheDefault() = runTest(UnconfinedTestDispatcher()) {
        val settings = settings()
        assertEquals(emptyMap<Long, CheckedMode>(), settings.checkedModes.first())

        settings.setCheckedMode(1, CheckedMode.Hide)
        settings.setCheckedMode(2, CheckedMode.Delete)
        settings.setCheckedMode(1, CheckedMode.Delete)
        assertEquals(mapOf(1L to CheckedMode.Delete, 2L to CheckedMode.Delete), settings.checkedModes.first())

        settings.setCheckedMode(2, CheckedMode.StrikeAtBottom)
        assertEquals(mapOf(1L to CheckedMode.Delete), settings.checkedModes.first())
    }

    @Test
    fun forgetsCheckedModesOfVanishedLists() = runTest(UnconfinedTestDispatcher()) {
        val settings = settings()
        settings.setCheckedMode(1, CheckedMode.Hide)
        settings.setCheckedMode(2, CheckedMode.Delete)

        settings.forgetListsExcept(setOf(2))

        assertEquals(mapOf(2L to CheckedMode.Delete), settings.checkedModes.first())
    }

    @Test
    fun remembersTabChoicesAndOrder() = runTest(UnconfinedTestDispatcher()) {
        val settings = settings()
        assertEquals(TabPreferences(), settings.tabPreferences.first())

        settings.setTabOrder(listOf(3, 1, 2))
        settings.setListShown(2, false)
        settings.setListShown(4, true)
        settings.setListShown(2, true)

        assertEquals(
            TabPreferences(order = listOf(3, 1, 2), choices = mapOf(2L to true, 4L to true)),
            settings.tabPreferences.first(),
        )
    }

    @Test
    fun forgetsTabChoicesOfVanishedLists() = runTest(UnconfinedTestDispatcher()) {
        val settings = settings()
        settings.setTabOrder(listOf(3, 1, 2))
        settings.setListShown(3, false)

        settings.forgetListsExcept(setOf(1, 2))

        assertEquals(TabPreferences(order = listOf(1, 2)), settings.tabPreferences.first())
    }

    @Test
    fun remembersDisplayPreferences() = runTest(UnconfinedTestDispatcher()) {
        val settings = settings()
        assertEquals(DisplayPreferences(), settings.display.first())

        settings.updateDisplay { it.copy(addMode = AddMode.Button, theme = ThemeMode.Dark) }
        settings.updateDisplay { it.copy(rowDensity = RowDensity.Compact, suggestionsEnabled = false) }

        assertEquals(
            DisplayPreferences(AddMode.Button, RowDensity.Compact, ThemeMode.Dark, suggestionsEnabled = false),
            settings.display.first(),
        )
    }
}
