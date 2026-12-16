package io.github.auborddulit.tasknorris.domain

import java.text.Normalizer
import java.util.Locale

/** Nombre de textes gardés par liste dans l'historique des suggestions. */
const val HISTORY_MAX = 200

/** Nombre de suggestions affichées au-dessus du champ d'ajout. */
const val SUGGESTIONS_MAX = 3

/**
 * Une suggestion. [checkedTask] : l'élément coché qui porte ce texte ; le
 * toucher le décoche au lieu d'ajouter un doublon. [matchLength] : nombre de
 * caractères du début de [title] qui correspondent à la saisie (mis en gras).
 */
data class Suggestion(val title: String, val checkedTask: Task?, val matchLength: Int)

/**
 * Historique d'une liste après la saisie de [title] : le texte passe en tête,
 * sans doublon (majuscules ignorées), et on garde les [max] plus récents.
 */
fun recordInHistory(history: List<String>, title: String, max: Int = HISTORY_MAX): List<String> {
    val entry = historyEntry(title) ?: return history
    val key = entry.lowercase(Locale.ROOT)
    return (listOf(entry) + history.filter { it.lowercase(Locale.ROOT) != key }).take(max)
}

/** Texte tel qu'il est gardé : sur une seule ligne, sans espaces autour. Null s'il est vide. */
fun historyEntry(title: String): String? =
    title.lineSequence().map(String::trim).filter(String::isNotEmpty).joinToString(" ").takeIf { it.isNotEmpty() }

/**
 * Jusqu'à [SUGGESTIONS_MAX] textes qui commencent par [input], majuscules et
 * accents ignorés : d'abord l'historique (du plus récent au plus ancien), puis
 * les éléments cochés de la liste qui n'y sont pas. Les textes déjà à faire
 * dans la liste ne sont pas proposés.
 *
 * [tasks] : les tâches de la liste.
 */
fun suggestionsFor(input: String, history: List<String>, tasks: List<Task>): List<Suggestion> {
    val query = matchKey(input.trim())
    if (query.isEmpty()) return emptyList()
    val visible = tasks.filter { !it.isRecurring }
    val todoKeys = visible.filter { !it.isDone }.mapTo(HashSet()) { matchKey(it.title) }
    val checkedByKey = visible.filter { it.isDone }.sortedWith(TaskDisplayOrder).associateBy { matchKey(it.title) }
    val candidates = history + checkedByKey.values.mapNotNull { historyEntry(it.title) }
    val seen = HashSet<String>()
    val result = mutableListOf<Suggestion>()
    for (candidate in candidates) {
        val key = matchKey(candidate)
        if (key in todoKeys || !seen.add(key)) continue
        val length = matchPrefixLength(candidate, query) ?: continue
        result += Suggestion(candidate, checkedByKey[key], length)
        if (result.size == SUGGESTIONS_MAX) break
    }
    return result
}

/**
 * Nombre de caractères du début de [title] qui correspondent à [query] (déjà
 * passée par [matchKey]), ou null si [title] ne commence pas par [query].
 */
fun matchPrefixLength(title: String, query: String): Int? {
    if (query.isEmpty()) return 0
    val built = StringBuilder()
    for ((index, char) in title.withIndex()) {
        built.append(foldChar(char))
        if (built.length >= query.length) {
            if (!built.startsWith(query)) return null
            // Les accents écrits à part (caractères combinants) suivent leur lettre.
            var end = index + 1
            while (end < title.length && foldChar(title[end]).isEmpty()) end++
            return end
        }
        if (!query.startsWith(built)) return null
    }
    return null
}

/** Clé de comparaison : minuscules, sans accents, espaces réduits. */
fun matchKey(text: String): String =
    text.trim().split(Regex("\\s+")).joinToString(" ").map(::foldChar).joinToString("")

private fun foldChar(char: Char): String =
    Normalizer.normalize(char.toString(), Normalizer.Form.NFD)
        .lowercase(Locale.ROOT)
        .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
