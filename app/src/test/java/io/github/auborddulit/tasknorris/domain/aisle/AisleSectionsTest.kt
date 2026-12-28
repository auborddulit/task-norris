package io.github.auborddulit.tasknorris.domain.aisle

import io.github.auborddulit.tasknorris.domain.ListView
import io.github.auborddulit.tasknorris.domain.Task
import org.junit.Assert.assertEquals
import org.junit.Test

class AisleSectionsTest {

    private fun task(id: Long, title: String, done: Boolean = false, aisle: Aisle? = null) =
        Task(id, 1, title, done, sorting = id, parentId = null, isRecurring = false, aisle = aisle)

    private fun view(todo: List<Task>, done: List<Task> = emptyList()) = ListView(todo, done, done.size, 0)

    private fun List<AisleSection>.summary() = map { section ->
        section.aisle to (section.todo + section.done).map { it.title }
    }

    @Test
    fun itemsAreAlphabeticalWithoutCountingQuantities() {
        val todo = listOf(task(1, "1,2 kg de pommes de terre"), task(2, "3 citrons"), task(3, "3 gousses d'ail"))

        val sections = aisleSections(view(todo), emptyList(), emptyMap())

        assertEquals(listOf("3 gousses d'ail", "3 citrons", "1,2 kg de pommes de terre"), sections.single().todo.map { it.title })
    }

    @Test
    fun checkedItemsStayInTheCardOfTheirAisle() {
        val sections = aisleSections(
            view(todo = listOf(task(1, "beurre")), done = listOf(task(2, "bananes", done = true), task(3, "lait", done = true))),
            emptyList(),
            emptyMap(),
        )

        assertEquals(
            listOf(Aisle.PRODUCE to listOf("bananes"), Aisle.DAIRY to listOf("beurre", "lait")),
            sections.summary(),
        )
        // Une carte dont tout est coché reste là, avec aucun élément à faire.
        assertEquals(0, sections.first().todo.size)
    }

    @Test
    fun cardsFollowTheSavedOrderAndOtherStaysLast() {
        val todo = listOf(task(1, "ficelle de cuisine"), task(2, "lait"), task(3, "bananes"))

        val sections = aisleSections(view(todo), listOf(Aisle.OTHER, Aisle.DAIRY, Aisle.PRODUCE), emptyMap())

        assertEquals(listOf(Aisle.DAIRY, Aisle.PRODUCE, Aisle.OTHER), sections.map { it.aisle })
    }

    @Test
    fun theTagThenTheMemoryDecideTheAisle() {
        val todo = listOf(task(1, "lait", aisle = Aisle.PETS), task(2, "2 l de cidre"))

        val sections = aisleSections(view(todo), emptyList(), mapOf(itemKey("cidre") to Aisle.DRINKS))

        assertEquals(listOf(Aisle.PETS, Aisle.DRINKS), sections.map { it.aisle })
    }
}
