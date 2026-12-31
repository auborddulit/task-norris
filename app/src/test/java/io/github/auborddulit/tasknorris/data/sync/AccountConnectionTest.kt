package io.github.auborddulit.tasknorris.data.sync

import android.content.ContentValues
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.jeanlucmakiola.caldav.CalDavDiscovery
import de.jeanlucmakiola.caldav.CalDavDiscovery.Outcome.Cause
import de.jeanlucmakiola.caldav.CalendarComponent
import de.jeanlucmakiola.caldav.CollectionInfo
import io.github.auborddulit.kit.ErreurConnexion
import io.github.auborddulit.kit.EtatConnexion
import io.github.auborddulit.kit.nextcloud.Coffre
import io.github.auborddulit.tasknorris.fakes.FakeCalDavGateway
import io.github.auborddulit.tasknorris.fakes.FakeChiffre
import io.github.auborddulit.tasknorris.fakes.FakeNextcloud
import io.github.auborddulit.tasknorris.fakes.FakeRangement
import io.github.auborddulit.tasknorris.fakes.FakeSecretCipher
import io.github.auborddulit.tasknorris.fakes.FakeSyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Ajouter un compte et se reconnecter, avec la connexion du kit, face à un faux Nextcloud. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class AccountConnectionTest {

    private val clock = TestCoroutineScheduler()
    private val dispatcher = UnconfinedTestDispatcher(clock)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val db = SyncDatabase(ApplicationProvider.getApplicationContext(), name = null)
    private val cipher = FakeSecretCipher()
    private val scheduler = FakeSyncScheduler()
    private val gateway = FakeCalDavGateway()
    private val accounts = SyncAccounts(db, cipher, gateway, scheduler, dispatcher)
    private val nextcloud = FakeNextcloud()
    private val rangement = FakeRangement()
    private val connection = connection(scope)

    private val courses = collection("courses", "Courses")
    private val maison = collection("maison", "Maison")
    private val partagee = collection("partagee", "Partagée", readOnly = true)

    private fun connection(scope: CoroutineScope) = AccountConnection(
        accounts, gateway, Coffre(PendingLoginOnly(rangement), FakeChiffre), nextcloud, scope, dispatcher, POLL,
    )

    private fun collection(slug: String, name: String, readOnly: Boolean = false) = CollectionInfo(
        url = "https://cloud.exemple.fr/remote.php/dav/calendars/chuck/$slug/".toHttpUrl(),
        displayName = name,
        color = null,
        components = setOf(CalendarComponent.TODO),
        readOnly = readOnly,
        isShared = readOnly,
        supportsSyncCollection = false,
        maxResourceSize = null,
    )

    private fun found(vararg collections: CollectionInfo) = CalDavDiscovery.Outcome.Found(
        principal = PRINCIPAL.toHttpUrl(),
        collections = collections.toList(),
        homeSets = emptyList(),
        movedTo = null,
        crossHostHomeSets = emptyList(),
    )

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    private fun letTimePass() = clock.advanceTimeBy(POLL * 3)

    /** L'utilisateur tape l'adresse, puis accepte la connexion dans le navigateur. */
    private fun signIn(connection: AccountConnection = this.connection) {
        connection.pilote.demarrer("cloud.exemple.fr")
        nextcloud.approved = true
        letTimePass()
    }

    private fun summary() = runBlocking { accounts.observe().first().single() }

    private val problem get() = (connection.step.value as AccountStep.Problem).reason

    // --- Ajouter un compte ---

    @Test
    fun aNewAccountIsSavedWithTheChosenLists() {
        gateway.onDiscover = { found(courses, maison, partagee) }
        signIn()

        val choice = connection.step.value as AccountStep.ChooseLists
        assertEquals("les listes modifiables sont cochées d'avance", setOf(courses.url, maison.url), choice.selected)
        assertEquals(FakeNextcloud.APP_PASSWORD, gateway.discoveries.single().credentials?.password)
        assertEquals("https://cloud.exemple.fr/", gateway.discoveries.single().target)
        assertTrue("rien n'est gardé avant le choix", db.accounts().isEmpty())

        connection.toggle(maison.url)
        connection.save()

        assertEquals(AccountStep.Done, connection.step.value)
        assertEquals(EtatConnexion.Saisie(), connection.pilote.etat.value)
        val account = db.accounts().single()
        assertEquals("chuck@cloud.exemple.fr", account.name)
        assertEquals(SecretCipher.Secret.Present(FakeNextcloud.APP_PASSWORD), cipher.decrypt(account.secret))
        assertEquals(listOf("Courses"), db.lists(account.id).map { it.name })
        assertEquals(1, scheduler.syncNowCount)
        assertEquals(0, nextcloud.revoked)

        connection.acknowledge()
        assertFalse(AccountConnection.isActive(connection.pilote.etat.value, connection.step.value))
    }

    @Test
    fun atLeastOneListIsNeeded() {
        gateway.onDiscover = { found(courses) }
        signIn()
        connection.toggle(courses.url)
        connection.save()
        assertTrue(connection.step.value is AccountStep.ChooseLists)
        assertTrue(db.accounts().isEmpty())
    }

    @Test
    fun givingUpHandsTheAppPasswordBack() {
        gateway.onDiscover = { found(courses) }
        signIn()

        connection.pilote.annuler()

        assertNull(connection.step.value)
        assertTrue(db.accounts().isEmpty())
        assertEquals(1, nextcloud.revoked)
    }

    @Test
    fun anAccountWithoutListsCanBeTriedAgain() {
        gateway.onDiscover = { found() }
        signIn()
        assertEquals(AccountProblem.NoLists, problem)

        gateway.onDiscover = { found(courses) }
        connection.retry()
        assertTrue(connection.step.value is AccountStep.ChooseLists)
    }

    @Test
    fun aServerThatCannotBeReadSaysWhy() {
        gateway.onDiscover = { CalDavDiscovery.Outcome.Failed(Cause.UNREACHABLE, "réseau") }
        signIn()
        assertEquals(AccountProblem.Unreadable(Cause.UNREACHABLE), problem)

        gateway.onDiscover = { error("imprévu") }
        connection.retry()
        assertEquals(AccountProblem.Unreadable(Cause.SERVER_ERROR), problem)
        assertEquals("rien n'est abandonné tant que l'utilisateur ne le demande pas", 0, nextcloud.revoked)
    }

    @Test
    fun aPhoneThatCannotEncryptKeepsNothing() {
        gateway.onDiscover = { found(courses) }
        signIn()
        cipher.working = false
        connection.save()
        assertEquals(AccountProblem.KeystoreRefused, problem)
        assertTrue(db.accounts().isEmpty())
    }

    // --- Ce que la connexion refuse ---

    @Test
    fun anHttpAddressIsRefusedWithoutAnyRequest() {
        connection.pilote.demarrer("http://cloud.exemple.fr")
        assertEquals(EtatConnexion.Saisie(ErreurConnexion.PAS_HTTPS), connection.pilote.etat.value)
        assertTrue(nextcloud.requests.isEmpty())
        assertTrue(gateway.discoveries.isEmpty())
    }

    @Test
    fun aServerThatIsNotANextcloudIsRefused() {
        nextcloud.isNextcloud = false
        connection.pilote.demarrer("cloud.exemple.fr")
        assertEquals(EtatConnexion.Saisie(ErreurConnexion.PAS_NEXTCLOUD), connection.pilote.etat.value)
        assertTrue(gateway.discoveries.isEmpty())
    }

    // --- L'appli fermée pendant la connexion ---

    @Test
    fun aLoginStartedBeforeTheAppWasClosedResumes() {
        gateway.onDiscover = { found(courses) }
        connection.pilote.demarrer("cloud.exemple.fr")
        assertFalse("le jeton n'est pas écrit en clair", rangement.values.values.any { "jeton" in it })
        scope.cancel()

        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        val resumed = connection(scope)
        assertTrue(AccountConnection.isActive(resumed.pilote.etat.value, resumed.step.value))
        nextcloud.approved = true
        letTimePass()

        assertTrue(resumed.step.value is AccountStep.ChooseLists)
        resumed.save()
        assertEquals(1, db.accounts().size)
        assertTrue("le mot de passe n'est rangé que dans la base", rangement.values.isEmpty())
        scope.cancel()
    }

    // --- Se reconnecter ---

    /** Un compte arrêté, avec une tâche déjà connue du serveur et une modification à envoyer. */
    private fun oldAccount(principal: String, listUrl: String, username: String = "chuck"): Long {
        val id = db.insertAccount(
            AccountRecord(name = "ancien", principalUrl = principal, username = username, secret = "illisible", needsSignIn = true),
        )
        val list = db.insertList(ListRecord(accountId = id, url = listUrl, name = "Courses", color = 1))
        db.writableDatabase.insertOrThrow(
            "tasks", null,
            ContentValues().apply {
                put("list_id", list)
                put("uid", "lait")
                put("href", "${listUrl}lait.ics")
                put("title", "Lait")
                put("dirty", 1)
            },
        )
        db.notifyChanged()
        return id
    }

    private fun href(): String = db.readableDatabase.rawQuery("SELECT href FROM tasks", null).use { c ->
        c.moveToFirst()
        c.getString(0)
    }

    @Test
    fun signingInAgainKeepsListsAndUnsentChanges() {
        // Le nom du compte peut être une adresse e-mail : c'est l'adresse technique qui le reconnaît.
        val id = oldAccount(PRINCIPAL, courses.url.toString(), username = "chuck@exemple.fr")
        val listId = db.lists(id).single().id
        gateway.onDiscover = { found(courses, maison) }

        signIn()

        assertEquals("rien à choisir", AccountStep.Done, connection.step.value)
        val account = db.accounts().single()
        assertEquals(id, account.id)
        assertFalse(account.needsSignIn)
        assertEquals(SecretCipher.Secret.Present(FakeNextcloud.APP_PASSWORD), cipher.decrypt(account.secret))
        assertEquals(listOf(listId), db.lists(id).map { it.id })
        assertEquals(1, db.pendingCount())
        assertEquals(0, nextcloud.revoked)
    }

    @Test
    fun anotherAccountIsAddedBesideTheFirst() {
        oldAccount("https://autre.exemple.fr/remote.php/dav/principals/users/chuck/", "https://autre.exemple.fr/remote.php/dav/c/")
        gateway.onDiscover = { found(courses) }
        signIn()
        connection.save()
        assertEquals(listOf("ancien", "chuck@cloud.exemple.fr"), db.accounts().map { it.name })
    }

    // --- Comptes d'avant ---

    @Test
    fun anHttpAccountStopsThenResumesInHttpsWithoutLosingAnything() {
        val id = oldAccount(
            "http://cloud.exemple.fr:8080/remote.php/dav/principals/users/chuck/",
            "http://cloud.exemple.fr:8080/remote.php/dav/calendars/chuck/courses/",
        )
        db.setNeedsSignIn(id, false)
        val before = summary()
        assertEquals(AccountStop.NOT_HTTPS, before.stop)
        assertTrue(before.canSignIn)
        assertEquals("https://cloud.exemple.fr", before.signInAddress)
        assertEquals("ce qui attend reste visible", 1, before.pendingChanges)

        // Arrêté : rien ne part (la fausse passerelle échouerait), rien n'est effacé.
        val engine = SyncEngine(db, cipher, gateway, dispatcher)
        assertTrue(runBlocking { engine.sync(id) } is SyncEngine.Result.NeedsSignIn)
        assertEquals(SyncAccounts.Collections.NeedsSignIn, runBlocking { accounts.collections(id) })
        assertTrue(gateway.discoveries.isEmpty())

        gateway.onDiscover = { found(courses) }
        signIn()

        val after = summary()
        assertEquals(id, after.id)
        assertNull(after.stop)
        assertEquals(1, after.pendingChanges)
        assertEquals(courses.url.toString(), db.lists(id).single().url)
        assertEquals("${courses.url}lait.ics", href())
    }

    @Test
    fun anAccountOutsideNextcloudStopsAndKeepsEverything() {
        val id = oldAccount("https://caldav.fastmail.com/dav/principals/user/chuck/", "https://caldav.fastmail.com/dav/calendars/user/chuck/c/")
        db.setNeedsSignIn(id, false)

        val engine = SyncEngine(db, cipher, gateway, dispatcher)
        assertTrue(runBlocking { engine.sync(id) } is SyncEngine.Result.NeedsSignIn)

        val summary = summary()
        assertEquals(AccountStop.NOT_NEXTCLOUD, summary.stop)
        assertFalse(summary.canSignIn)
        assertEquals(1, summary.pendingChanges)
        assertEquals(listOf("Courses"), summary.listNames)

        // Le retirer reste possible, sans rien demander à ce serveur.
        runBlocking { accounts.remove(id) }
        assertTrue(db.accounts().isEmpty())
        assertTrue(gateway.revoked.isEmpty())
    }

    private companion object {
        const val POLL = 100L
        const val PRINCIPAL = "https://cloud.exemple.fr/remote.php/dav/principals/users/chuck/"
    }
}
