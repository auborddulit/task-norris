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
 * Choix de l'utilisateur pour les onglets. [order] : ordre des listes (celles
 * qui n'y sont pas suivent, dans l'ordre d'Agendula). [choices] : listes
 * cochées (vrai) ou décochées (faux) ; sans choix, une liste est affichée si
 * elle est visible dans Agendula.
 */
data class TabPreferences(
    val order: List<Long> = emptyList(),
    val choices: Map<Long, Boolean> = emptyMap(),
)

/** Une liste dans les réglages, et si elle est affichée en onglet. */
data class ListChoice(val list: TaskList, val shown: Boolean)

/** Toutes les listes d'Agendula, dans l'ordre choisi, avec leur choix d'affichage. */
fun arrangeLists(lists: List<TaskList>, prefs: TabPreferences): List<ListChoice> {
    val position = prefs.order.withIndex().associate { (index, id) -> id to index }
    return lists.withIndex()
        .sortedWith(compareBy({ position[it.value.id] ?: Int.MAX_VALUE }, { it.index }))
        .map { (_, list) -> ListChoice(list, prefs.choices[list.id] ?: list.visible) }
}

/** Listes affichées en onglets : celles qui sont cochées, ou toutes si aucune ne l'est. */
fun displayedLists(choices: List<ListChoice>): List<TaskList> =
    choices.filter { it.shown }.ifEmpty { choices }.map(ListChoice::list)

/** Onglet ouvert : la dernière liste ouverte si elle est encore affichée, sinon la première. */
fun selectedListId(displayed: List<TaskList>, lastListId: Long?): Long? =
    displayed.firstOrNull { it.id == lastListId }?.id ?: displayed.firstOrNull()?.id
