package io.github.auborddulit.tasknorris.domain

import kotlinx.coroutines.flow.Flow

/**
 * Historique des textes saisis, liste par liste, gardé sur le téléphone. Il
 * permet de proposer des éléments qui ont été supprimés depuis.
 */
interface SuggestionHistory {
    /** Pour chaque liste, ses textes du plus récent au plus ancien. */
    val histories: Flow<Map<Long, List<String>>>

    /** Ajoute des textes en tête de l'historique d'une liste (voir [recordInHistory]). */
    suspend fun record(listId: Long, titles: List<String>)

    /** Efface l'historique des listes disparues : celles de [within] qui ne sont pas dans [listIds]. */
    suspend fun forgetListsExcept(listIds: Set<Long>, within: LongRange = SyncMode.ALL_LIST_IDS)
}
