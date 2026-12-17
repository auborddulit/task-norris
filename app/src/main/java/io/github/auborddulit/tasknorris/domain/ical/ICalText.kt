/*
 * Repris d'Agendula (https://codeberg.org/jlmakiola/agendula), fichier
 * app/src/main/java/de/jeanlucmakiola/agendula/domain/ical/ICalValues.kt.
 * Copyright (c) 2026 Jean-Luc Makiola. Licence MIT : texte dans NOTICE.md,
 * à la racine du dépôt.
 * SPDX-License-Identifier: MIT
 *
 * Changements pour Task Norris : le nom du paquet et de l'objet ; seules les
 * fonctions utiles ici sont gardées (texte et date-heure UTC), et l'heure est
 * donnée en millisecondes.
 */
package io.github.auborddulit.tasknorris.domain.ical

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Value-level codecs: RFC 5545 TEXT escaping and the UTC DATE-TIME form. */
object ICalText {

    private val DATE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    /**
     * RFC 5545 §3.3.11. Note the asymmetry with [unescapeText]: a literal colon
     * needs no escape in a property value, and escaping it is a common bug that
     * other clients then have to undo.
     */
    fun escapeText(value: String): String = value
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\r\n", "\\n")
        .replace("\n", "\\n")
        .replace("\r", "\\n")

    fun unescapeText(value: String): String {
        val out = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                when (val next = value[i + 1]) {
                    'n', 'N' -> out.append('\n')
                    '\\', ';', ',' -> out.append(next)
                    // An unknown escape is left as it was found; inventing a
                    // meaning for it would corrupt the value on write-back.
                    else -> out.append(c).append(next)
                }
                i += 2
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }

    /** `20260904T080000Z`. */
    fun formatUtc(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(ZoneOffset.UTC).format(DATE_TIME) + "Z"
}
