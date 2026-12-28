package io.github.auborddulit.tasknorris.domain

import kotlinx.coroutines.flow.Flow

/**
 * Accès aux listes et aux tâches. Chaque flux émet l'état courant,
 * puis un nouvel état à chaque changement.
 *
 * Les flux peuvent échouer avec `SecurityException` (permission retirée) ou
 * une autre exception si le fournisseur répond mal.
 *
 * Les écritures lèvent `UnsupportedOperationException` pour une liste en lecture
 * seule côté serveur, `IllegalArgumentException` pour une valeur refusée.
 */
interface TasksRepository {
    /** Les listes, dans l'ordre des comptes. */
    fun observeLists(): Flow<List<TaskList>>

    /** Les tâches de ces listes, sans ordre particulier. */
    fun observeTasks(listIds: Set<Long>): Flow<List<Task>>

    /** Coche (`status` 2) ou décoche (`status` 0) une tâche. */
    suspend fun setDone(taskId: Long, done: Boolean)

    /** Ajoute une tâche en bas d'une liste, en une seule transaction avec les corrections de `sorting`. */
    suspend fun appendTask(listId: Long, title: String, plan: AppendPlan)

    /** Change le texte d'une tâche. */
    suspend fun rename(taskId: Long, title: String)

    /**
     * Déplace une tâche en bas d'une autre liste. [detachFromParent] : une sous-tâche
     * ne peut pas changer de liste sans sa mère, on la détache dans la même transaction.
     * Les sous-tâches d'une tâche mère la suivent (le dépôt s'en charge).
     */
    suspend fun move(taskId: Long, targetListId: Long, plan: AppendPlan, detachFromParent: Boolean)

    /** Écrit les nouveaux `sorting` d'un réordonnancement (clés : `_id`), en une seule transaction. */
    suspend fun reorder(sortings: Map<Long, Long>)

    /** Écrit l'étiquette de rayon [tag] (le nom d'un rayon), à la place de l'ancienne s'il y en a une. */
    suspend fun setAisle(taskId: Long, tag: String)

    /** Supprime des tâches, en une seule transaction. Leurs sous-tâches sont supprimées aussi. */
    suspend fun delete(taskIds: Set<Long>)
}
