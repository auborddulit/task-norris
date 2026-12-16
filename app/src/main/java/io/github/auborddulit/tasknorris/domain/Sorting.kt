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

/**
 * Nouveaux `sorting` après un glisser-déposer. [todo] : les éléments à faire dans
 * le nouvel ordre affiché, [movedId] : celui qu'on a déplacé. Les clés sont des `_id`.
 *
 * On écrit le moins possible, car chaque écriture peut repartir vers Nextcloud :
 * l'élément déplacé prend une valeur entre ses deux voisins s'il y a de la place.
 * Sinon (voisins collés, sans `sorting` ou dans le désordre), on renumérote la
 * liste par pas de [SORTING_STEP] et on n'écrit que les valeurs qui changent.
 * Les éléments cochés gardent leur valeur : décochés, ils reviennent à peu près
 * à leur place.
 */
fun planReorder(todo: List<Task>, movedId: Long): Map<Long, Long> {
    val index = todo.indexOfFirst { it.id == movedId }
    if (index < 0 || todo.size < 2) return emptyMap()
    val moved = todo[index]
    val previous = todo.getOrNull(index - 1)
    val next = todo.getOrNull(index + 1)
    val lower = previous?.let { it.sorting ?: return renumber(todo) }
    val upper = next?.let { it.sorting ?: return renumber(todo) }
    val current = moved.sorting
    // Déjà à sa place (lâché là où il était) : rien à écrire.
    if (current != null && (lower == null || lower < current) && (upper == null || current < upper)) return emptyMap()
    val between = sortingBetween(lower, upper) ?: return renumber(todo)
    return mapOf(movedId to between)
}

/** Une valeur strictement entre [lower] et [upper] (null : pas de voisin), ou null s'il n'y a pas de place. */
private fun sortingBetween(lower: Long?, upper: Long?): Long? = when {
    lower == null && upper == null -> null
    lower == null -> when {
        upper!! - SORTING_STEP > 0 -> upper - SORTING_STEP
        upper >= 2 -> upper / 2
        else -> null
    }
    upper == null -> lower + SORTING_STEP
    upper - lower >= 2 -> lower + (upper - lower) / 2
    else -> null
}

private fun renumber(todo: List<Task>): Map<Long, Long> = buildMap {
    todo.forEachIndexed { index, task ->
        val value = (index + 1) * SORTING_STEP
        if (task.sorting != value) put(task.id, value)
    }
}
