package io.github.auborddulit.tasknorris.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckedModeTest {

    private fun task(id: Long, done: Boolean = false, parentId: Long? = null) =
        Task(id, listId = 1, title = "t$id", isDone = done, sorting = id, parentId = parentId, isRecurring = false)

    private val content = ListContent(
        todo = listOf(task(1), task(2)),
        done = listOf(task(3, done = true), task(4, done = true)),
        recurringCount = 1,
    )

    @Test
    fun defaultIsStrikeAtBottom() {
        assertEquals(CheckedMode.StrikeAtBottom, CheckedMode.DEFAULT)
    }

    @Test
    fun strikeAtBottomShowsCheckedItems() {
        val view = viewFor(content, CheckedMode.StrikeAtBottom)
        assertEquals(listOf(1L, 2L), view.todo.map { it.id })
        assertEquals(listOf(3L, 4L), view.shownDone.map { it.id })
        assertEquals(2, view.doneCount)
        assertEquals(1, view.recurringCount)
    }

    @Test
    fun hideKeepsCheckedItemsOutOfSightButCountsThem() {
        val view = viewFor(content, CheckedMode.Hide)
        assertTrue(view.shownDone.isEmpty())
        assertEquals(2, view.doneCount)
    }

    @Test
    fun deleteModeStillShowsItemsCheckedElsewhere() {
        assertEquals(listOf(3L, 4L), viewFor(content, CheckedMode.Delete).shownDone.map { it.id })
    }

    @Test
    fun listWithOnlyHiddenCheckedItemsLooksEmpty() {
        val onlyDone = ListContent(todo = emptyList(), done = listOf(task(3, done = true)), recurringCount = 0)
        assertTrue(viewFor(onlyDone, CheckedMode.Hide).isEmpty)
        assertFalse(viewFor(onlyDone, CheckedMode.StrikeAtBottom).isEmpty)
    }

    @Test
    fun onlyDeleteModeDeletesAndNeverAParentTask() {
        assertEquals(CheckAction.CheckThenDelete, checkActionFor(CheckedMode.Delete, hasSubtasks = false))
        assertEquals(CheckAction.Check, checkActionFor(CheckedMode.Delete, hasSubtasks = true))
        assertEquals(CheckAction.Check, checkActionFor(CheckedMode.Hide, hasSubtasks = false))
        assertEquals(CheckAction.Check, checkActionFor(CheckedMode.StrikeAtBottom, hasSubtasks = false))
    }

    @Test
    fun findsSubtasksAtEveryLevel() {
        val tasks = listOf(task(1), task(2, parentId = 1), task(3, parentId = 2), task(4, parentId = 1), task(5))
        assertEquals(listOf(2L, 4L, 3L), descendantsOf(1, tasks).map { it.id })
        assertEquals(listOf(3L), descendantsOf(2, tasks).map { it.id })
        assertTrue(descendantsOf(5, tasks).isEmpty())
    }

    @Test
    fun survivesAParentLoop() {
        val tasks = listOf(task(1, parentId = 2), task(2, parentId = 1))
        assertEquals(listOf(2L), descendantsOf(1, tasks).map { it.id })
    }
}
