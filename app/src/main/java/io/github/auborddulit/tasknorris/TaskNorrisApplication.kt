package io.github.auborddulit.tasknorris

import android.app.Application
import io.github.auborddulit.tasknorris.data.ContentProviderTasksRepository
import io.github.auborddulit.tasknorris.data.PackageManagerAgendulaLocator
import io.github.auborddulit.tasknorris.domain.AgendulaBuild
import io.github.auborddulit.tasknorris.domain.AgendulaLocator
import io.github.auborddulit.tasknorris.domain.TasksRepository

/** Construit à la main les objets partagés de l'appli (pas de framework d'injection). */
class TaskNorrisApplication : Application() {

    val agendulaLocator: AgendulaLocator by lazy { PackageManagerAgendulaLocator(this) }

    fun tasksRepository(build: AgendulaBuild): TasksRepository =
        ContentProviderTasksRepository(contentResolver, build)
}
