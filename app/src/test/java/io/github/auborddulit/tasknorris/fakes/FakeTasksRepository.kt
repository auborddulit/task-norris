package io.github.auborddulit.tasknorris.fakes

import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.domain.TasksRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/** Faux dépôt en mémoire. [failure] fait échouer les flux, comme un fournisseur qui répond mal. */
class FakeTasksRepository(
    lists: List<TaskList> = emptyList(),
    tasks: List<Task> = emptyList(),
) : TasksRepository {
    val lists = MutableStateFlow(lists)
    val tasks = MutableStateFlow(tasks)
    var failure: Throwable? = null

    override fun observeLists(): Flow<List<TaskList>> = lists.onEach { failure?.let { throw it } }

    override fun observeTasks(listId: Long): Flow<List<Task>> =
        tasks.map { all -> all.filter { it.listId == listId } }
}
