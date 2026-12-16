package io.github.auborddulit.tasknorris.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListContentTest {

    private fun task(
        id: Long,
        sorting: Long? = null,
        done: Boolean = false,
        recurring: Boolean = false,
        parentId: Long? = null,
    ) = Task(id, listId = 1, title = "t$id", isDone = done, sorting = sorting, parentId = parentId, isRecurring = recurring)

    private fun list(id: Long, visible: Boolean = true) =
        TaskList(id, "l$id", color = 0, visible = visible, accountName = "")

    @Test
    fun ordersBySortingThenTasksWithoutSortingOldestFirst() {
        val content = buildListContent(
            listOf(task(5), task(1, sorting = 30), task(2, sorting = 10), task(4), task(3, sorting = 20)),
        )
        assertEquals(listOf(2L, 3L, 1L, 4L, 5L), content.todo.map { it.id })
    }

    @Test
    fun equalSortingFallsBackToId() {
        val content = buildListContent(listOf(task(9, sorting = 1), task(3, sorting = 1)))
        assertEquals(listOf(3L, 9L), content.todo.map { it.id })
    }

    @Test
    fun splitsDoneTasksAndKeepsTheirOrder() {
        val content = buildListContent(
            listOf(task(1, sorting = 2, done = true), task(2, sorting = 1), task(3, sorting = 1, done = true)),
        )
        assertEquals(listOf(2L), content.todo.map { it.id })
        assertEquals(listOf(3L, 1L), content.done.map { it.id })
    }

    @Test
    fun countsRecurringTasksWithoutShowingThem() {
        val content = buildListContent(
            listOf(task(1, recurring = true), task(2), task(3, recurring = true, done = true)),
        )
        assertEquals(listOf(2L), content.todo.map { it.id })
        assertTrue(content.done.isEmpty())
        assertEquals(2, content.recurringCount)
    }

    @Test
    fun showsSubtasksFlat() {
        val content = buildListContent(listOf(task(1, sorting = 1), task(2, sorting = 2, parentId = 1)))
        assertEquals(listOf(1L, 2L), content.todo.map { it.id })
    }

    @Test
    fun emptyListIsEmpty() {
        assertTrue(buildListContent(emptyList()).isEmpty)
        assertEquals(ListContent.EMPTY, buildListContent(emptyList()))
    }

    @Test
    fun displaysVisibleListsOrAllWhenNoneIsVisible() {
        fun shown(vararg lists: TaskList) = displayedLists(arrangeLists(lists.toList(), TabPreferences())).map { it.id }
        assertEquals(listOf(2L, 3L), shown(list(1, visible = false), list(2), list(3)))
        assertEquals(listOf(1L, 2L), shown(list(1, visible = false), list(2, visible = false)))
        assertTrue(shown().isEmpty())
    }

    @Test
    fun choicesInTheSettingsWinOverAgendula() {
        val lists = listOf(list(1, visible = false), list(2), list(3))
        val prefs = TabPreferences(choices = mapOf(1L to true, 2L to false))
        assertEquals(
            listOf(ListChoice(lists[0], true), ListChoice(lists[1], false), ListChoice(lists[2], true)),
            arrangeLists(lists, prefs),
        )
        assertEquals(listOf(1L, 3L), displayedLists(arrangeLists(lists, prefs)).map { it.id })
    }

    @Test
    fun chosenOrderComesFirstThenNewListsInAgendulaOrder() {
        val lists = listOf(list(1), list(2), list(3), list(4))
        // 9 a disparu d'Agendula ; 1 et 4 sont nouvelles depuis le choix.
        val order = arrangeLists(lists, TabPreferences(order = listOf(3, 9, 2))).map { it.list.id }
        assertEquals(listOf(3L, 2L, 1L, 4L), order)
    }

    @Test
    fun reopensLastListWhenStillDisplayed() {
        val displayed = listOf(list(2), list(3))
        assertEquals(3L, selectedListId(displayed, lastListId = 3))
        assertEquals(2L, selectedListId(displayed, lastListId = 1))
        assertEquals(2L, selectedListId(displayed, lastListId = null))
        assertNull(selectedListId(emptyList(), lastListId = 3))
    }
}
