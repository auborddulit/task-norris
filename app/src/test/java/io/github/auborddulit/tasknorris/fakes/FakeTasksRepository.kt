package io.github.auborddulit.tasknorris.fakes

import io.github.auborddulit.tasknorris.domain.AppendPlan
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.domain.TasksRepository
import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import io.github.auborddulit.tasknorris.domain.descendantsOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * Faux dépôt en mémoire qui applique les écritures comme la base locale.
 * [failure] fait échouer les lectures ; [writeFailures] fait échouer les écritures suivantes, une par une.
 */
class FakeTasksRepository(
    lists: List<TaskList> = emptyList(),
    tasks: List<Task> = emptyList(),
) : TasksRepository {
    val lists = MutableStateFlow(lists)
    val tasks = MutableStateFlow(tasks)
    var failure: Throwable? = null
    val writeFailures = ArrayDeque<Exception>()
    val appended = mutableListOf<Triple<Long, String, AppendPlan>>()
    val deleted = mutableListOf<Set<Long>>()
    val reorders = mutableListOf<Map<Long, Long>>()
    val tags = mutableMapOf<Long, String>()
    var writeAttempts = 0
        private set

    override fun observeLists(): Flow<List<TaskList>> = lists.onEach { failure?.let { throw it } }

    override fun observeTasks(listIds: Set<Long>): Flow<List<Task>> =
        tasks.map { all -> all.filter { it.listId in listIds } }

    override suspend fun setDone(taskId: Long, done: Boolean) {
        attempt()
        tasks.value = tasks.value.map { if (it.id == taskId) it.copy(isDone = done) else it }
    }

    override suspend fun appendTask(listId: Long, title: String, plan: AppendPlan) {
        attempt()
        appended += Triple(listId, title, plan)
        val fixed = tasks.value.map { task -> plan.sortingFixes[task.id]?.let { task.copy(sorting = it) } ?: task }
        val id = (tasks.value.maxOfOrNull { it.id } ?: 0) + 1
        tasks.value = fixed + Task(id, listId, title, isDone = false, sorting = plan.newSorting, parentId = null, isRecurring = false)
    }

    override suspend fun rename(taskId: Long, title: String) {
        attempt()
        tasks.value = tasks.value.map { if (it.id == taskId) it.copy(title = title) else it }
    }

    override suspend fun setAisle(taskId: Long, tag: String) {
        attempt()
        tags[taskId] = tag
        tasks.value = tasks.value.map { if (it.id == taskId) it.copy(aisle = Aisle.fromTag(tag)) else it }
    }

    /** Les sous-tâches suivent leur mère. */
    override suspend fun move(taskId: Long, targetListId: Long, plan: AppendPlan, detachFromParent: Boolean) {
        attempt()
        val followers = descendantsOf(taskId, tasks.value).map(Task::id).toSet()
        tasks.value = tasks.value.map { task ->
            when {
                task.id == taskId -> task.copy(
                    listId = targetListId,
                    sorting = plan.newSorting,
                    parentId = if (detachFromParent) null else task.parentId,
                )
                task.id in followers -> task.copy(listId = targetListId)
                else -> plan.sortingFixes[task.id]?.let { task.copy(sorting = it) } ?: task
            }
        }
    }

    override suspend fun reorder(sortings: Map<Long, Long>) {
        attempt()
        reorders += sortings
        tasks.value = tasks.value.map { task -> sortings[task.id]?.let { task.copy(sorting = it) } ?: task }
    }

    /** Supprimer une tâche supprime ses sous-tâches. */
    override suspend fun delete(taskIds: Set<Long>) {
        attempt()
        deleted += taskIds
        val gone = taskIds + taskIds.flatMap { id -> descendantsOf(id, tasks.value).map(Task::id) }
        tasks.value = tasks.value.filter { it.id !in gone }
    }

    private fun attempt() {
        writeAttempts++
        writeFailures.removeFirstOrNull()?.let { throw it }
    }
}
