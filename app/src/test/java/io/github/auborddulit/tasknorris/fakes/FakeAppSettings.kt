package io.github.auborddulit.tasknorris.fakes

import io.github.auborddulit.tasknorris.domain.AisleSettings
import io.github.auborddulit.tasknorris.domain.AppSettings
import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import io.github.auborddulit.tasknorris.domain.CheckedMode
import io.github.auborddulit.tasknorris.domain.DisplayPreferences
import io.github.auborddulit.tasknorris.domain.SyncIntervals
import io.github.auborddulit.tasknorris.domain.TabPreferences
import kotlinx.coroutines.flow.MutableStateFlow

/** Réglages en mémoire. */
class FakeAppSettings : AppSettings {
    override val syncIntervalMinutes = MutableStateFlow(SyncIntervals.DEFAULT_MINUTES)

    override suspend fun setSyncIntervalMinutes(minutes: Int) {
        syncIntervalMinutes.value = minutes
    }

    override val lastListId = MutableStateFlow<Long?>(null)
    override val checkedModes = MutableStateFlow<Map<Long, CheckedMode>>(emptyMap())
    override val tabPreferences = MutableStateFlow(TabPreferences())
    override val display = MutableStateFlow(DisplayPreferences())

    override val aisles = MutableStateFlow(AisleSettings())

    override suspend fun setAisleSorting(listId: Long, sorted: Boolean) {
        val ids = aisles.value.sortedLists
        aisles.value = aisles.value.copy(sortedLists = if (sorted) ids + listId else ids - listId)
    }

    override suspend fun setAisleOrder(listId: Long, order: List<Aisle>) {
        aisles.value = aisles.value.copy(orders = aisles.value.orders + (listId to order))
    }

    override suspend fun rememberAisle(listId: Long, key: String, aisle: Aisle) {
        val list = aisles.value.memory[listId].orEmpty() + (key to aisle)
        aisles.value = aisles.value.copy(memory = aisles.value.memory + (listId to list))
    }

    override suspend fun setTabOrder(order: List<Long>) {
        tabPreferences.value = tabPreferences.value.copy(order = order)
    }

    override suspend fun setListShown(listId: Long, shown: Boolean) {
        tabPreferences.value = tabPreferences.value.copy(choices = tabPreferences.value.choices + (listId to shown))
    }

    override suspend fun updateDisplay(transform: (DisplayPreferences) -> DisplayPreferences) {
        display.value = transform(display.value)
    }

    override suspend fun setLastListId(listId: Long) {
        lastListId.value = listId
    }

    override suspend fun setCheckedMode(listId: Long, mode: CheckedMode) {
        checkedModes.value = if (mode == CheckedMode.DEFAULT) {
            checkedModes.value - listId
        } else {
            checkedModes.value + (listId to mode)
        }
    }

    override suspend fun forgetListsExcept(listIds: Set<Long>) {
        fun keep(id: Long) = id in listIds
        checkedModes.value = checkedModes.value.filterKeys(::keep)
        tabPreferences.value = TabPreferences(
            order = tabPreferences.value.order.filter(::keep),
            choices = tabPreferences.value.choices.filterKeys(::keep),
        )
        lastListId.value?.let { if (!keep(it)) lastListId.value = null }
        aisles.value = AisleSettings(
            sortedLists = aisles.value.sortedLists.filter(::keep).toSet(),
            orders = aisles.value.orders.filterKeys(::keep),
            memory = aisles.value.memory.filterKeys(::keep),
        )
    }
}
