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

    // --- Glisser-déposer ---

    @Test
    fun movedItemTakesAValueBetweenItsNeighbours() {
        // C glissé entre A et B.
        val order = listOf(task(1, 1000), task(3, 3000), task(2, 2000))
        assertEquals(mapOf(3L to 1500L), planReorder(order, movedId = 3))
    }

    @Test
    fun movedToTheTopGoesBelowTheFirstValue() {
        val order = listOf(task(3, 3000), task(1, 1000), task(2, 2000))
        assertEquals(mapOf(3L to 500L), planReorder(order, movedId = 3))
        val roomy = listOf(task(3, 9000), task(1, 4000), task(2, 5000))
        assertEquals(mapOf(3L to 3000L), planReorder(roomy, movedId = 3))
    }

    @Test
    fun movedToTheBottomGoesAfterTheLastValue() {
        val order = listOf(task(2, 2000), task(3, 3000), task(1, 1000))
        assertEquals(mapOf(1L to 3000 + SORTING_STEP), planReorder(order, movedId = 1))
    }

    @Test
    fun droppedBackInPlaceWritesNothing() {
        val order = listOf(task(1, 1000), task(2, 1500), task(3, 3000))
        assertTrue(planReorder(order, movedId = 2).isEmpty())
        assertTrue(planReorder(listOf(task(1, 1000)), movedId = 1).isEmpty())
    }

    @Test
    fun noRoomBetweenNeighboursRenumbersOnlyWhatChanges() {
        val order = listOf(task(1, 1000), task(3, 1002), task(2, 1001))
        assertEquals(mapOf(3L to 2000L, 2L to 3000L), planReorder(order, movedId = 3))
    }

    @Test
    fun neighbourWithoutSortingRenumbers() {
        val order = listOf(task(1, 1000), task(9, null), task(2, 2000))
        assertEquals(mapOf(9L to 2000L, 2L to 3000L), planReorder(order, movedId = 2))
    }

    @Test
    fun topWithNoRoomRenumbers() {
        val order = listOf(task(3, 5), task(1, 1), task(2, 2))
        assertEquals(mapOf(3L to 1000L, 1L to 2000L, 2L to 3000L), planReorder(order, movedId = 3))
    }
}
