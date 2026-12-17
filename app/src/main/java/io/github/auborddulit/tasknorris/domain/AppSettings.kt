package io.github.auborddulit.tasknorris.domain

import kotlinx.coroutines.flow.Flow

/** Réglages gardés sur le téléphone (DataStore). Rien ne part vers Agendula ni vers le serveur. */
interface AppSettings {
    /** Dernière liste ouverte, rouverte au lancement. */
    val lastListId: Flow<Long?>

    /** Listes dont le serveur a refusé une écriture : affichées sans case à cocher ni champ d'ajout. */
    val readOnlyListIds: Flow<Set<Long>>

    /** Mode des éléments cochés, pour les listes qui ne sont pas au mode par défaut. */
    val checkedModes: Flow<Map<Long, CheckedMode>>

    /** Listes affichées en onglets et leur ordre, choisis dans les réglages. */
    val tabPreferences: Flow<TabPreferences>

    /** Ajout, hauteur des lignes, thème, suggestions. */
    val display: Flow<DisplayPreferences>

    /** Par où passent les listes. Nul : rien n'est encore choisi, l'appli pose la question. */
    val syncMode: Flow<SyncMode?>

    /** Fréquence de la synchro intégrée en arrière-plan, en minutes ; 0 : seulement à la main. */
    val syncIntervalMinutes: Flow<Int>

    suspend fun setSyncMode(mode: SyncMode)

    suspend fun setSyncIntervalMinutes(minutes: Int)

    suspend fun setLastListId(listId: Long)

    suspend fun setTabOrder(order: List<Long>)

    suspend fun setListShown(listId: Long, shown: Boolean)

    suspend fun updateDisplay(transform: (DisplayPreferences) -> DisplayPreferences)

    suspend fun setCheckedMode(listId: Long, mode: CheckedMode)

    suspend fun markReadOnly(listId: Long)

    /**
     * Efface les réglages des listes disparues : celles de [within] qui ne sont
     * pas dans [listIds]. [within] limite l'effacement aux listes du mode en
     * cours, pour garder les réglages de l'autre mode.
     */
    suspend fun forgetListsExcept(listIds: Set<Long>, within: LongRange = SyncMode.ALL_LIST_IDS)
}
