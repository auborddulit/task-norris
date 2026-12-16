package io.github.auborddulit.tasknorris.fakes

import io.github.auborddulit.tasknorris.domain.AppendPlan
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.domain.TasksRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * Faux dépôt en mémoire qui applique les écritures comme Agendula.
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

    private fun attempt() {
        writeAttempts++
        writeFailures.removeFirstOrNull()?.let { throw it }
    }
}
