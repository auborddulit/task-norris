package io.github.auborddulit.tasknorris.data.sync

import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.jeanlucmakiola.caldav.CalDavDiscovery
import de.jeanlucmakiola.caldav.DnsResolver
import de.jeanlucmakiola.caldav.ServerTrust
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.domain.planAppend
import io.github.auborddulit.tasknorris.domain.planReorder
import io.github.auborddulit.tasknorris.domain.sync.SyncFailure
import io.github.auborddulit.tasknorris.fakes.FakeCalDavServer
import io.github.auborddulit.tasknorris.fakes.FakeCalDavServer.Companion.todo
import io.github.auborddulit.tasknorris.fakes.FakeSecretCipher
import io.github.auborddulit.tasknorris.fakes.FakeSyncScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * La synchro intégrée de bout en bout : la vraie couche CalDAV, la vraie base
 * locale et le vrai moteur, face à un faux serveur CalDAV qui tourne sur la
 * machine de test. Aucune requête ne sort sur Internet (adresse `localhost`,
 * pas de recherche DNS).
 */
@RunWith(AndroidJUnit4::class)
class BuiltInSyncEndToEndTest {

    private val server = FakeCalDavServer()
    private val courses = server.addCollection("courses", "Courses")
    private val partagee = server.addCollection("partagee", "Liste partagée", readOnly = true)

    private val db = SyncDatabase(ApplicationProvider.getApplicationContext(), name = null)
    private val cipher = FakeSecretCipher()
    private val scheduler = FakeSyncScheduler()
    private val gateway = OkHttpCalDavGateway(USER_AGENT, dns = { DnsResolver.None })
    private val accounts = SyncAccounts(db, cipher, gateway, scheduler)
    private val engine = SyncEngine(db, cipher, gateway)
    private val repository = LocalTasksRepository(db, onLocalChange = { scheduler.pushSoon() })

    /** http sur `localhost` : accepté ici comme l'utilisateur l'accepterait pour son réseau local. */
    private val trust = ServerTrust(allowCleartext = true)

    @Before fun start() = server.start()

    @After fun stop() {
        server.shutdown()
        db.close()
    }

    // --- Connexion ---

    @Test
    fun withoutPasswordTheServerAsksToSignIn() = runBlocking {
        val outcome = gateway.discover(server.url.toString(), trust = trust)
        assertTrue(outcome.toString(), outcome is CalDavDiscovery.Outcome.NeedsAuthentication)
    }

    @Test
    fun wrongPasswordIsRefused() = runBlocking {
        val outcome = gateway.discover(server.url.toString(), credentials("mauvais"), trust)
        assertFalse(outcome.toString(), outcome is CalDavDiscovery.Outcome.Found)
    }

    @Test
    fun anHttpAddressIsRefusedUntilTheUserAcceptsIt() = runBlocking {
        val outcome = gateway.discover(server.url.toString(), credentials(), ServerTrust.DEFAULT)
        assertEquals(CalDavDiscovery.Outcome.Cause.INSECURE, (outcome as CalDavDiscovery.Outcome.Failed).cause)
        assertEquals("rien n'est parti vers le serveur", 0, server.requests.size)
    }

    @Test
    fun signingInFindsTheTaskListsAndSavesTheAccount() = runBlocking {
        val found = discover()
        assertEquals(listOf("Courses", "Liste partagée"), found.collections.map { it.displayName })
        assertEquals(listOf(false, true), found.collections.map { it.readOnly })

        val outcome = accounts.create("chuck", server.password, found, found.collections, trust)

        assertTrue(outcome is SyncAccounts.Outcome.Created)
        val account = db.accounts().single()
        assertEquals("chuck@localhost:${server.url.port}", account.name)
        // Le mot de passe n'est jamais écrit en clair, et se relit.
        assertFalse(account.secret.orEmpty().contains(server.password))
        assertEquals(SecretCipher.Secret.Present(server.password), cipher.decrypt(account.secret))
        assertEquals(1, scheduler.syncNowCount)

        val lists = repository.observeLists().first()
        assertEquals(listOf("Courses", "Liste partagée"), lists.map(TaskList::name))
        assertEquals(listOf(false, true), lists.map(TaskList::readOnly))
        assertTrue("les listes ont des identifiants qui ne changent pas de plage", lists.all { it.id >= SyncDatabase.FIRST_LIST_ID })
    }

    @Test
    fun theSameAccountIsNotAddedTwice() = runBlocking {
        val found = discover()
        accounts.create("chuck", server.password, found, found.collections, trust)
        assertEquals(SyncAccounts.Outcome.AlreadyExists, accounts.create("chuck", server.password, found, found.collections, trust))
        assertEquals(1, db.accounts().size)
    }

    @Test
    fun aKeystoreThatRefusesMeansNoAccountAndNoPlainPassword() = runBlocking {
        val found = discover()
        cipher.working = false
        assertEquals(SyncAccounts.Outcome.KeystoreRefused, accounts.create("chuck", server.password, found, found.collections, trust))
        assertTrue(db.accounts().isEmpty())
        assertTrue(db.lists().isEmpty())
    }

    @Test
    fun theRealKeystoreCipherNeverThrowsOutsideAPhone() {
        // Hors d'un téléphone, le Keystore Android n'existe pas : refus propre, pas de plantage.
        val real = KeystoreSecretCipher()
        assertNull(real.encrypt("mot de passe"))
        assertEquals(SecretCipher.Secret.Absent, real.decrypt(null))
        assertTrue(real.decrypt("n'importe quoi") is SecretCipher.Secret.Unrecoverable)
    }

    @Test
    fun credentialsNeverPrintThePassword() {
        assertFalse(credentials().toString().contains(server.password))
    }

    // --- Aller-retour ---

    @Test
    fun tasksComeDownWithTheirStateAndSubtasks() = runBlocking {
        server.put(courses, "lait.ics", todo("uid-lait", "Lait"))
        server.put(courses, "pain.ics", todo("uid-pain", "Pain", done = true))
        server.put(courses, "bio.ics", todo("uid-bio", "Bio de préférence", parentUid = "uid-lait"))
        signIn()

        sync()

        val tasks = tasks().associateBy(Task::title)
        assertEquals(setOf("Lait", "Pain", "Bio de préférence"), tasks.keys)
        assertFalse(tasks.getValue("Lait").isDone)
        assertTrue(tasks.getValue("Pain").isDone)
        assertEquals(tasks.getValue("Lait").id, tasks.getValue("Bio de préférence").parentId)
        assertNotNull(account().lastSyncAt)
        assertNull(account().lastSyncError)
    }

    @Test
    fun addingCheckingRenamingAndDeletingReachTheServer() = runBlocking {
        signIn()
        sync()
        val list = list("Courses")

        repository.appendTask(list.id, "Œufs", planAppend(tasks()))
        sync()
        assertTrue(server.bodies(courses).single().contains("SUMMARY:Œufs"))

        val eggs = tasks().single()
        repository.setDone(eggs.id, true)
        sync()
        val checked = server.bodies(courses).single()
        assertTrue(checked.contains("STATUS:COMPLETED"))
        assertTrue(checked.contains("PERCENT-COMPLETE:100"))

        repository.setDone(eggs.id, false)
        repository.rename(eggs.id, "Œufs frais")
        sync()
        val renamed = server.bodies(courses).single()
        assertTrue(renamed.contains("SUMMARY:Œufs frais"))
        assertTrue(renamed.contains("STATUS:NEEDS-ACTION"))
        assertFalse(renamed.contains("COMPLETED:"))

        repository.delete(setOf(eggs.id))
        sync()
        assertTrue(server.bodies(courses).isEmpty())
        assertTrue(tasks().isEmpty())
        assertEquals("rien ne reste en attente", 0, db.pendingCount())
    }

    @Test
    fun checkingATaskKeepsWhatOtherAppsWroteInIt() = runBlocking {
        val extra = "DESCRIPTION:Rayon frais\nDUE;VALUE=DATE:20261224\nPRIORITY:1\nX-APPLE-SORT-ORDER:42\n" +
            "BEGIN:VALARM\nACTION:DISPLAY\nTRIGGER:-PT15M\nDESCRIPTION:Rappel\nEND:VALARM"
        server.put(courses, "lait.ics", todo("uid-lait", "Lait", extra = extra))
        signIn()
        sync()

        repository.setDone(tasks().single().id, true)
        sync()

        val body = server.bodies(courses).single()
        assertTrue(body.contains("STATUS:COMPLETED"))
        listOf("DESCRIPTION:Rayon frais", "DUE;VALUE=DATE:20261224", "PRIORITY:1", "X-APPLE-SORT-ORDER:42", "BEGIN:VALARM", "TRIGGER:-PT15M")
            .forEach { kept -> assertTrue("$kept a disparu de :\n$body", body.contains(kept)) }
    }

    @Test
    fun changesMadeElsewhereComeDown() = runBlocking {
        server.put(courses, "lait.ics", todo("uid-lait", "Lait"))
        server.put(courses, "pain.ics", todo("uid-pain", "Pain"))
        signIn()
        sync()

        server.put(courses, "lait.ics", todo("uid-lait", "Lait d'avoine", done = true))
        server.remove(courses, "pain.ics")
        server.put(courses, "sel.ics", todo("uid-sel", "Sel"))
        sync()

        val tasks = tasks().associateBy(Task::title)
        assertEquals(setOf("Lait d'avoine", "Sel"), tasks.keys)
        assertTrue(tasks.getValue("Lait d'avoine").isDone)
    }

    @Test
    fun theOrderStaysOnThePhone() = runBlocking {
        server.put(courses, "a.ics", todo("uid-a", "A"))
        server.put(courses, "b.ics", todo("uid-b", "B"))
        signIn()
        sync()
        val (first, second) = tasks().sortedBy(Task::title)
        repository.reorder(mapOf(first.id to 2000L, second.id to 1000L))
        val puts = server.count("PUT")

        sync()

        assertEquals("réordonner n'envoie rien au serveur", puts, server.count("PUT"))
        assertEquals(0, db.pendingCount())
        // Et une synchro ne défait pas l'ordre choisi.
        assertEquals(listOf("B", "A"), tasks().sortedBy { it.sorting }.map(Task::title))
        assertTrue(planReorder(tasks().sortedBy { it.sorting }, first.id).isEmpty())
    }

    @Test
    fun movingATaskToAnotherListMovesItOnTheServer() = runBlocking {
        val maison = server.addCollection("maison", "Maison")
        server.put(courses, "lait.ics", todo("uid-lait", "Lait"))
        signIn()
        sync()

        repository.move(tasks().single().id, list("Maison").id, planAppend(emptyList()), detachFromParent = false)
        sync()

        assertTrue(server.bodies(courses).isEmpty())
        assertTrue(server.bodies(maison).single().contains("UID:uid-lait"))
        assertEquals(list("Maison").id, tasks().single().listId)
    }

    // --- Rayons ---

    @Test
    fun aCorrectedAisleReachesTheServerAndKeepsTheOtherTags() = runBlocking {
        server.put(courses, "lait.ics", todo("uid-lait", "Lait", extra = "CATEGORIES:Noël,Boissons"))
        signIn()
        sync()
        assertEquals(Aisle.DRINKS, tasks().single().aisle)

        repository.setAisle(tasks().single().id, "Crèmerie et œufs")
        sync()

        assertTrue(server.bodies(courses).single().contains("CATEGORIES:Noël,Crèmerie et œufs\r\n"))
        assertEquals(Aisle.DAIRY, tasks().single().aisle)
        assertEquals(0, db.pendingCount())
    }

    @Test
    fun tagsSetElsewhereAreReportedOnceForTheMemory() = runBlocking {
        val received = mutableListOf<Pair<String, Aisle>>()
        val engine = SyncEngine(db, cipher, gateway) { _, title, aisle -> received += title to aisle }
        server.put(courses, "lait.ics", todo("uid-lait", "Lait", extra = "CATEGORIES:Boissons"))
        server.put(courses, "pain.ics", todo("uid-pain", "Pain"))
        signIn()
        engine.sync(account().id)
        assertEquals(listOf("Lait" to Aisle.DRINKS), received)

        server.put(courses, "lait.ics", todo("uid-lait", "Lait", done = true, extra = "CATEGORIES:Boissons"))
        engine.sync(account().id)
        assertEquals("une étiquette inchangée n'est pas signalée", 1, received.size)

        server.put(courses, "pain.ics", todo("uid-pain", "Pain", extra = "CATEGORIES:Frozen"))
        engine.sync(account().id)
        assertEquals("Pain" to Aisle.FROZEN, received.last())
    }

    @Test
    fun aConflictOnTheAisleLetsTheServerWin() = runBlocking {
        server.put(courses, "lait.ics", todo("uid-lait", "Lait"))
        signIn()
        sync()

        repository.setAisle(tasks().single().id, "Boissons")
        server.put(courses, "lait.ics", todo("uid-lait", "Lait", extra = "CATEGORIES:Surgelés"))
        sync()

        assertEquals(Aisle.FROZEN, tasks().single().aisle)
        assertTrue(server.bodies(courses).single().contains("CATEGORIES:Surgelés"))
        assertEquals(NoticeRecord.Kind.DISCARDED_EDIT, db.notices(account().id).single().kind)
    }

    @Test
    fun aCorrectionMadeDuringADownloadNeverOverwritesWhatChangedElsewhere() = runBlocking {
        server.put(courses, "lait.ics", todo("uid-lait", "Lait"))
        signIn()
        sync()
        val id = tasks().single().id

        server.put(courses, "lait.ics", todo("uid-lait", "Lait d'avoine", done = true))
        server.duringDownload = { runBlocking { repository.setAisle(id, "Boissons") } }
        sync()
        sync()

        val body = server.bodies(courses).single()
        assertTrue(body, body.contains("SUMMARY:Lait d'avoine"))
        assertTrue(body, body.contains("STATUS:COMPLETED"))
        assertEquals("Lait d'avoine", tasks().single().title)
        assertEquals(0, db.pendingCount())
        assertEquals(NoticeRecord.Kind.DISCARDED_EDIT, db.notices(account().id).single().kind)
    }

    @Test
    fun aDeletionMadeDuringADownloadGivesWayToTheServer() = runBlocking {
        server.put(courses, "lait.ics", todo("uid-lait", "Lait"))
        signIn()
        sync()
        val id = tasks().single().id

        server.put(courses, "lait.ics", todo("uid-lait", "Lait d'avoine"))
        server.duringDownload = { runBlocking { repository.delete(setOf(id)) } }
        sync()
        sync()

        assertEquals("Lait d'avoine", tasks().single().title)
        assertEquals(1, server.bodies(courses).size)
        assertEquals(NoticeRecord.Kind.DISCARDED_EDIT, db.notices(account().id).single().kind)
    }

    // --- Lecture seule ---

    @Test
    fun aReadOnlyListRefusesChangesWithoutAskingTheServer() = runBlocking {
        server.put(partagee, "x.ics", todo("uid-x", "Tâche des autres"))
        signIn()
        sync()
        val shared = list("Liste partagée")
        val task = tasks().single { it.listId == shared.id }
        val before = server.requests.size

        assertThrows(UnsupportedOperationException::class.java) { runBlocking { repository.setDone(task.id, true) } }
        assertThrows(UnsupportedOperationException::class.java) {
            runBlocking { repository.appendTask(shared.id, "Intrus", planAppend(emptyList())) }
        }
        assertEquals(before, server.requests.size)
        assertFalse(tasks().single { it.id == task.id }.isDone)
    }

    // --- Mode avion ---

    @Test
    fun changesMadeOfflineWaitAndLeaveWhenTheNetworkIsBack() = runBlocking {
        server.put(courses, "lait.ics", todo("uid-lait", "Lait"))
        signIn()
        sync()
        val syncedAt = account().lastSyncAt

        server.goOffline()
        repository.setDone(tasks().single().id, true)
        repository.appendTask(list("Courses").id, "Beurre", planAppend(tasks()))
        sync()

        // Rien n'est perdu : les modifications restent sur le téléphone, en attente.
        assertEquals(setOf("Lait", "Beurre"), tasks().map(Task::title).toSet())
        assertEquals(2, db.pendingCount())
        val error = account().lastSyncError
        assertNotNull(error)
        assertEquals(SyncFailure.Kind.UNREACHABLE, SyncFailure.of(error!!).kind)
        assertFalse("une panne de réseau n'arrête pas le compte", account().needsSignIn)
        assertNotNull(syncedAt)

        server.comeBack()
        sync()

        assertEquals(0, db.pendingCount())
        assertNull(account().lastSyncError)
        val bodies = server.bodies(courses)
        assertEquals(2, bodies.size)
        assertTrue(bodies.any { it.contains("UID:uid-lait") && it.contains("STATUS:COMPLETED") })
        assertTrue(bodies.any { it.contains("SUMMARY:Beurre") })
    }

    // --- Conflit ---

    @Test
    fun whenBothSidesChangeATaskTheServerWinsAndSaysSo() = runBlocking {
        server.put(courses, "lait.ics", todo("uid-lait", "Lait"))
        signIn()
        sync()

        repository.rename(tasks().single().id, "Lait entier")
        server.put(courses, "lait.ics", todo("uid-lait", "Lait d'avoine"))
        sync()

        assertEquals("Lait d'avoine", tasks().single().title)
        assertTrue(server.bodies(courses).single().contains("SUMMARY:Lait d'avoine"))
        val notice = db.notices(account().id).single()
        assertEquals(NoticeRecord.Kind.DISCARDED_EDIT, notice.kind)
        assertEquals("Courses", notice.listName)
        assertEquals(1, accounts.observe().first().single().noticeCount)

        accounts.dismissNotices(account().id)
        assertTrue(db.notices(account().id).isEmpty())
    }

    @Test
    fun aTaskDeletedElsewhereWhileEditedHereDisappearsAndSaysSo() = runBlocking {
        server.put(courses, "lait.ics", todo("uid-lait", "Lait"))
        signIn()
        sync()

        repository.rename(tasks().single().id, "Lait entier")
        server.remove(courses, "lait.ics")
        sync()

        assertTrue(tasks().isEmpty())
        assertTrue("la tâche n'est pas recréée sur le serveur", server.bodies(courses).isEmpty())
        assertEquals(NoticeRecord.Kind.DISCARDED_EDIT, db.notices(account().id).single().kind)
    }

    // --- Mot de passe refusé, reconnexion ---

    @Test
    fun aRefusedPasswordStopsTheAccountUntilSigningInAgain() = runBlocking {
        server.put(courses, "lait.ics", todo("uid-lait", "Lait"))
        signIn()
        sync()
        val accountId = account().id

        server.password = "nouveau-mot-de-passe"
        repository.setDone(tasks().single().id, true)
        val result = engine.sync(accountId)

        assertTrue(result is SyncEngine.Result.NeedsSignIn)
        assertTrue(account().needsSignIn)
        assertEquals("la modification locale est gardée", 1, db.pendingCount())

        // Arrêté : plus aucune requête ne part avec le mot de passe refusé.
        val before = server.requests.size
        engine.sync(accountId)
        assertEquals(before, server.requests.size)
        assertEquals(SyncAccounts.Collections.NeedsSignIn, accounts.collections(accountId))

        val found = discover()
        val outcome = accounts.create("chuck", server.password, found, emptyList(), trust, reauthenticating = accountId)

        assertEquals(SyncAccounts.Outcome.Created(accountId), outcome)
        assertFalse(account().needsSignIn)
        assertEquals("les listes du compte sont gardées", 2, db.lists(accountId).size)
        sync()
        assertTrue(server.bodies(courses).single().contains("STATUS:COMPLETED"))
        assertEquals(0, db.pendingCount())
    }

    // --- Listes synchronisées, retrait du compte ---

    @Test
    fun unsyncingAListRemovesItFromThePhoneOnly() = runBlocking {
        server.put(courses, "lait.ics", todo("uid-lait", "Lait"))
        signIn()
        sync()
        val accountId = account().id
        val offered = (accounts.collections(accountId) as SyncAccounts.Collections.Found).collections

        accounts.setSyncedCollections(accountId, offered, setOf(offered.single { it.readOnly }.url))

        assertEquals(listOf("Liste partagée"), repository.observeLists().first().map(TaskList::name))
        assertEquals("rien n'est supprimé sur le serveur", 1, server.bodies(courses).size)
        assertEquals(0, server.count("DELETE"))
    }

    @Test
    fun removingTheAccountLeavesTheServerUntouched() = runBlocking {
        server.put(courses, "lait.ics", todo("uid-lait", "Lait"))
        signIn()
        sync()

        accounts.remove(account().id)

        assertTrue(db.accounts().isEmpty())
        assertTrue(repository.observeLists().first().isEmpty())
        assertEquals(1, server.bodies(courses).size)
        assertFalse(accounts.hasAccounts())
    }

    // --- Ce qui part sur le réseau ---

    @Test
    fun everyRequestCarriesTheAppNameAndGoesOnlyToTheConfiguredServer() = runBlocking {
        server.put(courses, "lait.ics", todo("uid-lait", "Lait"))
        signIn()
        sync()

        assertTrue(server.userAgents.isNotEmpty())
        assertTrue(server.userAgents.toString(), server.userAgents.all { it.startsWith(USER_AGENT) })
    }

    // --- Outils ---

    private fun credentials(password: String = server.password) =
        CalDavGateway.Credentials("chuck", password, server.url)

    private suspend fun discover(): CalDavDiscovery.Outcome.Found {
        val outcome = gateway.discover(server.url.toString(), credentials(), trust)
        assertTrue(outcome.toString(), outcome is CalDavDiscovery.Outcome.Found)
        return outcome as CalDavDiscovery.Outcome.Found
    }

    private suspend fun signIn() {
        val found = discover()
        assertTrue(accounts.create("chuck", server.password, found, found.collections, trust) is SyncAccounts.Outcome.Created)
    }

    private suspend fun sync() {
        engine.syncAll()
    }

    private fun account(): AccountRecord = db.accounts().single()

    private suspend fun list(name: String): TaskList = repository.observeLists().first().single { it.name == name }

    private suspend fun tasks(): List<Task> =
        repository.observeTasks(repository.observeLists().first().map(TaskList::id).toSet()).first()
}

private const val USER_AGENT = "Task Norris/test (Android)"
