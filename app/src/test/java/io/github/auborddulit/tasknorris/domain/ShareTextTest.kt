package io.github.auborddulit.tasknorris.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ShareTextTest {

    private fun task(id: Long, title: String) =
        Task(id, listId = 1, title = title, isDone = false, sorting = id, parentId = null, isRecurring = false)

    @Test
    fun listsTheNameThenOneLinePerItem() {
        assertEquals(
            "Courses perso\n- Lait\n- Pain complet",
            shareText("Courses perso", listOf(task(1, "Lait"), task(2, "Pain complet"))),
        )
    }

    @Test
    fun emptyListGivesOnlyTheName() {
        assertEquals("Courses perso", shareText(" Courses perso ", emptyList()))
    }

    @Test
    fun multiLineTitlesStayOnOneLine() {
        assertEquals("Bricolage\n- Vis de 4 mm", shareText("Bricolage", listOf(task(1, "Vis\n  de 4 mm\n"))))
    }
}
