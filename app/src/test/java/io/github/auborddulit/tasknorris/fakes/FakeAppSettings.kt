package io.github.auborddulit.tasknorris.fakes

import io.github.auborddulit.tasknorris.domain.AppSettings
import io.github.auborddulit.tasknorris.domain.CheckedMode
import io.github.auborddulit.tasknorris.domain.DisplayPreferences
import io.github.auborddulit.tasknorris.domain.TabPreferences
import kotlinx.coroutines.flow.MutableStateFlow

/** Réglages en mémoire. */
class FakeAppSettings : AppSettings {
    override val lastListId = MutableStateFlow<Long?>(null)
    override val readOnlyListIds = MutableStateFlow<Set<Long>>(emptySet())
    override val checkedModes = MutableStateFlow<Map<Long, CheckedMode>>(emptyMap())
    override val tabPreferences = MutableStateFlow(TabPreferences())
    override val display = MutableStateFlow(DisplayPreferences())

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

    override suspend fun markReadOnly(listId: Long) {
        readOnlyListIds.value = readOnlyListIds.value + listId
    }

    override suspend fun forgetListsExcept(listIds: Set<Long>) {
        readOnlyListIds.value = readOnlyListIds.value.intersect(listIds)
        checkedModes.value = checkedModes.value.filterKeys { it in listIds }
        tabPreferences.value = TabPreferences(
            order = tabPreferences.value.order.filter { it in listIds },
            choices = tabPreferences.value.choices.filterKeys { it in listIds },
        )
        if (lastListId.value !in listIds) lastListId.value = null
    }
}
