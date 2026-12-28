package io.github.auborddulit.tasknorris.domain.aisle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AisleTest {

    private fun assertAisle(expected: Aisle, vararg titles: String) =
        titles.forEach { assertEquals(it, expected, aisleOf(it, tag = null, memory = emptyMap())) }

    // --- Le nom de l'article ---

    @Test
    fun nameDropsTheQuantityAndUnit() {
        assertEquals("pommes de terre", itemName("1,2 kg de pommes de terre"))
        assertEquals("ail", itemName("3 gousses d'ail"))
        assertEquals("oignons", itemName("2-3 oignons"))
        assertEquals("oignons", itemName("2 à 3 oignons"))
        assertEquals("levure chimique", itemName("Levure chimique : 1 sachet + 10 g"))
        assertEquals("lait entier", itemName("1 l de lait entier"))
        assertEquals("beurre", itemName("230g de beurre"))
        assertEquals("œufs", itemName("6 œufs"))
        assertEquals("œufs", itemName("Œufs x6"))
        assertEquals("œufs", itemName("6x œufs"))
        assertEquals("citrons", itemName("3 citrons"))
        assertEquals("sel", itemName("Sel, poivre"))
        assertEquals("farine", itemName("375 g de farine (bio)"))
    }

    @Test
    fun aUnitAloneIsTheItem() {
        assertEquals("feuilles", itemName("2 feuilles"))
        assertEquals("noix de cajou", itemName("100 g de noix de cajou"))
    }

    @Test
    fun keyIgnoresQuantityAccentsAndPlural() {
        assertEquals(itemKey("ail"), itemKey("3 gousses d’ail"))
        assertEquals(itemKey("oeuf"), itemKey("6 Œufs"))
    }

    // --- La liste de mots ---

    @Test
    fun theCasesOfTheTicket() {
        assertAisle(Aisle.PRODUCE, "laitue", "tomate")
        assertAisle(Aisle.SAVOURY, "huile d'olive", "huile d’olive", "lait de coco")
        assertAisle(Aisle.DAIRY, "6 oeufs", "6 œufs")
        assertAisle(Aisle.SWEET, "farine")
        assertAisle(Aisle.DELI, "lardons")
        assertAisle(Aisle.OTHER, "ficelle de cuisine")
    }

    @Test
    fun theItemsOfTheMockup() {
        assertAisle(Aisle.PRODUCE, "3 gousses d'ail", "3 citrons", "1,2 kg de pommes de terre", "6 bananes")
        assertAisle(Aisle.DAIRY, "230 g de beurre", "1 l de lait entier")
        assertAisle(Aisle.SWEET, "375 g de farine", "Levure chimique : 1 sachet + 10 g")
    }

    @Test
    fun onlyWholeWordsCount() {
        // « laitue » n'est pas « lait », ni « vinaigre » « vin ».
        assertAisle(Aisle.SAVOURY, "vinaigre de vin")
        assertAisle(Aisle.DRINKS, "vin blanc")
        assertAisle(Aisle.OTHER, "ailleurs")
    }

    @Test
    fun longestGroupWinsThenTheHeadNoun() {
        assertAisle(Aisle.HYGIENE, "crème solaire")
        assertAisle(Aisle.HOUSEHOLD, "eau de javel", "liquide vaisselle")
        assertAisle(Aisle.DAIRY, "yaourt aux fraises", "strawberry yogurt")
        assertAisle(Aisle.SWEET, "confiture de fraises", "peanut butter")
        assertAisle(Aisle.DELI, "pâte à tarte")
        assertAisle(Aisle.SAVOURY, "pâtes")
    }

    @Test
    fun frozenWinsOverTheFood() {
        assertAisle(Aisle.FROZEN, "épinards surgelés", "frozen spinach", "petits pois surgelés", "ice cream")
    }

    @Test
    fun englishWordsAreRecognised() {
        assertAisle(Aisle.DAIRY, "2 eggs")
        assertAisle(Aisle.PRODUCE, "3 cloves of garlic")
        assertAisle(Aisle.DRINKS, "orange juice")
        assertAisle(Aisle.PETS, "cat food")
    }

    @Test
    fun tagThenMemoryThenWords() {
        val memory = mapOf(itemKey("lait") to Aisle.DRINKS)
        assertEquals(Aisle.PETS, aisleOf("lait", Aisle.PETS, memory))
        assertEquals(Aisle.DRINKS, aisleOf("2 l de lait", null, memory))
        assertEquals(Aisle.DAIRY, aisleOf("lait", null, emptyMap()))
    }

    // --- Les étiquettes et l'ordre ---

    @Test
    fun tagsAreRecognisedInBothLanguages() {
        assertEquals(Aisle.DAIRY, Aisle.fromTag("Crèmerie et œufs"))
        assertEquals(Aisle.DAIRY, Aisle.fromTag("cremerie et oeufs"))
        assertEquals(Aisle.DAIRY, Aisle.fromTag("Dairy and eggs"))
        assertEquals(Aisle.OTHER, Aisle.fromTag("Autres"))
        assertNull(Aisle.fromTag("Urgent"))
        assertNull(Aisle.fromTag(null))
    }

    @Test
    fun otherStaysLast() {
        val order = Aisle.completeOrder(listOf(Aisle.OTHER, Aisle.FROZEN))
        assertEquals(Aisle.FROZEN, order.first())
        assertEquals(Aisle.OTHER, order.last())
        assertEquals(Aisle.entries.size, order.size)
    }

    @Test
    fun aHiddenAisleKeepsItsPlace() {
        // Boulangerie est vide, donc cachée : elle reste en deuxième position.
        val shown = listOf(Aisle.DAIRY, Aisle.PRODUCE, Aisle.MEAT_FISH, Aisle.OTHER)
        val order = Aisle.reorder(emptyList(), shown)
        assertEquals(listOf(Aisle.DAIRY, Aisle.BAKERY, Aisle.PRODUCE), order.take(3))
        assertEquals(Aisle.OTHER, order.last())
    }
}
