package io.github.auborddulit.tasknorris.data

import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import io.github.auborddulit.tasknorris.domain.AisleSettings
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.auborddulit.tasknorris.domain.AddMode
import io.github.auborddulit.tasknorris.domain.CheckedMode
import io.github.auborddulit.tasknorris.domain.DisplayPreferences
import io.github.auborddulit.tasknorris.domain.RowDensity
import io.github.auborddulit.tasknorris.domain.TabPreferences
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

    private val file by lazy { folder.newFile("settings.preferences_pb").also { it.delete() } }

    private fun TestScope.settings() = DataStoreAppSettings(
        PreferenceDataStoreFactory.create(scope = backgroundScope) { file },
    )

    @Test
    fun startsEmpty() = runTest(UnconfinedTestDispatcher()) {
        val settings = settings()
        assertNull(settings.lastListId.first())
        assertEquals(emptyMap<Long, CheckedMode>(), settings.checkedModes.first())
    }

    @Test
    fun forgetsTheLastListOnceItVanished() = runTest(UnconfinedTestDispatcher()) {
        val settings = settings()
        settings.setLastListId(8)

        settings.forgetListsExcept(setOf(5, 7))

        assertNull(settings.lastListId.first())
    }

    @Test
    fun keepsTheLastListStillThere() = runTest(UnconfinedTestDispatcher()) {
        val settings = settings()
        settings.setLastListId(7)

        settings.forgetListsExcept(setOf(5, 7))

        assertEquals(7L, settings.lastListId.first())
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

        settings.updateDisplay { it.copy(addMode = AddMode.Button, theme = "sombre", accent = "grenat") }
        settings.updateDisplay { it.copy(rowDensity = RowDensity.Compact, suggestionsEnabled = false) }

        assertEquals(
            DisplayPreferences(AddMode.Button, RowDensity.Compact, theme = "sombre", accent = "grenat", suggestionsEnabled = false),
            settings.display.first(),
        )
    }

    @Test
    fun oldThemeValuesAreRewrittenWithTheKitKeys() = runTest(UnconfinedTestDispatcher()) {
        // Réglage laissé par la version 0.1.0 : thème « Sombre », pas d'accent.
        val before = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        before.edit { it[stringPreferencesKey("theme")] = "Dark" }
        val migrated = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            migrations = listOf(DataStoreAppSettings.LegacyThemeMigration),
        ) { folder.root.resolve("settings2.preferences_pb").also { file.copyTo(it) } }

        assertEquals("sombre", migrated.data.first()[stringPreferencesKey("theme")])
        val display = DataStoreAppSettings(migrated).display.first()
        assertEquals("sombre", display.theme)
        assertEquals("systeme", display.accent)
    }

    @Test
    fun remembersWhichListsAreSortedByAisleAndTheOrder() = runTest(UnconfinedTestDispatcher()) {
        val settings = settings()
        assertEquals(AisleSettings(), settings.aisles.first())

        settings.setAisleSorting(1, true)
        settings.setAisleSorting(2, true)
        settings.setAisleSorting(1, false)
        settings.setAisleOrder(2, listOf(Aisle.DAIRY, Aisle.PRODUCE))

        assertEquals(
            AisleSettings(sortedLists = setOf(2), orders = mapOf(2L to listOf(Aisle.DAIRY, Aisle.PRODUCE))),
            settings.aisles.first(),
        )

        settings.forgetListsExcept(setOf(1))

        assertEquals(AisleSettings(), settings.aisles.first())
    }

    @Test
    fun remembersTheLastAisleOfAnArticlePerList() = runTest(UnconfinedTestDispatcher()) {
        val settings = settings()

        settings.rememberAisle(1, "cidre", Aisle.DRINKS)
        settings.rememberAisle(1, "cidre", Aisle.SWEET)
        settings.rememberAisle(1, "huile d olive", Aisle.SAVOURY)
        settings.rememberAisle(2, "cidre", Aisle.OTHER)
        settings.rememberAisle(2, "", Aisle.OTHER)

        assertEquals(
            mapOf(1L to mapOf("cidre" to Aisle.SWEET, "huile d olive" to Aisle.SAVOURY), 2L to mapOf("cidre" to Aisle.OTHER)),
            settings.aisles.first().memory,
        )

        settings.forgetListsExcept(setOf(2))

        assertEquals(mapOf(2L to mapOf("cidre" to Aisle.OTHER)), settings.aisles.first().memory)
    }
}
