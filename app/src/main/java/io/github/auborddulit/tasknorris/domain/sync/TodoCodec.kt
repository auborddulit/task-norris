/*
 * Adapté d'Agendula (https://codeberg.org/jlmakiola/agendula), fichiers
 * app/src/main/java/de/jeanlucmakiola/agendula/data/tasks/ical/VTodoMapper.kt,
 * CalendarResource.kt et ResourceValidator.kt.
 * Copyright (c) 2026 Jean-Luc Makiola. Licence MIT : texte dans NOTICE.md,
 * à la racine du dépôt.
 * SPDX-License-Identifier: MIT
 *
 * Changements pour Task Norris : Agendula traduit chaque propriété du VTODO en
 * colonnes et garde le reste à part. Task Norris ne montre que le texte et la
 * case : il garde le fichier iCalendar du serveur tel quel et n'y corrige que ce
 * que l'utilisateur a changé. Les règles reprises : lecture de STATUS et de
 * RELATED-TO, ce qu'une tâche cochée écrit, SEQUENCE, et les refus avant envoi.
 * Task Norris ajoute l'étiquette de rayon (`CATEGORIES`).
 */
package io.github.auborddulit.tasknorris.domain.sync

import io.github.auborddulit.tasknorris.domain.aisle.Aisle

import io.github.auborddulit.tasknorris.domain.ical.ICalComponent
import io.github.auborddulit.tasknorris.domain.ical.ICalParam
import io.github.auborddulit.tasknorris.domain.ical.ICalParser
import io.github.auborddulit.tasknorris.domain.ical.ICalProperty
import io.github.auborddulit.tasknorris.domain.ical.ICalSerializer
import io.github.auborddulit.tasknorris.domain.ical.ICalText

/** Ce que Task Norris lit d'une ressource CalDAV (un fichier `.ics` de tâche). */
data class TodoFields(
    val uid: String,
    val title: String,
    /** Terminée ou annulée. */
    val isDone: Boolean,
    /** UID de la tâche mère (`RELATED-TO`), si c'est une sous-tâche. */
    val parentUid: String?,
    /** Série récurrente, ou fichier portant des occurrences modifiées. */
    val isRecurring: Boolean = false,
    /** `CLASS:CONFIDENTIAL`. */
    val isConfidential: Boolean = false,
    /** L'étiquette de rayon (`CATEGORIES`), telle qu'elle est écrite dans le fichier. */
    val aisleTag: String? = null,
)

sealed interface TodoRead {
    data class Ok(val fields: TodoFields) : TodoRead

    /** Le fichier ne peut pas devenir une tâche ; [reason] va dans le rapport de synchro. */
    data class Unreadable(val reason: String) : TodoRead
}

sealed interface TodoWrite {
    data class Ok(val body: String) : TodoWrite

    /** Le fichier serait refusé par le serveur : inutile de l'envoyer. */
    data class Rejected(val reason: String) : TodoWrite
}

/** Traduction entre une tâche de Task Norris et un fichier iCalendar (VTODO). */
object TodoCodec {

    const val PRODUCT_ID = "-//auborddulit//Task Norris//FR"
    private const val VERSION = "2.0"
    private const val CATEGORIES = "CATEGORIES"

    fun read(body: String): TodoRead {
        val todos = runCatching { todosIn(calendarsIn(body)) }
            .getOrElse { return TodoRead.Unreadable("unreadable iCalendar: $it") }
        if (todos.isEmpty()) return TodoRead.Unreadable("contains no VTODO")

        val uids = todos.map { it.property("UID")?.value?.trim().orEmpty() }
        if (uids.any { it.isEmpty() }) return TodoRead.Unreadable("a component has no UID")
        // RFC 4791 §4.1: one resource, one UID.
        val uid = uids.distinct().singleOrNull() ?: return TodoRead.Unreadable("holds more than one UID")

        val master = masterOf(todos)
        return TodoRead.Ok(
            TodoFields(
                uid = uid,
                title = titleOf(master),
                isDone = isDone(master),
                parentUid = parentUidOf(master),
                isRecurring = todos.size > 1 ||
                    master.property("RECURRENCE-ID") != null ||
                    master.property("RRULE") != null ||
                    master.property("RDATE") != null,
                isConfidential = master.property("CLASS")?.value?.trim().equals("CONFIDENTIAL", ignoreCase = true),
                aisleTag = aisleTagIn(master),
            ),
        )
    }

    /** L'UID d'un fichier, ou `null` s'il n'en a pas de lisible. */
    fun uidOf(body: String): String? = runCatching {
        todosIn(calendarsIn(body)).firstNotNullOfOrNull { it.property("UID")?.value?.trim() }
    }.getOrNull()

    /** L'étiquette de rayon d'un fichier, ou `null`. */
    fun aisleTagOf(body: String): String? = runCatching {
        aisleTagIn(masterOf(todosIn(calendarsIn(body))))
    }.getOrNull()

    /**
     * Le fichier à envoyer pour [fields].
     *
     * [body] est le fichier connu du serveur, ou `null` pour une tâche créée ici.
     * Seules les propriétés que Task Norris a changées sont réécrites : les dates,
     * rappels, notes, autres étiquettes et propriétés inconnues restent à l'octet près.
     * [bumpSequence] : une mise à jour augmente `SEQUENCE`, sauf si un autre que
     * nous organise la tâche (`ORGANIZER`).
     */
    fun write(body: String?, fields: TodoFields, nowMillis: Long, bumpSequence: Boolean = true): TodoWrite {
        if (body == null) return TodoWrite.Ok(ICalSerializer.serialize(newCalendar(fields, nowMillis)))

        val calendar = runCatching { calendarsIn(body).firstOrNull { it.components("VTODO").isNotEmpty() } }
            .getOrNull() ?: return TodoWrite.Rejected("contains no VTODO")
        validate(calendar, fields.uid)?.let { return TodoWrite.Rejected(it) }

        val master = masterOf(calendar.components("VTODO"))
        val patched = patch(master, fields, nowMillis, bumpSequence)
        val components = calendar.components.map { if (it === master) patched else it }
        return TodoWrite.Ok(ICalSerializer.serialize(calendar.copy(components = components)))
    }

    /** `null` quand [calendar] peut partir. Chaque règle est un refus réel de serveur. */
    private fun validate(calendar: ICalComponent, expectedUid: String): String? {
        // An object carrying METHOD is an iTIP *message*, not calendar data.
        calendar.property("METHOD")?.let {
            return "carries METHOD:${it.value}, which makes it a scheduling message"
        }
        // RFC 4791 §4.1 allows only one component type per resource.
        val foreign = calendar.components
            .map { it.name.uppercase() }
            .filterNot { it == "VTODO" || it == "VTIMEZONE" }
            .distinct()
        if (foreign.isNotEmpty()) return "mixes VTODO with ${foreign.joinToString(", ")}"

        val uids = calendar.components("VTODO").map { it.property("UID")?.value?.trim().orEmpty() }.distinct()
        if (uids.size > 1) return "holds ${uids.size} different UIDs"
        if (uids.single().isBlank()) return "has no UID"
        if (uids.single() != expectedUid) return "does not hold the task it is stored for"
        return null
    }

    private fun newCalendar(fields: TodoFields, nowMillis: Long): ICalComponent {
        val now = ICalText.formatUtc(nowMillis)
        val properties = buildList {
            add(ICalProperty("UID", value = fields.uid))
            add(ICalProperty("DTSTAMP", value = now))
            add(ICalProperty("SEQUENCE", value = "0"))
            add(ICalProperty("SUMMARY", value = ICalText.escapeText(fields.title)))
            addAll(completion(fields.isDone, now))
            add(ICalProperty("CREATED", value = now))
            add(ICalProperty("LAST-MODIFIED", value = now))
            fields.parentUid?.let { add(parentProperty(it)) }
            fields.aisleTag?.let { add(ICalProperty(CATEGORIES, value = ICalText.escapeText(it))) }
        }
        return ICalComponent(
            name = "VCALENDAR",
            properties = listOf(
                ICalProperty("VERSION", value = VERSION),
                ICalProperty("PRODID", value = PRODUCT_ID),
            ),
            components = listOf(ICalComponent("VTODO", properties)),
        )
    }

    private fun patch(todo: ICalComponent, fields: TodoFields, nowMillis: Long, bumpSequence: Boolean): ICalComponent {
        val now = ICalText.formatUtc(nowMillis)
        var properties = todo.properties

        if (titleOf(todo) != fields.title) {
            properties = properties.with("SUMMARY", ICalText.escapeText(fields.title), keepParams = true)
        }
        if (isDone(todo) != fields.isDone) {
            properties = properties.without("STATUS", "PERCENT-COMPLETE", "COMPLETED") + completion(fields.isDone, now)
        }
        if (parentUidOf(todo) != fields.parentUid) {
            properties = properties.filterNot { it.isParentLink() }
            fields.parentUid?.let { properties = properties + parentProperty(it) }
        }
        // Une étiquette de rayon se remplace, elle ne se retire pas : sans rayon ici,
        // celle du fichier reste.
        val aisle = Aisle.fromTag(fields.aisleTag)
        if (aisle != null && aisle != Aisle.fromTag(aisleTagIn(todo))) {
            properties = properties.withAisleTag(fields.aisleTag.orEmpty())
        }

        properties = properties.with("DTSTAMP", now).with("LAST-MODIFIED", now)
        // RFC 5545 §3.8.7.4 : seul l'organisateur révise SEQUENCE.
        if (bumpSequence && todo.property("ORGANIZER") == null) {
            val sequence = todo.property("SEQUENCE")?.value?.trim()?.toIntOrNull()?.takeIf { it >= 0 } ?: 0
            properties = properties.with("SEQUENCE", (sequence + 1).toString())
        }
        return todo.copy(properties = properties)
    }

    /**
     * Ce qu'une case écrit. Cochée : terminée à 100 %, à l'instant donné, en UTC
     * (§3.8.2.1). Décochée : à faire, sans avancement ni date de fin.
     */
    private fun completion(done: Boolean, now: String): List<ICalProperty> =
        if (done) {
            listOf(
                ICalProperty("STATUS", value = "COMPLETED"),
                ICalProperty("PERCENT-COMPLETE", value = "100"),
                ICalProperty("COMPLETED", value = now),
            )
        } else {
            listOf(ICalProperty("STATUS", value = "NEEDS-ACTION"))
        }

    /** Les étiquettes d'une propriété, encore échappées : seule une virgule nue les sépare. */
    private fun rawCategories(value: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var escaped = false
        for (c in value) {
            if (c == ',' && !escaped) {
                out += current.toString()
                current.clear()
            } else {
                current.append(c)
                escaped = c == '\\' && !escaped
            }
        }
        out += current.toString()
        return out
    }

    private fun isAisleTag(raw: String): Boolean = Aisle.fromTag(ICalText.unescapeText(raw)) != null

    /** La première étiquette qui nomme un rayon, en français ou en anglais. */
    private fun aisleTagIn(todo: ICalComponent): String? =
        todo.properties(CATEGORIES)
            .flatMap { rawCategories(it.value) }
            .firstOrNull(::isAisleTag)
            ?.let { ICalText.unescapeText(it).trim() }

    /**
     * Retire les étiquettes de rayon de toutes les propriétés `CATEGORIES` et
     * ajoute [tag] à la première. Les autres étiquettes restent telles quelles.
     */
    private fun List<ICalProperty>.withAisleTag(tag: String): List<ICalProperty> {
        val escaped = ICalText.escapeText(tag)
        var placed = false
        val out = mapNotNull { property ->
            if (!property.name.equals(CATEGORIES, ignoreCase = true)) return@mapNotNull property
            val raw = rawCategories(property.value)
            val others = raw.filterNot(::isAisleTag).filter { it.isNotEmpty() }
            val values = if (placed) others else others + escaped
            placed = true
            when {
                values == raw -> property
                values.isEmpty() -> null
                else -> property.copy(value = values.joinToString(","))
            }
        }
        return if (placed) out else out + ICalProperty(CATEGORIES, value = escaped)
    }

    private fun parentProperty(parentUid: String) =
        ICalProperty("RELATED-TO", listOf(ICalParam("RELTYPE", "PARENT")), parentUid)

    private fun calendarsIn(body: String): List<ICalComponent> =
        ICalParser.parseAll(body).filter { it.name.equals("VCALENDAR", ignoreCase = true) }

    private fun todosIn(calendars: List<ICalComponent>): List<ICalComponent> =
        calendars.flatMap { it.components("VTODO") }

    /** La tâche elle-même : le composant sans `RECURRENCE-ID`, sinon le premier. */
    private fun masterOf(todos: List<ICalComponent>): ICalComponent =
        todos.firstOrNull { it.property("RECURRENCE-ID") == null } ?: todos.first()

    private fun titleOf(todo: ICalComponent): String =
        todo.property("SUMMARY")?.value?.let(ICalText::unescapeText).orEmpty()

    private fun isDone(todo: ICalComponent): Boolean =
        when (todo.property("STATUS")?.value?.trim()?.uppercase()) {
            "COMPLETED", "CANCELLED" -> true
            else -> false
        }

    // RELTYPE defaults to PARENT (§3.2.15): the *referencing* component is the
    // subordinate one, so this points at our parent.
    private fun ICalProperty.isParentLink(): Boolean =
        name.equals("RELATED-TO", ignoreCase = true) &&
            (param("RELTYPE") ?: "PARENT").equals("PARENT", ignoreCase = true)

    private fun parentUidOf(todo: ICalComponent): String? =
        todo.properties.firstOrNull { it.isParentLink() }?.value?.trim()?.takeIf { it.isNotEmpty() }

    private fun List<ICalProperty>.without(vararg names: String): List<ICalProperty> =
        filterNot { property -> names.any { property.name.equals(it, ignoreCase = true) } }

    /** Remplace la première propriété [name] sur place, retire ses doublons, ou l'ajoute à la fin. */
    private fun List<ICalProperty>.with(name: String, value: String, keepParams: Boolean = false): List<ICalProperty> {
        var placed = false
        val out = mapNotNull { property ->
            when {
                !property.name.equals(name, ignoreCase = true) -> property
                placed -> null
                else -> {
                    placed = true
                    ICalProperty(property.name, if (keepParams) property.params else emptyList(), value)
                }
            }
        }
        return if (placed) out else out + ICalProperty(name, value = value)
    }
}
