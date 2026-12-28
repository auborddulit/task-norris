package io.github.auborddulit.tasknorris.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import io.github.auborddulit.tasknorris.domain.AisleSettings
import io.github.auborddulit.tasknorris.domain.AppSettings
import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import io.github.auborddulit.tasknorris.domain.CheckedMode
import io.github.auborddulit.tasknorris.domain.DisplayPreferences
import io.github.auborddulit.tasknorris.domain.SyncIntervals
import androidx.datastore.preferences.core.intPreferencesKey
import io.github.auborddulit.tasknorris.domain.TabPreferences
import io.github.auborddulit.tasknorris.domain.APPEARANCE_SYSTEM
import io.github.auborddulit.tasknorris.domain.isLegacyThemeKey
import io.github.auborddulit.tasknorris.domain.migrateThemeKey
import androidx.datastore.core.DataMigration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Réglages de l'appli dans Jetpack DataStore (fichier `datastore/settings.preferences_pb`). */
class DataStoreAppSettings(private val dataStore: DataStore<Preferences>) : AppSettings {

    override val lastListId: Flow<Long?> =
        dataStore.data.map { it[LAST_LIST_ID] }.distinctUntilChanged()

    override val checkedModes: Flow<Map<Long, CheckedMode>> =
        dataStore.data.map { prefs -> prefs[CHECKED_MODES].toModes() }.distinctUntilChanged()

    override val tabPreferences: Flow<TabPreferences> = dataStore.data.map { prefs ->
        TabPreferences(order = prefs[TAB_ORDER].toOrder(), choices = prefs[TAB_CHOICES].toChoices())
    }.distinctUntilChanged()

    override val display: Flow<DisplayPreferences> = dataStore.data.map(::readDisplay).distinctUntilChanged()

    override val syncIntervalMinutes: Flow<Int> =
        dataStore.data.map { prefs -> SyncIntervals.sanitize(prefs[SYNC_INTERVAL]) }.distinctUntilChanged()

    override suspend fun setSyncIntervalMinutes(minutes: Int) {
        dataStore.edit { it[SYNC_INTERVAL] = SyncIntervals.sanitize(minutes) }
    }

    override val aisles: Flow<AisleSettings> = dataStore.data.map { prefs ->
        AisleSettings(
            sortedLists = prefs[AISLE_LISTS].toIds(),
            orders = prefs[AISLE_ORDERS].toAisleOrders(),
            memory = prefs[AISLE_MEMORY].toMemory(),
        )
    }.distinctUntilChanged()

    override suspend fun setAisleSorting(listId: Long, sorted: Boolean) {
        dataStore.edit { prefs ->
            val ids = prefs[AISLE_LISTS].toIds()
            val updated = if (sorted) ids + listId else ids - listId
            prefs[AISLE_LISTS] = updated.map(Long::toString).toSet()
        }
    }

    override suspend fun setAisleOrder(listId: Long, order: List<Aisle>) {
        dataStore.edit { prefs ->
            prefs[AISLE_ORDERS] = (prefs[AISLE_ORDERS].toAisleOrders() + (listId to order)).toOrderEntries()
        }
    }

    override suspend fun rememberAisle(listId: Long, key: String, aisle: Aisle) {
        if (key.isEmpty()) return
        dataStore.edit { prefs ->
            val others = prefs[AISLE_MEMORY].orEmpty().filterNot { it.substringBeforeLast('=') == "$listId|$key" }
            prefs[AISLE_MEMORY] = others.toSet() + "$listId|$key=${aisle.name}"
        }
    }

    override suspend fun setTabOrder(order: List<Long>) {
        dataStore.edit { it[TAB_ORDER] = order.joinToString(",") }
    }

    override suspend fun setListShown(listId: Long, shown: Boolean) {
        dataStore.edit { prefs ->
            prefs[TAB_CHOICES] = (prefs[TAB_CHOICES].toChoices() + (listId to shown)).toChoiceEntries()
        }
    }

    override suspend fun updateDisplay(transform: (DisplayPreferences) -> DisplayPreferences) {
        dataStore.edit { prefs ->
            val updated = transform(readDisplay(prefs))
            prefs[ADD_MODE] = updated.addMode.name
            prefs[ROW_DENSITY] = updated.rowDensity.name
            prefs[THEME] = updated.theme
            prefs[ACCENT] = updated.accent
            prefs[SUGGESTIONS] = updated.suggestionsEnabled
        }
    }

    override suspend fun setCheckedMode(listId: Long, mode: CheckedMode) {
        dataStore.edit { prefs ->
            val modes = prefs[CHECKED_MODES].toModes() - listId
            val updated = if (mode == CheckedMode.DEFAULT) modes else modes + (listId to mode)
            prefs[CHECKED_MODES] = updated.toEntries()
        }
    }

    override suspend fun setLastListId(listId: Long) {
        dataStore.edit { it[LAST_LIST_ID] = listId }
    }

    override suspend fun forgetListsExcept(listIds: Set<Long>) {
        fun keep(id: Long) = id in listIds
        dataStore.edit { prefs ->
            val modes = prefs[CHECKED_MODES].toModes()
            if (!modes.keys.all(::keep)) {
                prefs[CHECKED_MODES] = modes.filterKeys(::keep).toEntries()
            }
            prefs[LAST_LIST_ID]?.let { if (!keep(it)) prefs.remove(LAST_LIST_ID) }
            val order = prefs[TAB_ORDER].toOrder()
            if (!order.all(::keep)) prefs[TAB_ORDER] = order.filter(::keep).joinToString(",")
            val sorted = prefs[AISLE_LISTS].toIds()
            if (!sorted.all(::keep)) {
                prefs[AISLE_LISTS] = sorted.filter(::keep).map(Long::toString).toSet()
            }
            val aisleOrders = prefs[AISLE_ORDERS].toAisleOrders()
            if (!aisleOrders.keys.all(::keep)) {
                prefs[AISLE_ORDERS] = aisleOrders.filterKeys(::keep).toOrderEntries()
            }
            val memory = prefs[AISLE_MEMORY].orEmpty()
            val kept = memory.filter { entry -> entry.substringBefore('|').toLongOrNull()?.let(::keep) == true }
            if (kept.size != memory.size) prefs[AISLE_MEMORY] = kept.toSet()
            val choices = prefs[TAB_CHOICES].toChoices()
            if (!choices.keys.all(::keep)) {
                prefs[TAB_CHOICES] = choices.filterKeys(::keep).toChoiceEntries()
            }
        }
    }

    private fun readDisplay(prefs: Preferences): DisplayPreferences {
        val defaults = DisplayPreferences()
        return DisplayPreferences(
            addMode = enumOrDefault(prefs[ADD_MODE], defaults.addMode),
            rowDensity = enumOrDefault(prefs[ROW_DENSITY], defaults.rowDensity),
            // Un thème de Task Norris 0.1 encore là (conversion pas encore faite) est lu converti.
            theme = migrateThemeKey(prefs[THEME]),
            // Un accent absent (Task Norris 0.1 n'en avait pas) donne « Système ».
            accent = prefs[ACCENT] ?: APPEARANCE_SYSTEM,
            suggestionsEnabled = prefs[SUGGESTIONS] ?: defaults.suggestionsEnabled,
        )
    }

    /** Entrées « id=Mode » ; une entrée illisible (version future) est ignorée. */
    private fun Set<String>?.toModes(): Map<Long, CheckedMode> = orEmpty().mapNotNull { entry ->
        val id = entry.substringBefore('=').toLongOrNull()
        val mode = CheckedMode.entries.firstOrNull { it.name == entry.substringAfter('=') }
        if (id != null && mode != null) id to mode else null
    }.toMap()

    private fun Set<String>?.toIds(): Set<Long> = orEmpty().mapNotNull(String::toLongOrNull).toSet()

    /** Entrées « id=RAYON,RAYON » ; un rayon inconnu (version future) est ignoré. */
    private fun Set<String>?.toAisleOrders(): Map<Long, List<Aisle>> = orEmpty().mapNotNull { entry ->
        val id = entry.substringBefore('=').toLongOrNull() ?: return@mapNotNull null
        id to entry.substringAfter('=').split(',').mapNotNull(::aisleNamed)
    }.toMap()

    private fun Map<Long, List<Aisle>>.toOrderEntries(): Set<String> =
        map { (id, order) -> "$id=${order.joinToString(",") { it.name }}" }.toSet()

    /** Entrées « id|article=RAYON » ; la clé d'un article n'a ni « | » ni « = ». */
    private fun Set<String>?.toMemory(): Map<Long, Map<String, Aisle>> = orEmpty().mapNotNull { entry ->
        val id = entry.substringBefore('|').toLongOrNull()
        val key = entry.substringAfter('|').substringBeforeLast('=')
        val aisle = aisleNamed(entry.substringAfterLast('='))
        if (id != null && aisle != null) Triple(id, key, aisle) else null
    }.groupBy({ it.first }, { it.second to it.third }).mapValues { it.value.toMap() }

    private fun aisleNamed(name: String): Aisle? = Aisle.entries.firstOrNull { it.name == name }

    private fun String?.toOrder(): List<Long> = orEmpty().split(',').mapNotNull(String::toLongOrNull)

    /** Entrées « id=1 » (cochée) ou « id=0 » (décochée). */
    private fun Set<String>?.toChoices(): Map<Long, Boolean> = orEmpty().mapNotNull { entry ->
        val id = entry.substringBefore('=').toLongOrNull()
        when {
            id == null -> null
            entry.endsWith("=1") -> id to true
            entry.endsWith("=0") -> id to false
            else -> null
        }
    }.toMap()

    private fun Map<Long, Boolean>.toChoiceEntries(): Set<String> =
        map { (id, shown) -> "$id=${if (shown) 1 else 0}" }.toSet()

    /** Valeur d'une énumération gardée par son nom ; un nom inconnu (version future) donne [default]. */
    private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    private fun Map<Long, CheckedMode>.toEntries(): Set<String> = map { (id, mode) -> "$id=${mode.name}" }.toSet()

    /**
     * Conversion faite au premier lancement de la version avec le kit graphisme :
     * le thème « Auto », « Light » ou « Dark » devient « systeme », « clair » ou « sombre ».
     */
    object LegacyThemeMigration : DataMigration<Preferences> {
        override suspend fun shouldMigrate(currentData: Preferences): Boolean = isLegacyThemeKey(currentData[THEME])

        override suspend fun migrate(currentData: Preferences): Preferences =
            currentData.toMutablePreferences().apply { this[THEME] = migrateThemeKey(this[THEME]) }.toPreferences()

        override suspend fun cleanUp() = Unit
    }

    private companion object {
        val SYNC_INTERVAL = intPreferencesKey("sync_interval_minutes")

        val LAST_LIST_ID = longPreferencesKey("last_list_id")
        val CHECKED_MODES = stringSetPreferencesKey("checked_modes")
        val TAB_ORDER = stringPreferencesKey("tab_order")
        val TAB_CHOICES = stringSetPreferencesKey("tab_choices")
        val AISLE_LISTS = stringSetPreferencesKey("aisle_lists")
        val AISLE_ORDERS = stringSetPreferencesKey("aisle_orders")
        val AISLE_MEMORY = stringSetPreferencesKey("aisle_memory")
        val ADD_MODE = stringPreferencesKey("add_mode")
        val ROW_DENSITY = stringPreferencesKey("row_density")
        val THEME = stringPreferencesKey("theme")
        val ACCENT = stringPreferencesKey("accent")
        val SUGGESTIONS = booleanPreferencesKey("suggestions")
    }
}
