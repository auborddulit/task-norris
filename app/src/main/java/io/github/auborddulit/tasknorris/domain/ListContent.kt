package io.github.auborddulit.tasknorris.domain

/** Ce qu'affiche un onglet : les éléments à faire, les éléments cochés et les tâches récurrentes mises de côté. */
data class ListContent(
    val todo: List<Task>,
    val done: List<Task>,
    /** Tâches récurrentes masquées, gérées dans Agendula. */
    val recurringCount: Int,
) {
    val isEmpty: Boolean get() = todo.isEmpty() && done.isEmpty()

    companion object {
        val EMPTY = ListContent(emptyList(), emptyList(), 0)
    }
}

/**
 * Ordre d'affichage : `sorting` croissant, puis les tâches sans `sorting` (arrivées de
 * Nextcloud), de la plus ancienne à la plus récente (`_id` croissant).
 */
val TaskDisplayOrder: Comparator<Task> =
    compareBy<Task, Long?>(nullsLast()) { it.sorting }.thenBy { it.id }

/**
 * Range les tâches d'une liste. Les sous-tâches sont affichées à plat ; les tâches
 * récurrentes sont seulement comptées.
 */
fun buildListContent(tasks: List<Task>): ListContent {
    val (recurring, simple) = tasks.partition { it.isRecurring }
    val (done, todo) = simple.partition { it.isDone }
    return ListContent(
        todo = todo.sortedWith(TaskDisplayOrder),
        done = done.sortedWith(TaskDisplayOrder),
        recurringCount = recurring.size,
    )
}

/**
 * Listes affichées en onglets, dans l'ordre d'Agendula : celles qui sont visibles
 * dans Agendula, ou toutes si aucune ne l'est. Le choix dans les réglages viendra plus tard.
 */
fun displayedLists(lists: List<TaskList>): List<TaskList> =
    lists.filter { it.visible }.ifEmpty { lists }

/** Onglet ouvert : la dernière liste ouverte si elle est encore affichée, sinon la première. */
fun selectedListId(displayed: List<TaskList>, lastListId: Long?): Long? =
    displayed.firstOrNull { it.id == lastListId }?.id ?: displayed.firstOrNull()?.id
