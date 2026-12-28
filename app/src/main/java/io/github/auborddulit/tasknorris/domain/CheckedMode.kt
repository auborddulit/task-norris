package io.github.auborddulit.tasknorris.domain

/** Ce que deviennent les éléments cochés d'une liste. Réglé liste par liste. */
enum class CheckedMode {
    /** L'élément disparaît de la liste. */
    Hide,

    /** L'élément passe barré dans la section « Cochés · N » (par défaut). */
    StrikeAtBottom,

    /** L'élément disparaît, une barre « Annuler » s'affiche, puis il est supprimé. */
    Delete,

    ;

    companion object {
        val DEFAULT = StrikeAtBottom
    }
}

/** Ce qu'affiche un onglet, selon le mode de ses éléments cochés. */
data class ListView(
    val todo: List<Task>,
    /** Éléments cochés affichés dans la section « Cochés · N ». Vide en mode Masquer. */
    val shownDone: List<Task>,
    /** Tous les éléments cochés, affichés ou non : c'est ce que vide « Vider les cochés ». */
    val doneCount: Int,
    val recurringCount: Int,
) {
    val isEmpty: Boolean get() = todo.isEmpty() && shownDone.isEmpty()
}

/**
 * Applique le mode des éléments cochés. En mode Supprimer, les éléments cochés
 * restants (cochés ailleurs, ou tâches mères gardées) sont affichés barrés en bas.
 */
fun viewFor(content: ListContent, mode: CheckedMode): ListView = ListView(
    todo = content.todo,
    shownDone = if (mode == CheckedMode.Hide) emptyList() else content.done,
    doneCount = content.done.size,
    recurringCount = content.recurringCount,
)

/** Ce que fait un toucher sur la case d'un élément à faire. */
enum class CheckAction {
    /** `status` 2, l'élément reste sur le serveur. */
    Check,

    /** `status` 2, puis suppression après le délai d'annulation. */
    CheckThenDelete,
}

/**
 * En mode Supprimer, une tâche mère est seulement cochée : la supprimer
 * supprimerait aussi ses sous-tâches sans confirmation.
 */
fun checkActionFor(mode: CheckedMode, hasSubtasks: Boolean): CheckAction =
    if (mode == CheckedMode.Delete && !hasSubtasks) CheckAction.CheckThenDelete else CheckAction.Check

/** Toutes les sous-tâches de [taskId], à tous les niveaux, parmi [tasks]. */
fun descendantsOf(taskId: Long, tasks: List<Task>): List<Task> {
    val children = tasks.groupBy { it.parentId }
    val result = mutableListOf<Task>()
    val seen = mutableSetOf(taskId)
    val queue = ArrayDeque(listOf(taskId))
    while (queue.isNotEmpty()) {
        children[queue.removeFirst()].orEmpty().forEach { child ->
            if (seen.add(child.id)) {
                result += child
                queue += child.id
            }
        }
    }
    return result
}
