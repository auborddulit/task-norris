package io.github.auborddulit.tasknorris.fakes

import io.github.auborddulit.tasknorris.domain.AppSettings
import io.github.auborddulit.tasknorris.domain.CheckedMode
import io.github.auborddulit.tasknorris.domain.DisplayPreferences
import io.github.auborddulit.tasknorris.domain.SyncIntervals
import io.github.auborddulit.tasknorris.domain.SyncMode
import io.github.auborddulit.tasknorris.domain.TabPreferences
import kotlinx.coroutines.flow.MutableStateFlow

/** Réglages en mémoire. [mode] : Agendula par défaut, comme une installation d'avant la synchro intégrée. */
class FakeAppSettings(mode: SyncMode? = SyncMode.Agendula) : AppSettings {
    override val syncMode = MutableStateFlow(mode)
    override val syncIntervalMinutes = MutableStateFlow(SyncIntervals.DEFAULT_MINUTES)

    override suspend fun setSyncMode(mode: SyncMode) {
        syncMode.value = mode
    }

    override suspend fun setSyncIntervalMinutes(minutes: Int) {
        syncIntervalMinutes.value = minutes
    }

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

    override suspend fun forgetListsExcept(listIds: Set<Long>, within: LongRange) {
        fun keep(id: Long) = id in listIds || id !in within
        readOnlyListIds.value = readOnlyListIds.value.filter(::keep).toSet()
        checkedModes.value = checkedModes.value.filterKeys(::keep)
        tabPreferences.value = TabPreferences(
            order = tabPreferences.value.order.filter(::keep),
            choices = tabPreferences.value.choices.filterKeys(::keep),
        )
        lastListId.value?.let { if (!keep(it)) lastListId.value = null }
    }
}
