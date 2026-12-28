package io.github.auborddulit.tasknorris.domain.sync

import io.github.auborddulit.tasknorris.domain.ical.ICalParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodoCodecTest {

    private val now = 1_800_000_000_000L // 2027-01-15T08:00:00Z

    private fun ics(vararg lines: String, wrap: Boolean = true): String {
        val todo = listOf("BEGIN:VTODO") + lines + "END:VTODO"
        val all = if (wrap) listOf("BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Other//Client//EN") + todo + "END:VCALENDAR" else todo
        return all.joinToString("\r\n", postfix = "\r\n")
    }

    private fun fields(read: TodoRead): TodoFields = (read as TodoRead.Ok).fields

    private fun body(write: TodoWrite): String = (write as TodoWrite.Ok).body

    private fun todoOf(body: String) = ICalParser.parse(body).components("VTODO").single()

    // --- Lecture

    @Test
    fun `lit le titre, la case et l'UID`() {
        val read = fields(TodoCodec.read(ics("UID:abc", "SUMMARY:Acheter du pain\\, du lait", "STATUS:NEEDS-ACTION")))
        assertEquals(TodoFields(uid = "abc", title = "Acheter du pain, du lait", isDone = false, parentUid = null), read)
    }

    @Test
    fun `une tâche terminée ou annulée est cochée`() {
        assertTrue(fields(TodoCodec.read(ics("UID:a", "STATUS:COMPLETED"))).isDone)
        assertTrue(fields(TodoCodec.read(ics("UID:a", "STATUS:CANCELLED"))).isDone)
        assertFalse(fields(TodoCodec.read(ics("UID:a", "STATUS:IN-PROCESS"))).isDone)
        assertFalse(fields(TodoCodec.read(ics("UID:a"))).isDone)
    }

    @Test
    fun `lit la tâche mère, RELTYPE absent voulant dire PARENT`() {
        assertEquals("mere", fields(TodoCodec.read(ics("UID:a", "RELATED-TO:mere"))).parentUid)
        assertEquals("mere", fields(TodoCodec.read(ics("UID:a", "RELATED-TO;RELTYPE=PARENT:mere"))).parentUid)
        assertNull(fields(TodoCodec.read(ics("UID:a", "RELATED-TO;RELTYPE=SIBLING:soeur"))).parentUid)
    }

    @Test
    fun `reconnaît une tâche récurrente`() {
        assertTrue(fields(TodoCodec.read(ics("UID:a", "RRULE:FREQ=DAILY"))).isRecurring)
        assertTrue(fields(TodoCodec.read(ics("UID:a", "RECURRENCE-ID:20270101T080000Z"))).isRecurring)
        assertFalse(fields(TodoCodec.read(ics("UID:a", "DUE:20270101T080000Z"))).isRecurring)
    }

    @Test
    fun `une série et ses occurrences modifiées donnent la tâche de la série`() {
        val body = listOf(
            "BEGIN:VCALENDAR", "VERSION:2.0",
            "BEGIN:VTODO", "UID:a", "RECURRENCE-ID:20270102T080000Z", "SUMMARY:Occurrence", "STATUS:COMPLETED", "END:VTODO",
            "BEGIN:VTODO", "UID:a", "RRULE:FREQ=DAILY", "SUMMARY:Série", "END:VTODO",
            "END:VCALENDAR",
        ).joinToString("\r\n")
        val read = fields(TodoCodec.read(body))
        assertEquals("Série", read.title)
        assertFalse(read.isDone)
        assertTrue(read.isRecurring)
    }

    @Test
    fun `reconnaît une tâche confidentielle`() {
        assertTrue(fields(TodoCodec.read(ics("UID:a", "CLASS:CONFIDENTIAL"))).isConfidential)
        assertFalse(fields(TodoCodec.read(ics("UID:a", "CLASS:PRIVATE"))).isConfidential)
    }

    @Test
    fun `refuse un fichier sans tâche, sans UID ou avec deux UID`() {
        assertEquals(
            TodoRead.Unreadable("contains no VTODO"),
            TodoCodec.read("BEGIN:VCALENDAR\r\nBEGIN:VEVENT\r\nUID:e\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n"),
        )
        assertEquals(TodoRead.Unreadable("a component has no UID"), TodoCodec.read(ics("SUMMARY:Sans UID")))
        val two = listOf(
            "BEGIN:VCALENDAR",
            "BEGIN:VTODO", "UID:a", "END:VTODO",
            "BEGIN:VTODO", "UID:b", "END:VTODO",
            "END:VCALENDAR",
        ).joinToString("\r\n")
        assertEquals(TodoRead.Unreadable("holds more than one UID"), TodoCodec.read(two))
        assertEquals(TodoRead.Unreadable("contains no VTODO"), TodoCodec.read("n'importe quoi"))
    }

    // --- Création

    @Test
    fun `une tâche créée ici porte le minimum utile`() {
        val written = body(TodoCodec.write(null, TodoFields("u1", "Pain; lait", isDone = false, parentUid = null), now))
        val calendar = ICalParser.parse(written)
        assertEquals("2.0", calendar.property("VERSION")?.value)
        assertEquals(TodoCodec.PRODUCT_ID, calendar.property("PRODID")?.value)
        val todo = calendar.components("VTODO").single()
        assertEquals("u1", todo.property("UID")?.value)
        assertEquals("Pain\\; lait", todo.property("SUMMARY")?.value)
        assertEquals("NEEDS-ACTION", todo.property("STATUS")?.value)
        assertEquals("20270115T080000Z", todo.property("DTSTAMP")?.value)
        assertEquals("20270115T080000Z", todo.property("CREATED")?.value)
        assertEquals("0", todo.property("SEQUENCE")?.value)
        assertNull(todo.property("COMPLETED"))
        assertNull(todo.property("RELATED-TO"))
        // Ce qui est écrit se relit à l'identique.
        assertEquals(TodoFields("u1", "Pain; lait", isDone = false, parentUid = null), fields(TodoCodec.read(written)))
    }

    @Test
    fun `une sous-tâche cochée créée ici porte sa mère et sa date de fin`() {
        val written = body(TodoCodec.write(null, TodoFields("u2", "Fait", isDone = true, parentUid = "mere"), now))
        val todo = todoOf(written)
        assertEquals("COMPLETED", todo.property("STATUS")?.value)
        assertEquals("100", todo.property("PERCENT-COMPLETE")?.value)
        assertEquals("20270115T080000Z", todo.property("COMPLETED")?.value)
        assertEquals("mere", todo.property("RELATED-TO")?.value)
        assertEquals("PARENT", todo.property("RELATED-TO")?.param("RELTYPE"))
    }

    // --- Mise à jour

    private val rich = listOf(
        "BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Nextcloud Tasks//EN",
        "BEGIN:VTIMEZONE", "TZID:Europe/Brussels", "END:VTIMEZONE",
        "BEGIN:VTODO",
        "UID:abc",
        "DTSTAMP:20260101T000000Z",
        "LAST-MODIFIED:20260101T000000Z",
        "SEQUENCE:4",
        "SUMMARY;LANGUAGE=fr:Ancien titre",
        "DESCRIPTION:Une note\\, avec une virgule",
        "DUE;TZID=Europe/Brussels:20270301T090000",
        "CATEGORIES:Courses,Maison",
        "X-APPLE-SORT-ORDER:42",
        "STATUS:NEEDS-ACTION",
        "BEGIN:VALARM", "ACTION:DISPLAY", "TRIGGER:-PT15M", "END:VALARM",
        "END:VTODO",
        "END:VCALENDAR",
    ).joinToString("\r\n", postfix = "\r\n")

    @Test
    fun `renommer garde tout le reste du fichier`() {
        val written = body(TodoCodec.write(rich, TodoFields("abc", "Nouveau titre", isDone = false, parentUid = null), now))
        val calendar = ICalParser.parse(written)
        assertEquals("-//Nextcloud Tasks//EN", calendar.property("PRODID")?.value)
        assertEquals(1, calendar.components("VTIMEZONE").size)
        val todo = calendar.components("VTODO").single()
        assertEquals("Nouveau titre", todo.property("SUMMARY")?.value)
        assertEquals("fr", todo.property("SUMMARY")?.param("LANGUAGE"))
        assertEquals("Une note\\, avec une virgule", todo.property("DESCRIPTION")?.value)
        assertEquals("20270301T090000", todo.property("DUE")?.value)
        assertEquals("Europe/Brussels", todo.property("DUE")?.param("TZID"))
        assertEquals("Courses,Maison", todo.property("CATEGORIES")?.value)
        assertEquals("42", todo.property("X-APPLE-SORT-ORDER")?.value)
        assertEquals("NEEDS-ACTION", todo.property("STATUS")?.value)
        assertEquals(1, todo.components("VALARM").size)
        // Ce que toute mise à jour change.
        assertEquals("20270115T080000Z", todo.property("DTSTAMP")?.value)
        assertEquals("20270115T080000Z", todo.property("LAST-MODIFIED")?.value)
        assertEquals("5", todo.property("SEQUENCE")?.value)
        assertEquals(1, todo.properties("DTSTAMP").size)
    }

    @Test
    fun `cocher écrit terminée, 100 pour cent et la date de fin`() {
        val todo = todoOf(body(TodoCodec.write(rich, TodoFields("abc", "Ancien titre", isDone = true, parentUid = null), now)))
        assertEquals("COMPLETED", todo.property("STATUS")?.value)
        assertEquals("100", todo.property("PERCENT-COMPLETE")?.value)
        assertEquals("20270115T080000Z", todo.property("COMPLETED")?.value)
        assertEquals("Ancien titre", todo.property("SUMMARY")?.value)
    }

    @Test
    fun `décocher retire l'avancement et la date de fin`() {
        val done = ics("UID:a", "SUMMARY:T", "STATUS:COMPLETED", "PERCENT-COMPLETE:100", "COMPLETED:20260101T000000Z")
        val todo = todoOf(body(TodoCodec.write(done, TodoFields("a", "T", isDone = false, parentUid = null), now)))
        assertEquals("NEEDS-ACTION", todo.property("STATUS")?.value)
        assertNull(todo.property("PERCENT-COMPLETE"))
        assertNull(todo.property("COMPLETED"))
    }

    @Test
    fun `une tâche annulée qui reste cochée garde son état`() {
        val cancelled = ics("UID:a", "SUMMARY:T", "STATUS:CANCELLED")
        val todo = todoOf(body(TodoCodec.write(cancelled, TodoFields("a", "Renommée", isDone = true, parentUid = null), now)))
        assertEquals("CANCELLED", todo.property("STATUS")?.value)
        assertNull(todo.property("COMPLETED"))
    }

    @Test
    fun `détacher une sous-tâche retire le lien vers sa mère et lui seul`() {
        val child = ics("UID:a", "SUMMARY:T", "RELATED-TO:mere", "RELATED-TO;RELTYPE=SIBLING:soeur")
        val todo = todoOf(body(TodoCodec.write(child, TodoFields("a", "T", isDone = false, parentUid = null), now)))
        assertEquals(listOf("soeur"), todo.properties("RELATED-TO").map { it.value })
    }

    @Test
    fun `SEQUENCE n'augmente pas quand un autre organise la tâche, ni à la création`() {
        val organised = ics("UID:a", "SUMMARY:T", "SEQUENCE:2", "ORGANIZER:mailto:chef@example.com")
        val todo = todoOf(body(TodoCodec.write(organised, TodoFields("a", "U", isDone = false, parentUid = null), now)))
        assertEquals("2", todo.property("SEQUENCE")?.value)

        val moved = ics("UID:a", "SUMMARY:T", "SEQUENCE:2")
        val created = todoOf(
            body(TodoCodec.write(moved, TodoFields("a", "T", isDone = false, parentUid = null), now, bumpSequence = false)),
        )
        assertEquals("2", created.property("SEQUENCE")?.value)
    }

    @Test
    fun `seule la série est modifiée, pas ses occurrences`() {
        val series = listOf(
            "BEGIN:VCALENDAR", "VERSION:2.0",
            "BEGIN:VTODO", "UID:a", "RRULE:FREQ=DAILY", "SUMMARY:Série", "END:VTODO",
            "BEGIN:VTODO", "UID:a", "RECURRENCE-ID:20270102T080000Z", "SUMMARY:Occurrence", "END:VTODO",
            "END:VCALENDAR",
        ).joinToString("\r\n")
        val written = body(TodoCodec.write(series, TodoFields("a", "Renommée", isDone = false, parentUid = null), now))
        val todos = ICalParser.parse(written).components("VTODO")
        assertEquals(listOf("Renommée", "Occurrence"), todos.map { it.property("SUMMARY")?.value })
    }

    @Test
    fun `refuse d'envoyer un message d'invitation, un mélange ou un autre UID`() {
        val itip = "BEGIN:VCALENDAR\r\nMETHOD:REQUEST\r\nBEGIN:VTODO\r\nUID:a\r\nEND:VTODO\r\nEND:VCALENDAR\r\n"
        val fields = TodoFields("a", "T", isDone = false, parentUid = null)
        assertTrue(TodoCodec.write(itip, fields, now) is TodoWrite.Rejected)

        val mixed = "BEGIN:VCALENDAR\r\nBEGIN:VTODO\r\nUID:a\r\nEND:VTODO\r\nBEGIN:VEVENT\r\nUID:a\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n"
        assertEquals(TodoWrite.Rejected("mixes VTODO with VEVENT"), TodoCodec.write(mixed, fields, now))

        assertTrue(TodoCodec.write(ics("UID:autre"), fields, now) is TodoWrite.Rejected)
        assertEquals(TodoWrite.Rejected("contains no VTODO"), TodoCodec.write("vide", fields, now))
    }

    @Test
    fun `uidOf lit l'UID sans rien exiger d'autre`() {
        assertEquals("abc", TodoCodec.uidOf(ics("UID:abc")))
        assertNull(TodoCodec.uidOf("rien"))
    }

    // --- Étiquette de rayon

    private fun categories(body: String) = todoOf(body).properties("CATEGORIES").map { it.value }

    private fun aisled(body: String, tag: String?) = body(TodoCodec.write(body, fields(TodoCodec.read(body)).copy(aisleTag = tag), now))

    @Test
    fun `l'étiquette de rayon se lit en français comme en anglais, la première gagne`() {
        assertEquals("Surgelés", fields(TodoCodec.read(ics("UID:a", "CATEGORIES:Courses,Surgelés,Drinks"))).aisleTag)
        assertEquals("Dairy and eggs", fields(TodoCodec.read(ics("UID:a", "CATEGORIES:Maison", "CATEGORIES:Dairy and eggs"))).aisleTag)
        assertNull(fields(TodoCodec.read(ics("UID:a", "CATEGORIES:Courses,Maison"))).aisleTag)
        // Une virgule échappée ne sépare pas les étiquettes.
        assertNull(fields(TodoCodec.read(ics("UID:a", "CATEGORIES:Noël\\, Boissons"))).aisleTag)
    }

    @Test
    fun `corriger un rayon remplace l'ancienne étiquette et garde toutes les autres`() {
        val body = ics("UID:a", "SUMMARY:Lait", "CATEGORIES:Courses,Boissons,Noël\\, Pâques", "CATEGORIES:Drinks", "CATEGORIES:Maison")

        val written = aisled(body, "Crèmerie et œufs")

        assertEquals(listOf("Courses,Noël\\, Pâques,Crèmerie et œufs", "Maison"), categories(written))
        assertEquals("Crèmerie et œufs", fields(TodoCodec.read(written)).aisleTag)
    }

    @Test
    fun `un rayon s'ajoute à une tâche sans étiquette, et à une tâche neuve`() {
        assertEquals(listOf("Autres"), categories(aisled(ics("UID:a", "SUMMARY:Ficelle"), "Autres")))
        val created = body(TodoCodec.write(null, TodoFields("u", "Lait", isDone = false, parentUid = null, aisleTag = "Boissons"), now))
        assertEquals(listOf("Boissons"), categories(created))
    }

    @Test
    fun `sans correction, les étiquettes ne sont pas touchées`() {
        val body = ics("UID:a", "SUMMARY:Lait", "CATEGORIES:Drinks,Courses")
        assertEquals(listOf("Drinks,Courses"), categories(aisled(body, null)))
        // Le même rayon dans l'autre langue n'est pas une correction.
        assertEquals(listOf("Drinks,Courses"), categories(aisled(body, "Boissons")))
    }
}
