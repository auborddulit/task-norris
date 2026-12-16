package io.github.auborddulit.tasknorris.fakes

import io.github.auborddulit.tasknorris.domain.AppSettings
import io.github.auborddulit.tasknorris.domain.CheckedMode
import kotlinx.coroutines.flow.MutableStateFlow

/** Réglages en mémoire. */
class FakeAppSettings : AppSettings {
    override val lastListId = MutableStateFlow<Long?>(null)
    override val readOnlyListIds = MutableStateFlow<Set<Long>>(emptySet())
    override val checkedModes = MutableStateFlow<Map<Long, CheckedMode>>(emptyMap())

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
        if (lastListId.value !in listIds) lastListId.value = null
    }
}
