package io.github.auborddulit.tasknorris.domain.sync

import at.bitfire.dav4jvm.exception.UnauthorizedException
import de.jeanlucmakiola.caldav.ChangeSet
import de.jeanlucmakiola.caldav.DeleteOutcome
import de.jeanlucmakiola.caldav.ETag
import de.jeanlucmakiola.caldav.FetchFailure
import de.jeanlucmakiola.caldav.FetchResult
import de.jeanlucmakiola.caldav.PutOutcome
import de.jeanlucmakiola.caldav.RemoteRef
import io.github.auborddulit.tasknorris.domain.ical.ICalParser
import io.github.auborddulit.tasknorris.fakes.FakeRemoteCalendar
import io.github.auborddulit.tasknorris.fakes.InMemorySyncStore
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Le moteur de synchro contre un faux serveur en mémoire. Les scénarios suivent
 * ceux d'Agendula (CollectionSyncerTest, IncrementalSyncTest), récrits pour le
 * stockage de Task Norris.
 */
class CollectionSyncerTest {

    private val listId = 7L
    private val now = 1_800_000_000_000L
    private val store = InMemorySyncStore()
    private val remote = FakeRemoteCalendar()
    private val quarantine = mutableMapOf<String, Int>()
    private val syncer = CollectionSyncer(store) { now }

    private fun list(token: String? = null, readOnly: Boolean = false) =
        SyncList(listId, "Courses", readOnly, token)

    private fun sync(token: String? = null, full: Boolean = true, readOnly: Boolean = false): SyncReport =
        syncer.sync(list(token, readOnly), remote, quarantine, fullReconciliationDue = full)

    private fun ics(uid: String, title: String, vararg extra: String): String =
        (listOf("BEGIN:VCALENDAR", "VERSION:2.0", "BEGIN:VTODO", "UID:$uid", "SUMMARY:$title") + extra +
            listOf("END:VTODO", "END:VCALENDAR")).joinToString("\r\n", postfix = "\r\n")

    /** Une tâche déjà synchronisée, des deux côtés. */
    private fun synced(uid: String, title: String, vararg extra: String, sorting: Long? = null): SyncRow {
        val name = "$uid.ics"
        remote.put(name, ics(uid, title, *extra))
        val row = SyncRow(
            listId = listId, uid = uid, href = remote.href(name), eTag = "e-$name",
            body = ics(uid, title, *extra), title = title, sorting = sorting,
        )
        return row.copy(id = store.insert(row))
    }

    private fun summaryOf(name: String): String? =
        ICalParser.parse(remote.body(name)!!).components("VTODO").single().property("SUMMARY")?.value

    // --- Téléchargement

    @Test
    fun `la première synchro télécharge tout et garde le curseur du serveur`() {
        remote.syncToken = "t1"
        remote.put("a.ics", ics("a", "Pain"))
        remote.put("b.ics", ics("b", "Lait", "STATUS:COMPLETED", "RELATED-TO:a"))

        val report = sync()

        assertEquals(2, report.downloaded)
        assertTrue(report.reconciledInFull)
        assertNull(report.failure)
        val a = store.byUid("a")!!
        assertEquals("Pain", a.title)
        assertEquals(remote.href("a.ics"), a.href)
        assertEquals("e-a.ics", a.eTag)
        assertFalse(a.isDirty)
        val b = store.byUid("b")!!
        assertTrue(b.isDone)
        assertEquals("a", b.parentUid)
        assertEquals(listOf<String?>("t1"), store.tokenWrites)
    }

    @Test
    fun `une tâche inchangée n'est pas retéléchargée, une tâche changée l'est et garde son ordre local`() {
        synced("a", "Pain", sorting = 3000)
        synced("b", "Lait", sorting = 1000)
        remote.put("b.ics", ics("b", "Lait entier"), eTag = "e-2")

        val report = sync()

        assertEquals(1, report.downloaded)
        assertEquals(listOf("LIST", "FETCH b.ics"), remote.log)
        val b = store.byUid("b")!!
        assertEquals("Lait entier", b.title)
        assertEquals(1000L, b.sorting)
        assertEquals("e-2", b.eTag)
    }

    @Test
    fun `un fichier illisible est compté et n'arrête pas la liste`() {
        remote.put("bad.ics", "BEGIN:VCALENDAR\r\nBEGIN:VEVENT\r\nUID:e\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n")
        remote.put("a.ics", ics("a", "Pain"))

        val report = sync()

        assertEquals(1, report.downloaded)
        assertNull(report.failure)
        assertEquals(listOf(QuarantinedResource(remote.href("bad.ics"), "contains no VTODO", 1)), report.quarantined)
        assertEquals(1, quarantine[Quarantine.key(listId, remote.href("bad.ics"))])
    }

    @Test
    fun `une tâche supprimée puis recréée à la même adresse remplace l'ancienne`() {
        synced("a", "Ancienne")
        remote.put("a.ics", ics("z", "Nouvelle"), eTag = "e-2")

        val report = sync()

        assertNull(store.byUid("a"))
        assertEquals("Nouvelle", store.byUid("z")!!.title)
        assertEquals(1, report.deletedLocally)
    }

    @Test
    fun `une tâche recréée sous un autre nom de fichier garde sa ligne et son ordre`() {
        val row = synced("a", "Pain", sorting = 2000)
        remote.resources.clear()
        remote.put("autre.ics", ics("a", "Pain"), eTag = "e-9")

        val report = sync()

        val after = store.byUid("a")!!
        assertEquals(row.id, after.id)
        assertEquals(remote.href("autre.ics"), after.href)
        assertEquals(2000L, after.sorting)
        assertEquals(0, report.deletedLocally)
        assertEquals(1, store.rows.size)
    }

    // --- Envoi

    @Test
    fun `une tâche créée ici est envoyée sous le nom de son UID`() {
        val id = store.insert(SyncRow(listId = listId, uid = "neuf", title = "Œufs", isDirty = true, sorting = 1000))

        val report = sync()

        assertEquals(1, report.uploaded)
        assertEquals("CREATE neuf.ics", remote.log.first())
        assertEquals("Œufs", summaryOf("neuf.ics"))
        val row = store.rows.single { it.id == id }
        assertFalse(row.isDirty)
        assertEquals(remote.href("neuf.ics"), row.href)
        assertEquals("e-neuf.ics", row.eTag)
        assertEquals(remote.body("neuf.ics"), row.body)
        // Elle vient d'être écrite : elle n'est ni retéléchargée ni balayée.
        assertEquals(0, report.downloaded)
        assertEquals(0, report.deletedLocally)
    }

    @Test
    fun `une modification part avec If-Match et garde les propriétés inconnues`() {
        val row = synced("a", "Pain", "X-AUTRE:42", "DUE:20270301T090000Z")
        store.edit(row.id) { it.copy(title = "Pain complet", isDone = true) }

        val report = sync()

        assertEquals(1, report.uploaded)
        assertEquals("UPDATE a.ics if-match=e-a.ics", remote.log.first())
        val todo = ICalParser.parse(remote.body("a.ics")!!).components("VTODO").single()
        assertEquals("Pain complet", todo.property("SUMMARY")?.value)
        assertEquals("COMPLETED", todo.property("STATUS")?.value)
        assertEquals("42", todo.property("X-AUTRE")?.value)
        assertEquals("20270301T090000Z", todo.property("DUE")?.value)
        assertEquals("1", todo.property("SEQUENCE")?.value)
        assertFalse(store.byUid("a")!!.isDirty)
        assertEquals(0, report.downloaded)
    }

    @Test
    fun `changer l'ordre seul n'envoie rien`() {
        val row = synced("a", "Pain")
        store.rows[0] = store.rows[0].copy(sorting = 5000)

        val report = sync()

        assertEquals(0, report.uploaded)
        assertEquals(listOf("LIST"), remote.log)
        assertEquals(5000L, store.rows.single { it.id == row.id }.sorting)
    }

    @Test
    fun `une modification faite pendant l'envoi reste à envoyer`() {
        val row = synced("a", "Pain")
        store.edit(row.id) { it.copy(title = "Pain complet") }
        store.beforeWrite = { store.edit(row.id) { it.copy(title = "Pain de seigle") } }

        sync()

        val after = store.byUid("a")!!
        assertTrue(after.isDirty)
        assertEquals("Pain de seigle", after.title)
        assertEquals("Pain complet", summaryOf("a.ics"))

        sync()
        assertEquals("Pain de seigle", summaryOf("a.ics"))
        assertFalse(store.byUid("a")!!.isDirty)
    }

    @Test
    fun `un nom déjà pris par la même tâche devient une mise à jour`() {
        // Un envoi précédent dont la réponse n'est jamais arrivée.
        remote.put("neuf.ics", ics("neuf", "Œufs"), eTag = "e-ancien")
        store.insert(SyncRow(listId = listId, uid = "neuf", title = "Œufs frais", isDirty = true))

        val report = sync()

        assertEquals(1, report.uploaded)
        assertEquals(
            listOf("CREATE neuf.ics", "FETCH neuf.ics", "FETCH neuf.ics", "UPDATE neuf.ics if-match=e-ancien"),
            remote.log.take(4),
        )
        assertEquals("Œufs frais", summaryOf("neuf.ics"))
        assertEquals(1, remote.resources.size)
    }

    @Test
    fun `un nom pris par une autre tâche fait choisir un autre nom`() {
        remote.put("neuf.ics", ics("intrus", "Autre chose"))
        store.insert(SyncRow(listId = listId, uid = "neuf", title = "Œufs", isDirty = true))

        val report = sync()

        assertEquals(1, report.uploaded)
        assertEquals(2, remote.resources.size)
        assertEquals("Autre chose", summaryOf("neuf.ics"))
        assertTrue(store.byUid("neuf")!!.href!!.endsWith(".ics"))
        assertFalse(store.byUid("neuf")!!.href == remote.href("neuf.ics"))
    }

    @Test
    fun `si la vérification d'un nom pris échoue, rien n'est écrasé ni dupliqué`() {
        remote.put("neuf.ics", ics("neuf", "Version du serveur"))
        store.insert(SyncRow(listId = listId, uid = "neuf", title = "Ma version", isDirty = true))
        var calls = 0
        remote.onFetch = { if (calls++ == 0) Result.failure(IllegalStateException("timeout")) else null }

        val report = sync()

        assertEquals(0, report.uploaded)
        assertEquals(1, remote.resources.size)
        val row = store.byUid("neuf")!!
        assertTrue(row.isDirty)
        assertEquals("Ma version", row.title)
        assertNull(row.href)
        // Ni compté comme échec : la prochaine synchro réessaie.
        assertTrue(quarantine.isEmpty())
    }

    @Test
    fun `une liste en lecture seule ne reçoit rien et garde la modification`() {
        val row = synced("a", "Pain")
        store.edit(row.id) { it.copy(title = "Pain complet") }
        remote.readOnly = true

        val report = sync()

        assertEquals(0, report.uploaded)
        assertEquals(listOf(listId to true), store.readOnlyWrites)
        assertTrue(store.byUid("a")!!.isDirty)
        assertEquals("Pain complet", store.byUid("a")!!.title)
        assertEquals("Pain", summaryOf("a.ics"))
        assertEquals("the collection is read-only", report.quarantined.single().reason)
    }

    @Test
    fun `une tâche confidentielle d'une liste partagée n'est pas renvoyée`() {
        val row = synced("a", "Secret", "CLASS:CONFIDENTIAL")
        store.rows[0] = store.rows[0].copy(isConfidential = true)
        store.edit(row.id) { it.copy(isDone = true) }
        remote.shared = true

        val report = sync()

        assertEquals(0, report.uploaded)
        assertFalse(remote.log.any { it.startsWith("UPDATE") })
        assertTrue(store.byUid("a")!!.isDirty)
    }

    @Test
    fun `un envoi refusé est compté, puis mis de côté au troisième refus`() {
        val row = synced("a", "Pain")
        store.edit(row.id) { it.copy(title = "Pain complet") }
        remote.onPut = { PutOutcome.Rejected(415, "Unsupported Media Type") }

        repeat(3) { sync() }
        assertEquals(3, quarantine[Quarantine.key(listId, remote.href("a.ics"))])
        val puts = remote.log.count { it.startsWith("UPDATE") }
        assertEquals(3, puts)

        val report = sync(full = false, token = null)
        assertEquals(puts, remote.log.count { it.startsWith("UPDATE") })
        assertNull(report.failure)
        assertTrue(store.byUid("a")!!.isDirty)
    }

    @Test
    fun `sans ETag connu, le moteur en demande un avant d'écrire`() {
        val row = synced("a", "Pain")
        store.rows[0] = store.rows[0].copy(eTag = null)
        store.edit(row.id) { it.copy(title = "Pain complet") }

        val report = sync()

        assertEquals(listOf("FETCH a.ics", "UPDATE a.ics if-match=e-a.ics"), remote.log.take(2))
        assertEquals(0, report.unconditionalWrites)
    }

    // --- Conflits

    @Test
    fun `conflit - le serveur gagne, la modification locale est abandonnée et signalée`() {
        val row = synced("a", "Pain")
        store.edit(row.id) { it.copy(title = "Ma version") }
        remote.put("a.ics", ics("a", "Version du serveur"), eTag = "e-serveur")

        val report = sync()

        assertEquals(0, report.uploaded)
        assertEquals(listOf(DiscardedEdit("a", "Ma version", DiscardedEdit.Cause.SERVER_NEWER)), report.discardedEdits)
        val after = store.byUid("a")!!
        assertEquals("Version du serveur", after.title)
        assertEquals("e-serveur", after.eTag)
        assertFalse(after.isDirty)
        assertEquals("Version du serveur", summaryOf("a.ics"))
    }

    @Test
    fun `conflit - si le téléchargement échoue, la modification locale n'est pas perdue`() {
        val row = synced("a", "Pain")
        store.edit(row.id) { it.copy(title = "Ma version") }
        remote.put("a.ics", ics("a", "Version du serveur"), eTag = "e-serveur")
        remote.fetchFailure = "connexion coupée"

        val report = sync()

        assertTrue(report.discardedEdits.isEmpty())
        assertNotNull(report.failure)
        val after = store.byUid("a")!!
        assertTrue(after.isDirty)
        assertEquals("Ma version", after.title)
    }

    @Test
    fun `une tâche modifiée ici mais supprimée sur le serveur disparaît et c'est signalé`() {
        val row = synced("a", "Pain")
        synced("b", "Lait")
        store.edit(row.id) { it.copy(title = "Pain complet") }
        remote.resources.remove(remote.href("a.ics"))

        val report = sync()

        assertNull(store.byUid("a"))
        assertEquals(listOf(DiscardedEdit("a", "Pain complet", DiscardedEdit.Cause.DELETED_ON_SERVER)), report.discardedEdits)
        assertEquals(1, report.deletedLocally)
        assertNotNull(store.byUid("b"))
    }

    // --- Suppressions

    @Test
    fun `une suppression locale part avec l'ETag connu`() {
        val row = synced("a", "Pain")
        synced("b", "Lait")
        store.edit(row.id) { it.copy(isDeleted = true) }

        val report = sync()

        assertEquals("DELETE a.ics if-match=e-a.ics", remote.log.first())
        assertEquals(1, report.deletedRemotely)
        assertNull(store.byUid("a"))
        assertNull(remote.body("a.ics"))
    }

    @Test
    fun `une suppression qui arrive après une modification du serveur est annulée et signalée`() {
        val row = synced("a", "Pain")
        store.edit(row.id) { it.copy(isDeleted = true) }
        remote.put("a.ics", ics("a", "Pain modifié ailleurs"), eTag = "e-serveur")

        val report = sync()

        assertEquals(0, report.deletedRemotely)
        assertEquals(listOf(DiscardedEdit("a", "Pain", DiscardedEdit.Cause.DELETE_LOST)), report.discardedEdits)
        val after = store.byUid("a")!!
        assertFalse(after.isDeleted)
        assertFalse(after.isDirty)
        assertEquals("Pain modifié ailleurs", after.title)
    }

    @Test
    fun `une tâche créée puis supprimée avant toute synchro ne demande rien au serveur`() {
        store.insert(SyncRow(listId = listId, uid = "x", title = "Éphémère", isDirty = true, isDeleted = true))

        val report = sync()

        assertTrue(store.rows.isEmpty())
        assertFalse(remote.log.any { it.startsWith("DELETE") || it.startsWith("CREATE") })
        assertEquals(0, report.deletedRemotely)
    }

    @Test
    fun `une tâche supprimée sur le serveur disparaît ici`() {
        synced("a", "Pain")
        synced("b", "Lait")
        remote.resources.remove(remote.href("a.ics"))

        val report = sync()

        assertEquals(1, report.deletedLocally)
        assertNull(store.byUid("a"))
        assertNotNull(store.byUid("b"))
        assertTrue(report.discardedEdits.isEmpty())
    }

    @Test
    fun `une liste vide côté serveur ne vide jamais le téléphone`() {
        synced("a", "Pain")
        synced("b", "Lait")
        remote.resources.clear()

        val report = sync()

        assertEquals(2, store.rows.size)
        assertEquals(0, report.deletedLocally)
        assertTrue(report.failure!!.contains("nothing was deleted"))
        // Le curseur n'est pas adopté sur une synchro qui n'a pas abouti.
        assertTrue(store.tokenWrites.isEmpty())
    }

    @Test
    fun `une suppression refusée est comptée, la tâche reste supprimée ici`() {
        val row = synced("a", "Pain")
        synced("b", "Lait")
        store.edit(row.id) { it.copy(isDeleted = true) }
        remote.onDelete = { DeleteOutcome.Rejected(403, "Forbidden") }

        val report = sync()

        assertTrue(store.byUid("a")!!.isDeleted)
        assertEquals(1, quarantine[Quarantine.key(listId, remote.href("a.ics"))])
        assertNull(report.failure)
    }

    // --- Pannes

    @Test
    fun `un mot de passe refusé est signalé comme tel`() {
        remote.stateFailure = UnauthorizedException("HTTP 401")

        val report = sync()

        assertTrue(report.authFailure)
        assertNotNull(report.failure)
        assertTrue(remote.log.isEmpty())
    }

    @Test
    fun `un serveur injoignable ne touche à rien`() {
        val row = synced("a", "Pain")
        store.edit(row.id) { it.copy(title = "Hors ligne") }
        remote.stateFailure = java.net.UnknownHostException("cloud.example.org")

        val report = sync()

        assertFalse(report.authFailure)
        assertEquals(SyncFailure.Kind.UNREACHABLE, SyncFailure.of(report.failure!!).kind)
        assertTrue(store.byUid("a")!!.isDirty)
        assertEquals("Hors ligne", store.byUid("a")!!.title)
    }

    @Test
    fun `une ressource que le serveur refuse de rendre est comptée, une ressource disparue ne l'est pas`() {
        remote.put("a.ics", ics("a", "Pain"))
        remote.put("b.ics", ics("b", "Lait"))
        remote.onFetch = { hrefs ->
            Result.success(
                FetchResult(
                    resources = emptyList(),
                    missing = emptyList(),
                    failed = listOf(FetchFailure(hrefs[0], 403), FetchFailure(hrefs[1], 404)),
                    unsolicited = emptyList(),
                ),
            )
        }

        val report = sync()

        assertEquals(1, quarantine[Quarantine.key(listId, remote.href("a.ics"))])
        assertNull(quarantine[Quarantine.key(listId, remote.href("b.ics"))])
        assertNull(report.failure)
    }

    // --- Synchro par journal de changements (sync-collection)

    private fun ref(name: String, eTag: String) = RemoteRef(remote.href(name).toHttpUrl(), ETag(eTag, weak = false))

    @Test
    fun `avec un curseur, seuls les changements annoncés sont lus`() {
        synced("a", "Pain")
        synced("b", "Lait")
        remote.supportsSyncCollection = true
        remote.put("c.ics", ics("c", "Œufs"), eTag = "e-c")
        remote.resources.remove(remote.href("b.ics"))
        remote.changePages += ChangeSet.Page(
            changed = listOf(ref("c.ics", "e-c")),
            removed = listOf(remote.href("b.ics").toHttpUrl()),
            token = "t2",
            truncated = false,
        )

        val report = sync(token = "t1", full = false)

        assertEquals(listOf("CHANGES t1", "FETCH c.ics"), remote.log)
        assertEquals(1, report.downloaded)
        assertEquals(1, report.deletedLocally)
        assertFalse(report.reconciledInFull)
        assertEquals(listOf<String?>("t2"), store.tokenWrites)
        assertNull(store.byUid("b"))
        assertNotNull(store.byUid("c"))
    }

    @Test
    fun `un curseur refusé par le serveur fait repartir d'une lecture complète`() {
        synced("a", "Pain")
        remote.supportsSyncCollection = true
        remote.syncToken = "t9"
        remote.changePages += ChangeSet.TokenInvalid

        val report = sync(token = "perime", full = false)

        assertTrue(report.reconciledInFull)
        assertNull(report.failure)
        assertEquals(listOf(null, "t9"), store.tokenWrites)
    }

    @Test
    fun `une disparition en masse annoncée par le journal est vérifiée par une lecture complète`() {
        repeat(12) { synced("t$it", "Tâche $it") }
        remote.supportsSyncCollection = true
        remote.syncToken = "t2"
        remote.changePages += ChangeSet.Page(
            changed = emptyList(),
            removed = (0 until 12).map { remote.href("t$it.ics").toHttpUrl() },
            token = "t2",
            truncated = false,
        )

        val report = sync(token = "t1", full = false)

        // Le serveur a encore tout : rien n'est supprimé.
        assertEquals(12, store.rows.size)
        assertTrue(report.reconciledInFull)
        assertNull(report.failure)
        assertNotNull(report.incrementalNote)
    }

    @Test
    fun `le curseur n'avance pas si les téléchargements ont échoué`() {
        synced("a", "Pain")
        remote.supportsSyncCollection = true
        remote.put("c.ics", ics("c", "Œufs"), eTag = "e-c")
        remote.changePages += ChangeSet.Page(listOf(ref("c.ics", "e-c")), emptyList(), "t2", truncated = false)
        var calls = 0
        remote.onFetch = { if (calls++ == 0) Result.failure(IllegalStateException("coupure")) else null }

        sync(token = "t1", full = false)

        assertFalse("t2" in store.tokenWrites)
    }

    @Test
    fun `une modification locale n'est pas écrasée par le journal`() {
        val row = synced("a", "Pain")
        remote.supportsSyncCollection = true
        remote.readOnly = true // l'envoi est impossible : la ligne reste « à envoyer »
        store.edit(row.id) { it.copy(title = "Ma version") }
        remote.put("a.ics", ics("a", "Version du serveur"), eTag = "e-2")
        remote.changePages += ChangeSet.Page(listOf(ref("a.ics", "e-2")), emptyList(), "t2", truncated = false)

        sync(token = "t1", full = false)

        assertEquals("Ma version", store.byUid("a")!!.title)
        assertTrue(store.byUid("a")!!.isDirty)
    }
}
