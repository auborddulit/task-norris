package io.github.auborddulit.tasknorris.domain.aisle

private class Keyword(val words: List<String>, val aisle: Aisle, val english: Boolean)

private fun keywords(source: Map<Aisle, String>, english: Boolean): List<Keyword> =
    source.flatMap { (aisle, list) ->
        list.split(',').map { Keyword(words(it), aisle, english) }.filter { it.words.isNotEmpty() }
    }

/** Les mots des deux langues, rangés par leur premier mot : une liste peut mêler les deux. */
private val INDEX: Map<String, List<Keyword>> by lazy {
    (keywords(AisleKeywords.french, english = false) + keywords(AisleKeywords.english, english = true))
        .groupBy { it.words.first() }
}

private val FROZEN_WORDS: Set<String> by lazy {
    AisleKeywords.FROZEN_MARKERS.split(',').flatMap(::words).toSet()
}

/**
 * Le rayon que donne la liste de mots, ou `null` si rien n'est reconnu.
 *
 * Seuls des mots entiers comptent. Le groupe de mots le plus long gagne (« lait
 * de coco » avant « lait »). À longueur égale, le français dit de quoi il s'agit
 * par son premier mot (« yaourt aux fraises »), l'anglais par son dernier
 * (« strawberry yogurt »).
 */
fun guessAisle(title: String): Aisle? {
    val name = words(itemName(title))
    if (name.any { it in FROZEN_WORDS }) return Aisle.FROZEN

    val found = name.indices.flatMap { start ->
        INDEX[name[start]].orEmpty()
            .filter { name.size - start >= it.words.size && name.subList(start, start + it.words.size) == it.words }
            .map { start to it }
    }
    if (found.isEmpty()) return null

    val length = found.maxOf { it.second.words.size }
    val longest = found.filter { it.second.words.size == length }
    // Un mot commun aux deux listes compte comme français.
    val englishOnly = longest.groupBy { it.first }.values.all { at -> at.all { it.second.english } }
    val winner = if (englishOnly) longest.maxBy { it.first } else longest.minBy { it.first }
    return winner.second.aisle
}

/**
 * Le rayon d'un élément, la première réponse gagne : l'étiquette de la tâche, la
 * dernière correction retenue pour le même article ([memory], par [itemKey]), la
 * liste de mots, sinon « Autres ».
 */
fun aisleOf(title: String, tag: Aisle?, memory: Map<String, Aisle>): Aisle =
    tag ?: memory[itemKey(title)] ?: guessAisle(title) ?: Aisle.OTHER
