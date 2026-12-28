package io.github.auborddulit.tasknorris.domain

import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import kotlinx.coroutines.flow.Flow

/** Réglages gardés sur le téléphone (DataStore). Rien ne part vers le serveur. */
interface AppSettings {
    /** Dernière liste ouverte, rouverte au lancement. */
    val lastListId: Flow<Long?>

    /** Mode des éléments cochés, pour les listes qui ne sont pas au mode par défaut. */
    val checkedModes: Flow<Map<Long, CheckedMode>>

    /** Listes affichées en onglets et leur ordre, choisis dans les réglages. */
    val tabPreferences: Flow<TabPreferences>

    /** Ajout, hauteur des lignes, thème, suggestions. */
    val display: Flow<DisplayPreferences>

    /** Fréquence de la synchro en arrière-plan, en minutes ; 0 : seulement à la main. */
    val syncIntervalMinutes: Flow<Int>

    suspend fun setSyncIntervalMinutes(minutes: Int)

    /** Le rangement par rayon, liste par liste. */
    val aisles: Flow<AisleSettings>

    suspend fun setAisleSorting(listId: Long, sorted: Boolean)

    suspend fun setAisleOrder(listId: Long, order: List<Aisle>)

    /** Retient le rayon d'un article ([key], voir `itemKey`) dans une liste. */
    suspend fun rememberAisle(listId: Long, key: String, aisle: Aisle)

    suspend fun setLastListId(listId: Long)

    suspend fun setTabOrder(order: List<Long>)

    suspend fun setListShown(listId: Long, shown: Boolean)

    suspend fun updateDisplay(transform: (DisplayPreferences) -> DisplayPreferences)

    suspend fun setCheckedMode(listId: Long, mode: CheckedMode)

    /** Efface les réglages des listes disparues : celles qui ne sont pas dans [listIds]. */
    suspend fun forgetListsExcept(listIds: Set<Long>)
}

/**
 * [sortedLists] : les listes rangées par rayon. [orders] : l'ordre des rayons
 * de chaque liste, s'il a été changé ; [memory] : par liste, le dernier rayon
 * choisi pour un article, ici ou sur un autre appareil.
 */
data class AisleSettings(
    val sortedLists: Set<Long> = emptySet(),
    val orders: Map<Long, List<Aisle>> = emptyMap(),
    val memory: Map<Long, Map<String, Aisle>> = emptyMap(),
)
