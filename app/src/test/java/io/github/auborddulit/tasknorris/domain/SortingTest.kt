package io.github.auborddulit.tasknorris.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SortingTest {

    private fun task(id: Long, sorting: Long?, done: Boolean = false, recurring: Boolean = false) =
        Task(id, listId = 1, title = "t$id", isDone = done, sorting = sorting, parentId = null, isRecurring = recurring)

    @Test
    fun firstItemOfAnEmptyList() {
        assertEquals(AppendPlan(newSorting = SORTING_STEP, sortingFixes = emptyMap()), planAppend(emptyList()))
    }

    @Test
    fun newItemGoesAfterTheLargestSortingIncludingCheckedItems() {
        val plan = planAppend(listOf(task(1, 1000), task(2, 5000, done = true), task(3, 2000)))
        assertEquals(5000 + SORTING_STEP, plan.newSorting)
        assertTrue(plan.sortingFixes.isEmpty())
    }

    @Test
    fun itemsFromNextcloudGetASortingSoTheNewItemStaysAtTheBottom() {
        val plan = planAppend(listOf(task(1, 1000), task(9, null), task(4, null), task(5, null, done = true)))
        // À faire sans sorting, dans l'ordre d'affichage (_id croissant), puis le nouvel élément.
        assertEquals(listOf(4L to 2000L, 9L to 3000L), plan.sortingFixes.toList())
        assertEquals(4000L, plan.newSorting)
        // Les éléments cochés et les tâches récurrentes ne sont pas touchés.
        assertTrue(5L !in plan.sortingFixes)
    }

    @Test
    fun recurringTasksAreLeftAlone() {
        val plan = planAppend(listOf(task(1, null, recurring = true)))
        assertTrue(plan.sortingFixes.isEmpty())
        assertEquals(SORTING_STEP, plan.newSorting)
    }

    @Test
    fun appendedItemIsDisplayedLast() {
        val tasks = listOf(task(1, 1000), task(9, null), task(4, null))
        val plan = planAppend(tasks)
        val after = tasks.map { it.copy(sorting = plan.sortingFixes[it.id] ?: it.sorting) } + task(10, plan.newSorting)
        assertEquals(listOf(1L, 4L, 9L, 10L), buildListContent(after).todo.map { it.id })
    }

    @Test
    fun titlesAreTrimmedAndBlankIgnored() {
        assertEquals("Lait", normalizeTitle("  Lait \n"))
        assertEquals("Pain complet", normalizeTitle("Pain complet"))
        assertNull(normalizeTitle(""))
        assertNull(normalizeTitle("   \t"))
    }
}
