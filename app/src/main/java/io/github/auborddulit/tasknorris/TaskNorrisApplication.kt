package io.github.auborddulit.tasknorris

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import io.github.auborddulit.tasknorris.data.DataStoreAppSettings
import io.github.auborddulit.tasknorris.data.DataStoreSuggestionHistory
import io.github.auborddulit.tasknorris.data.sync.BuiltInSync
import io.github.auborddulit.tasknorris.domain.AppSettings
import io.github.auborddulit.tasknorris.domain.SuggestionHistory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

private val Context.settingsDataStore by preferencesDataStore(
    name = "settings",
    produceMigrations = { context ->
        listOf(DataStoreAppSettings.LegacyThemeMigration)
    },
)
private val Context.suggestionsDataStore by preferencesDataStore(name = "suggestions")

/** Construit à la main les objets partagés de l'appli (pas de framework d'injection). */
class TaskNorrisApplication : Application() {

    val settings: AppSettings by lazy { DataStoreAppSettings(settingsDataStore) }

    val suggestionHistory: SuggestionHistory by lazy { DataStoreSuggestionHistory(suggestionsDataStore) }

    /**
     * Portée qui survit à l'écran : une suppression en attente doit aller au bout
     * même si l'utilisateur quitte l'appli pendant la barre « Annuler ».
     */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** La synchro (base locale, moteur, comptes). Rien n'est créé tant qu'on ne s'en sert pas. */
    val sync: BuiltInSync by lazy { BuiltInSync(this, settings, USER_AGENT, appScope) }
}

/** Le guide de style demande le nom et la version dans chaque requête. */
private const val USER_AGENT = "Task Norris/${BuildConfig.VERSION_NAME} (Android)"
