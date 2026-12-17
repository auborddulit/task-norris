package io.github.auborddulit.tasknorris.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.auborddulit.tasknorris.domain.SuggestionHistory
import io.github.auborddulit.tasknorris.domain.recordInHistory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Historique des suggestions dans Jetpack DataStore (fichier
 * `datastore/suggestions.preferences_pb`) : une clé `history_<id>` par liste,
 * les textes séparés par un saut de ligne (chaque texte tient sur une ligne).
 */
class DataStoreSuggestionHistory(private val dataStore: DataStore<Preferences>) : SuggestionHistory {

    override val histories: Flow<Map<Long, List<String>>> = dataStore.data.map { prefs ->
        prefs.asMap().mapNotNull { (key, value) ->
            val id = key.name.removePrefix(PREFIX).takeIf { key.name.startsWith(PREFIX) }?.toLongOrNull()
            if (id != null && value is String) id to value.split(SEPARATOR).filter(String::isNotEmpty) else null
        }.toMap()
    }.distinctUntilChanged()

    override suspend fun record(listId: Long, titles: List<String>) {
        if (titles.isEmpty()) return
        val key = keyFor(listId)
        dataStore.edit { prefs ->
            val history = prefs[key]?.split(SEPARATOR)?.filter(String::isNotEmpty).orEmpty()
            val updated = titles.fold(history) { acc, title -> recordInHistory(acc, title) }
            if (updated != history) prefs[key] = updated.joinToString(SEPARATOR)
        }
    }

    override suspend fun forgetListsExcept(listIds: Set<Long>, within: LongRange) {
        dataStore.edit { prefs ->
            prefs.asMap().keys
                .filter { key ->
                    if (!key.name.startsWith(PREFIX)) return@filter false
                    // Une clé illisible n'appartient à aucune liste : elle part aussi.
                    val id = key.name.removePrefix(PREFIX).toLongOrNull() ?: return@filter true
                    id in within && id !in listIds
                }
                .forEach { prefs.remove(it) }
        }
    }

    private fun keyFor(listId: Long) = stringPreferencesKey("$PREFIX$listId")

    private companion object {
        const val PREFIX = "history_"
        const val SEPARATOR = "\n"
    }
}
