package io.github.auborddulit.tasknorris.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestionsTest {

    private fun task(id: Long, title: String, done: Boolean = false, recurring: Boolean = false) =
        Task(id, listId = 1, title = title, isDone = done, sorting = id, parentId = null, isRecurring = recurring)

    // --- Historique ---

    @Test
    fun newTextGoesFirst() {
        assertEquals(listOf("Lait", "Pain"), recordInHistory(listOf("Pain"), "Lait"))
    }

    @Test
    fun aTextTypedAgainMovesToTheTopWithoutDuplicate() {
        assertEquals(listOf("lait", "Pain"), recordInHistory(listOf("Pain", "Lait"), "lait"))
    }

    @Test
    fun keepsOnlyTheMostRecentTexts() {
        val full = (1..HISTORY_MAX).map { "t$it" }
        val after = recordInHistory(full, "nouveau")
        assertEquals(HISTORY_MAX, after.size)
        assertEquals("nouveau", after.first())
        assertEquals("t${HISTORY_MAX - 1}", after.last())
    }

    @Test
    fun keepsOneLineAndIgnoresBlankText() {
        assertEquals(listOf("Vis de 4 mm"), recordInHistory(emptyList(), "  Vis\n de 4 mm "))
        assertEquals(listOf("Pain"), recordInHistory(listOf("Pain"), "   "))
    }

    // --- Suggestions ---

    @Test
    fun matchesTheBeginningIgnoringCaseAndAccents() {
        val history = listOf("Fromage râpé", "Pain", "Café", "Fromental")
        assertEquals(listOf("Fromage râpé", "Fromental"), suggestionsFor("fro", history, emptyList()).map { it.title })
        assertEquals(listOf("Café"), suggestionsFor("CAFE", history, emptyList()).map { it.title })
        assertEquals(listOf("Cafe"), suggestionsFor("café", listOf("Cafe"), emptyList()).map { it.title })
        assertTrue(suggestionsFor("mage", history, emptyList()).isEmpty())
    }

    @Test
    fun emptyInputSuggestsNothing() {
        assertTrue(suggestionsFor("  ", listOf("Lait"), emptyList()).isEmpty())
    }

    @Test
    fun atMostThreeMostRecentFirst() {
        val history = listOf("Lait 1", "Lait 2", "Lait 3", "Lait 4")
        assertEquals(listOf("Lait 1", "Lait 2", "Lait 3"), suggestionsFor("lait", history, emptyList()).map { it.title })
    }

    @Test
    fun itemsAlreadyToDoAreNotSuggested() {
        val suggestions = suggestionsFor("la", listOf("Lait", "Lardons"), listOf(task(1, "lait")))
        assertEquals(listOf("Lardons"), suggestions.map { it.title })
    }

    @Test
    fun checkedItemsAreSuggestedAndPointToTheTask() {
        val butter = task(2, "Beurre", done = true)
        val suggestions = suggestionsFor("beu", listOf("Beurre salé"), listOf(butter, task(3, "Betteraves", done = true)))
        assertEquals(listOf("Beurre salé", "Beurre"), suggestions.map { it.title })
        assertNull(suggestions[0].checkedTask)
        assertEquals(butter, suggestions[1].checkedTask)
    }

    @Test
    fun historyTextOfACheckedItemUnchecksIt() {
        val butter = task(2, "Beurre", done = true)
        val suggestion = suggestionsFor("b", listOf("beurre"), listOf(butter)).single()
        assertEquals("beurre", suggestion.title)
        assertEquals(butter, suggestion.checkedTask)
    }

    @Test
    fun recurringTasksAreIgnored() {
        assertTrue(suggestionsFor("lu", emptyList(), listOf(task(1, "Lundi", done = true, recurring = true))).isEmpty())
    }

    @Test
    fun matchLengthCoversTheTypedPrefixInTheOriginalText() {
        assertEquals(3, matchPrefixLength("Écoute", matchKey("eco")))
        assertEquals(4, matchPrefixLength("Café crème", matchKey("cafe")))
        assertEquals(6, matchPrefixLength("Pain complet", matchKey("pain c")))
        assertNull(matchPrefixLength("Pain", matchKey("pains")))
        // Accent écrit en deux caractères (e + accent combinant) : le gras couvre l'accent.
        assertEquals(3, matchPrefixLength("Cépe", matchKey("ce")))
    }
}
