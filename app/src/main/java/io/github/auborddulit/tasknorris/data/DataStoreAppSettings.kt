package io.github.auborddulit.tasknorris.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import io.github.auborddulit.tasknorris.domain.AppSettings
import io.github.auborddulit.tasknorris.domain.CheckedMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Réglages de l'appli dans Jetpack DataStore (fichier `datastore/settings.preferences_pb`). */
class DataStoreAppSettings(private val dataStore: DataStore<Preferences>) : AppSettings {

    override val lastListId: Flow<Long?> =
        dataStore.data.map { it[LAST_LIST_ID] }.distinctUntilChanged()

    override val readOnlyListIds: Flow<Set<Long>> =
        dataStore.data.map { prefs -> prefs[READ_ONLY_LISTS].toIds() }.distinctUntilChanged()

    override val checkedModes: Flow<Map<Long, CheckedMode>> =
        dataStore.data.map { prefs -> prefs[CHECKED_MODES].toModes() }.distinctUntilChanged()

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

    override suspend fun markReadOnly(listId: Long) {
        dataStore.edit { it[READ_ONLY_LISTS] = it[READ_ONLY_LISTS].orEmpty() + listId.toString() }
    }

    override suspend fun forgetListsExcept(listIds: Set<Long>) {
        dataStore.edit { prefs ->
            val readOnly = prefs[READ_ONLY_LISTS].toIds()
            if (!listIds.containsAll(readOnly)) {
                prefs[READ_ONLY_LISTS] = readOnly.intersect(listIds).map(Long::toString).toSet()
            }
            val modes = prefs[CHECKED_MODES].toModes()
            if (!listIds.containsAll(modes.keys)) {
                prefs[CHECKED_MODES] = modes.filterKeys { it in listIds }.toEntries()
            }
            prefs[LAST_LIST_ID]?.let { if (it !in listIds) prefs.remove(LAST_LIST_ID) }
        }
    }

    private fun Set<String>?.toIds(): Set<Long> = orEmpty().mapNotNull(String::toLongOrNull).toSet()

    /** Entrées « id=Mode » ; une entrée illisible (version future) est ignorée. */
    private fun Set<String>?.toModes(): Map<Long, CheckedMode> = orEmpty().mapNotNull { entry ->
        val id = entry.substringBefore('=').toLongOrNull()
        val mode = CheckedMode.entries.firstOrNull { it.name == entry.substringAfter('=') }
        if (id != null && mode != null) id to mode else null
    }.toMap()

    private fun Map<Long, CheckedMode>.toEntries(): Set<String> = map { (id, mode) -> "$id=${mode.name}" }.toSet()

    private companion object {
        val LAST_LIST_ID = longPreferencesKey("last_list_id")
        val READ_ONLY_LISTS = stringSetPreferencesKey("read_only_lists")
        val CHECKED_MODES = stringSetPreferencesKey("checked_modes")
    }
}
