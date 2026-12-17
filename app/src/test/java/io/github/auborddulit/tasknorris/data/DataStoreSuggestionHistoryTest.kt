package io.github.auborddulit.tasknorris.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.auborddulit.tasknorris.domain.SyncMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreSuggestionHistoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.history() = DataStoreSuggestionHistory(
        PreferenceDataStoreFactory.create(scope = backgroundScope) {
            folder.newFile("suggestions.preferences_pb").also { it.delete() }
        },
    )

    @Test
    fun keepsTextsPerListMostRecentFirst() = runTest(UnconfinedTestDispatcher()) {
        val history = history()
        history.record(1, listOf("Lait"))
        history.record(1, listOf("Pain", "lait"))
        history.record(2, listOf("Stylos"))

        assertEquals(mapOf(1L to listOf("lait", "Pain"), 2L to listOf("Stylos")), history.histories.first())
    }

    @Test
    fun multiLineTextIsStoredOnOneLine() = runTest(UnconfinedTestDispatcher()) {
        val history = history()
        history.record(1, listOf("Vis\nde 4 mm"))
        assertEquals(listOf("Vis de 4 mm"), history.histories.first()[1])
    }

    @Test
    fun forgetsVanishedLists() = runTest(UnconfinedTestDispatcher()) {
        val history = history()
        history.record(1, listOf("Lait"))
        history.record(2, listOf("Stylos"))

        history.forgetListsExcept(setOf(2))

        assertEquals(mapOf(2L to listOf("Stylos")), history.histories.first())
    }

    @Test
    fun forgettingListsOfOneModeLeavesTheOtherModeAlone() = runTest(UnconfinedTestDispatcher()) {
        val history = history()
        val builtIn = SyncMode.FIRST_BUILT_IN_LIST_ID
        history.record(1, listOf("Lait"))
        history.record(builtIn, listOf("Stylos"))
        history.record(builtIn + 1, listOf("Vis"))

        history.forgetListsExcept(setOf(builtIn), SyncMode.BuiltIn.listIds)

        assertEquals(mapOf(1L to listOf("Lait"), builtIn to listOf("Stylos")), history.histories.first())
    }
}
