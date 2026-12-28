package io.github.auborddulit.tasknorris.domain.aisle

import io.github.auborddulit.tasknorris.domain.ListView
import io.github.auborddulit.tasknorris.domain.Task

/** Une carte : un rayon, ses éléments à faire puis ses éléments cochés, par ordre alphabétique. */
data class AisleSection(
    val aisle: Aisle,
    val todo: List<Task>,
    val done: List<Task>,
)

/** Ordre alphabétique des articles, sans compter les quantités. */
private fun List<Task>.alphabetical(): List<Task> =
    map { Triple(fold(itemName(it.title)), fold(it.title), it) }
        .sortedWith(compareBy({ it.first }, { it.second }, { it.third.id }))
        .map { it.third }

/**
 * Range par rayon ce qu'affiche une liste. [order] : l'ordre enregistré des
 * rayons ; [memory] : les corrections retenues pour cette liste. Un rayon sans
 * aucun élément à afficher n'a pas de carte.
 */
fun aisleSections(view: ListView, order: List<Aisle>, memory: Map<String, Aisle>): List<AisleSection> {
    fun aisle(task: Task) = aisleOf(task.title, task.aisle, memory)
    val todo = view.todo.groupBy(::aisle)
    val done = view.shownDone.groupBy(::aisle)
    return Aisle.completeOrder(order)
        .filter { it in todo || it in done }
        .map { AisleSection(it, todo[it].orEmpty().alphabetical(), done[it].orEmpty().alphabetical()) }
}
