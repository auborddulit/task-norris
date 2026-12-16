package io.github.auborddulit.tasknorris.domain

/**
 * Écart entre deux valeurs de `sorting` successives. Il laisse de la place pour
 * glisser un élément entre deux autres sans renuméroter toute la liste : chaque
 * écriture marque la tâche pour la prochaine synchro d'Agendula.
 */
const val SORTING_STEP = 1000L

/**
 * Écritures pour ajouter un élément en bas des éléments à faire.
 *
 * [sortingFixes] donne un `sorting` aux éléments à faire qui n'en ont pas
 * (arrivés de Nextcloud), dans leur ordre d'affichage : sans cela, le nouvel
 * élément s'afficherait au-dessus d'eux. Les clés sont des `_id`.
 */
data class AppendPlan(val newSorting: Long, val sortingFixes: Map<Long, Long>)

/** Prépare l'ajout d'un élément à une liste dont [tasks] sont toutes les tâches. */
fun planAppend(tasks: List<Task>): AppendPlan {
    var next = tasks.mapNotNull { it.sorting }.maxOrNull() ?: 0L
    val fixes = LinkedHashMap<Long, Long>()
    tasks.filter { !it.isDone && !it.isRecurring && it.sorting == null }
        .sortedWith(TaskDisplayOrder)
        .forEach { task ->
            next += SORTING_STEP
            fixes[task.id] = next
        }
    return AppendPlan(newSorting = next + SORTING_STEP, sortingFixes = fixes)
}

/** Texte saisi, sans les espaces au début et à la fin. Null si rien ne reste. */
fun normalizeTitle(input: String): String? = input.trim().takeIf { it.isNotEmpty() }
