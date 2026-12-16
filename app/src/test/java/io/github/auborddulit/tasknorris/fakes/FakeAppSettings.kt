package io.github.auborddulit.tasknorris.fakes

import io.github.auborddulit.tasknorris.domain.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow

/** Réglages en mémoire. */
class FakeAppSettings : AppSettings {
    override val lastListId = MutableStateFlow<Long?>(null)
    override val readOnlyListIds = MutableStateFlow<Set<Long>>(emptySet())

    override suspend fun setLastListId(listId: Long) {
        lastListId.value = listId
    }

    override suspend fun markReadOnly(listId: Long) {
        readOnlyListIds.value = readOnlyListIds.value + listId
    }

    override suspend fun forgetListsExcept(listIds: Set<Long>) {
        readOnlyListIds.value = readOnlyListIds.value.intersect(listIds)
        if (lastListId.value !in listIds) lastListId.value = null
    }
}
