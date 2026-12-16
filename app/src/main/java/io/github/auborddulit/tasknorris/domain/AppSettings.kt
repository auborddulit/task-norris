package io.github.auborddulit.tasknorris.domain

import kotlinx.coroutines.flow.Flow

/** Réglages gardés sur le téléphone (DataStore). Rien ne part vers Agendula ni Nextcloud. */
interface AppSettings {
    /** Dernière liste ouverte, rouverte au lancement. */
    val lastListId: Flow<Long?>

    /** Listes dont le serveur a refusé une écriture : affichées sans case à cocher ni champ d'ajout. */
    val readOnlyListIds: Flow<Set<Long>>

    /** Mode des éléments cochés, pour les listes qui ne sont pas au mode par défaut. */
    val checkedModes: Flow<Map<Long, CheckedMode>>

    suspend fun setLastListId(listId: Long)

    suspend fun setCheckedMode(listId: Long, mode: CheckedMode)

    suspend fun markReadOnly(listId: Long)

    /** Efface les réglages des listes qui ont disparu d'Agendula. */
    suspend fun forgetListsExcept(listIds: Set<Long>)
}
