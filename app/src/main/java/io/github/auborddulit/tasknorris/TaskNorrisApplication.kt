package io.github.auborddulit.tasknorris

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import io.github.auborddulit.tasknorris.data.ContentProviderTasksRepository
import io.github.auborddulit.tasknorris.data.DataStoreAppSettings
import io.github.auborddulit.tasknorris.data.PackageManagerAgendulaLocator
import io.github.auborddulit.tasknorris.domain.AgendulaBuild
import io.github.auborddulit.tasknorris.domain.AgendulaLocator
import io.github.auborddulit.tasknorris.domain.AppSettings
import io.github.auborddulit.tasknorris.domain.TasksRepository

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

/** Construit à la main les objets partagés de l'appli (pas de framework d'injection). */
class TaskNorrisApplication : Application() {

    val agendulaLocator: AgendulaLocator by lazy { PackageManagerAgendulaLocator(this) }

    val settings: AppSettings by lazy { DataStoreAppSettings(settingsDataStore) }

    fun tasksRepository(build: AgendulaBuild): TasksRepository =
        ContentProviderTasksRepository(contentResolver, build)
}
