package io.github.auborddulit.tasknorris

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.datastore.preferences.preferencesDataStore
import io.github.auborddulit.tasknorris.data.ContentProviderTasksRepository
import io.github.auborddulit.tasknorris.data.DataStoreAppSettings
import io.github.auborddulit.tasknorris.data.DataStoreSuggestionHistory
import io.github.auborddulit.tasknorris.data.PackageManagerAgendulaLocator
import io.github.auborddulit.tasknorris.data.sync.BuiltInSync
import io.github.auborddulit.tasknorris.domain.AgendulaBuild
import io.github.auborddulit.tasknorris.domain.AgendulaLocator
import io.github.auborddulit.tasknorris.domain.AppSettings
import io.github.auborddulit.tasknorris.domain.SuggestionHistory
import io.github.auborddulit.tasknorris.domain.TasksRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

private val Context.settingsDataStore by preferencesDataStore(
    name = "settings",
    produceMigrations = { context ->
        listOf(
            // En premier : elle regarde si des réglages existaient avant cette version.
            DataStoreAppSettings.SyncModeMigration { context.wasInstalledBeforeThisVersion() },
            DataStoreAppSettings.LegacyThemeMigration,
        )
    },
)
private val Context.suggestionsDataStore by preferencesDataStore(name = "suggestions")

/** Construit à la main les objets partagés de l'appli (pas de framework d'injection). */
class TaskNorrisApplication : Application() {

    val agendulaLocator: AgendulaLocator by lazy { PackageManagerAgendulaLocator(this) }

    val settings: AppSettings by lazy { DataStoreAppSettings(settingsDataStore) }

    val suggestionHistory: SuggestionHistory by lazy { DataStoreSuggestionHistory(suggestionsDataStore) }

    /**
     * Portée qui survit à l'écran : une suppression en attente doit aller au bout
     * même si l'utilisateur quitte l'appli pendant la barre « Annuler ».
     */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun tasksRepository(build: AgendulaBuild): TasksRepository =
        ContentProviderTasksRepository(contentResolver, build)

    /** La synchro intégrée (base locale, moteur, comptes). Rien n'est créé tant qu'on ne s'en sert pas. */
    val sync: BuiltInSync by lazy { BuiltInSync(this, settings, userAgent()) }

    /** « Task Norris/0.3.0 (Android) » : le guide de style demande le nom et la version dans chaque requête. */
    private fun userAgent(): String {
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
        return listOfNotNull("Task Norris", version?.let { "/$it" }).joinToString("") + " (Android)"
    }
}

/** Vrai si Android a déjà mis l'appli à jour au moins une fois : elle existait avant cette version. */
private fun Context.wasInstalledBeforeThisVersion(): Boolean = try {
    val info = packageManager.getPackageInfo(packageName, 0)
    info.firstInstallTime != info.lastUpdateTime
} catch (_: PackageManager.NameNotFoundException) {
    false
}
