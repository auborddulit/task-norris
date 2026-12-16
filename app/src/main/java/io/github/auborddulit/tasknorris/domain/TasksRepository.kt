package io.github.auborddulit.tasknorris.domain

import kotlinx.coroutines.flow.Flow

/**
 * Accès aux listes et aux tâches d'Agendula. Chaque flux émet l'état courant,
 * puis un nouvel état à chaque changement signalé par Agendula.
 *
 * Les flux peuvent échouer avec `SecurityException` (permission retirée) ou
 * une autre exception si le fournisseur répond mal.
 */
interface TasksRepository {
    /** Les listes, dans l'ordre d'Agendula. */
    fun observeLists(): Flow<List<TaskList>>

    /** Les tâches d'une liste, sans ordre particulier. */
    fun observeTasks(listId: Long): Flow<List<Task>>
}
