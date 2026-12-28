/*
 * Le découpage quantité / unité / nom est adapté de Harry Popote
 * (https://github.com/auborddulit/harry-popote), fichier
 * app/src/main/java/de/lukasneugebauer/nextcloudcookbook/shopping/domain/ShoppingListBuilder.kt.
 * Copyright (c) 2021 Lukas Neugebauer. Licence MIT : texte dans NOTICE.md,
 * à la racine du dépôt.
 * SPDX-License-Identifier: MIT
 *
 * Changements pour Task Norris : seul le nom de l'article est gardé ; ajout des
 * intervalles (« 2-3 »), de la forme « Nom : quantités » et de quelques
 * contenants ; « noix » n'est plus une unité.
 */
package io.github.auborddulit.tasknorris.domain.aisle

import java.text.Normalizer
import java.util.Locale

private const val NUMBER = """\d+\s*[½¼¾⅓⅔⅛]|\d+\s+\d+\s*/\s*\d+|\d+\s*/\s*\d+|\d+(?:[.,]\d+)?|[½¼¾⅓⅔⅛]"""

private val AMOUNT = Regex("""^\s*(?:$NUMBER)""")

/** La seconde borne de « 2-3 oignons » ou « 2 à 3 oignons ». */
private val RANGE_END = Regex("""^\s*(?:-|–|à|a|to|ou|or)\s*(?:$NUMBER)""", RegexOption.IGNORE_CASE)

/** « 6x oeufs » et « Oeufs x6 ». */
private val TIMES_BEFORE = Regex("""^\s*[x×](?![\p{L}])""", RegexOption.IGNORE_CASE)
private val TIMES_AFTER = Regex("""\s+[x×]\s*\d+\s*$""", RegexOption.IGNORE_CASE)

private val CONNECTOR = Regex("""^(?:de |d'|d’|des |du |of )""", RegexOption.IGNORE_CASE)
private val REMARKS = Regex("""\([^)]*\)""")

/** « Levure chimique : 1 sachet + 10 g » : des quantités après les deux-points. */
private val NAME_THEN_AMOUNTS = Regex("""^(.*?\p{L}.*?)\s*:\s*(?:$NUMBER).*$""")

/** Les plus longs d'abord, pour que « cl » ne soit pas lu « c ». */
private val UNITS: List<Regex> = listOf(
    "kilogrammes?|kilos?|kg",
    "milligrammes?|mg",
    "grammes?|grams?|gr|g",
    "millilitres?|milliliters?|ml",
    "centilitres?|centiliters?|cl",
    "décilitres?|decilitres?|deciliters?|dl",
    "litres?|liters?|l",
    "cuill[eè]res? à soupe|cuill[eè]res? a soupe|c\\. ?à ?s\\.?|c\\. ?a ?s\\.?|c\\. ?à soupe|càs|cas|cs|tablespoons?|tbsp",
    "cuill[eè]res? à café|cuill[eè]res? a cafe|c\\. ?à ?c\\.?|c\\. ?a ?c\\.?|c\\. ?à café|càc|cac|cc|teaspoons?|tsp",
    "sachets?|packets?|paquets?|packs?",
    "pincées?|pincees?|pinch(?:es)?",
    "gousses?|cloves?",
    "tranches?|slices?",
    "boîtes?|boites?|cans?|tins?",
    "pots?|jars?",
    "bottes?|bunch(?:es)?|bouquets?",
    "brins?|sprigs?",
    "feuilles?|leaves|leaf",
    "verres?|glass(?:es)?",
    "tasses?|cups?",
    "poignées?|poignees?|handfuls?",
    "branches?|stalks?",
    "bouteilles?|bottles?",
    "briques?|cartons?",
    "barquettes?|punnets?",
    "tablettes?|bars?",
    "rouleaux?|rolls? of",
).map { Regex("""^(?:$it)(?![\p{L}])""", RegexOption.IGNORE_CASE) }

/**
 * L'article seul, sans sa quantité : « 1,2 kg de pommes de terre » donne « pommes
 * de terre ». Il sert au tri alphabétique, à trouver le rayon et à retenir les
 * corrections. Le texte affiché ne change jamais.
 */
fun itemName(title: String): String {
    var text = title.replace(REMARKS, " ").trim()
    NAME_THEN_AMOUNTS.matchEntire(text)?.let { text = it.groupValues[1] }

    AMOUNT.find(text)?.let { amount ->
        var rest = text.substring(amount.range.last + 1)
        RANGE_END.find(rest)?.let { rest = rest.substring(it.range.last + 1) }
        TIMES_BEFORE.find(rest)?.let { rest = rest.substring(it.range.last + 1) }
        rest = rest.trimStart()
        UNITS.firstNotNullOfOrNull { it.find(rest) }?.let { unit ->
            val after = rest.substring(unit.range.last + 1).removePrefix(".").trim()
            // « 2 feuilles » tout court : l'unité est l'article.
            if (after.isNotEmpty()) rest = after
        }
        if (rest.isNotBlank()) text = rest.trim().replace(CONNECTOR, "")
    }

    return text.replace(TIMES_AFTER, "")
        .substringBefore(',')
        .trim()
        .lowercase(Locale.ROOT)
        .ifEmpty { title.trim().lowercase(Locale.ROOT) }
}

/** Sans majuscules ni accents, « œ » lu « oe », pour comparer. */
internal fun fold(text: String): String {
    val lower = text.lowercase(Locale.ROOT).replace("œ", "oe").replace("æ", "ae")
    return Normalizer.normalize(lower, Normalizer.Form.NFD)
        .filterNot { Character.getType(it) == Character.NON_SPACING_MARK.toInt() }
        .trim()
}

private val NOT_WORD = Regex("""[^\p{L}\p{N}]+""")

/**
 * Les mots comparables d'un texte : ponctuation et apostrophes (les deux formes)
 * séparent, et le pluriel en « s » ou « x » est retiré.
 */
internal fun words(text: String): List<String> =
    fold(text).split(NOT_WORD).filter { it.isNotEmpty() }.map { word ->
        if (word.length > 2 && (word.endsWith('s') || word.endsWith('x'))) word.dropLast(1) else word
    }

/** La clé d'un article : la même pour « 3 gousses d'ail » et « ail ». */
fun itemKey(title: String): String = words(itemName(title)).joinToString(" ")
