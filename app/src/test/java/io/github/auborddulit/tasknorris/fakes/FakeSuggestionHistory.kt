package io.github.auborddulit.tasknorris.fakes

import io.github.auborddulit.tasknorris.domain.SuggestionHistory
import io.github.auborddulit.tasknorris.domain.recordInHistory
import kotlinx.coroutines.flow.MutableStateFlow

/** Historique des suggestions en mémoire. */
class FakeSuggestionHistory : SuggestionHistory {
    override val histories = MutableStateFlow<Map<Long, List<String>>>(emptyMap())

    override suspend fun record(listId: Long, titles: List<String>) {
        val history = titles.fold(histories.value[listId].orEmpty()) { acc, title -> recordInHistory(acc, title) }
        histories.value = histories.value + (listId to history)
    }

    override suspend fun forgetListsExcept(listIds: Set<Long>, within: LongRange) {
        histories.value = histories.value.filterKeys { it in listIds || it !in within }
    }
}
