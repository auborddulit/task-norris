package io.github.auborddulit.tasknorris.ui.sync

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.jeanlucmakiola.caldav.CalDavDiscovery
import de.jeanlucmakiola.caldav.CalDavDiscovery.Outcome.Cause
import de.jeanlucmakiola.caldav.CalDavProvider
import de.jeanlucmakiola.caldav.CalendarComponent
import de.jeanlucmakiola.caldav.CollectionInfo
import de.jeanlucmakiola.caldav.NextcloudLoginFlow
import de.jeanlucmakiola.caldav.ServerCertificate
import de.jeanlucmakiola.caldav.ServerQuirk
import io.github.auborddulit.tasknorris.data.sync.SecretCipher
import io.github.auborddulit.tasknorris.data.sync.SyncAccounts
import io.github.auborddulit.tasknorris.data.sync.SyncDatabase
import io.github.auborddulit.tasknorris.fakes.FakeCalDavGateway
import io.github.auborddulit.tasknorris.fakes.FakeSecretCipher
import io.github.auborddulit.tasknorris.fakes.FakeSyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * L'assistant « Ajouter un compte », toutes options de connexion comprises,
 * face à un faux réseau : aucune requête ne part.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class AddAccountViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val db = SyncDatabase(ApplicationProvider.getApplicationContext(), name = null)
    private val cipher = FakeSecretCipher()
    private val scheduler = FakeSyncScheduler()
    private val gateway = FakeCalDavGateway()
    private val accounts = SyncAccounts(db, cipher, gateway, scheduler, dispatcher)
    private lateinit var appScope: CoroutineScope
    private lateinit var viewModel: AddAccountViewModel

    private val server = "https://cloud.exemple.fr".toHttpUrl()
    private val principal = "https://cloud.exemple.fr/remote.php/dav/principals/users/chuck/".toHttpUrl()
    private val courses = collection("courses", "Courses")
    private val maison = collection("maison", "Maison")
    private val partagee = collection("partagee", "Partagée", readOnly = true)

    private fun collection(slug: String, name: String, readOnly: Boolean = false, base: HttpUrl = server) = CollectionInfo(
        url = base.resolve("/remote.php/dav/calendars/chuck/$slug/")!!,
        displayName = name,
        color = null,
        components = setOf(CalendarComponent.TODO),
        readOnly = readOnly,
        isShared = readOnly,
        supportsSyncCollection = false,
        maxResourceSize = null,
    )

    private fun found(vararg collections: CollectionInfo, principal: HttpUrl = this.principal) = CalDavDiscovery.Outcome.Found(
        principal = principal,
        collections = collections.toList(),
        homeSets = emptyList(),
        movedTo = null,
        crossHostHomeSets = emptyList(),
    )

    private val flow = NextcloudLoginFlow.Flow(
        loginUrl = "https://cloud.exemple.fr/index.php/login/v2/flow/abc".toHttpUrl(),
        pollEndpoint = "https://cloud.exemple.fr/index.php/login/v2/poll".toHttpUrl(),
        pollToken = "jeton",
        deadlineEpochSeconds = Long.MAX_VALUE,
    )

    private fun approved(password: String = "mot-de-passe-d-appli") = NextcloudLoginFlow.PollResult.Approved(
        NextcloudLoginFlow.Credentials(server, "chuck", password),
    )

    private val certificate = ServerCertificate(
        fingerprint = "AB".repeat(32),
        subject = "CN=nas.local",
        issuer = "CN=nas.local",
        notAfterMillis = 0,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        viewModel = AddAccountViewModel(accounts, gateway, appScope, pollIntervalMillis = POLL)
    }

    @After
    fun tearDown() {
        appScope.cancel()
        Dispatchers.resetMain()
        db.close()
    }

    private val state get() = viewModel.state.value
    private val step get() = state.step

    private inline fun <reified T : AddAccountStep> at(): T {
        assertTrue("étape attendue : ${T::class.simpleName}, obtenue : $step", step is T)
        return step as T
    }

    private fun otherServer(address: String = server.toString()) {
        viewModel.onProviderChosen(ProviderChoice.OtherServer)
        viewModel.onAddressChanged(address)
        viewModel.onAddressSubmitted()
    }

    private fun signInWithPassword(password: String = "s3cret") {
        viewModel.onUsernameChanged("chuck")
        viewModel.onPasswordChanged(password)
        viewModel.onCredentialsSubmitted()
    }

    /** Le serveur demande de se connecter, puis accepte [password]. */
    private fun passwordServer(password: String = "s3cret", vararg collections: CollectionInfo = arrayOf(courses, partagee)) {
        gateway.onDiscover = { discovery ->
            when (discovery.credentials?.password) {
                null -> CalDavDiscovery.Outcome.NeedsAuthentication(listOf(server.host))
                password -> found(*collections)
                else -> CalDavDiscovery.Outcome.Unauthenticated
            }
        }
    }

    // --- Étape 1 : le fournisseur ---

    @Test
    fun startsByAskingForTheService() {
        assertEquals(AddAccountStep.ChooseProvider(), step)
        assertEquals(1, state.stepNumber)
        assertEquals(4, state.totalSteps)
        assertFalse("rien à défaire : l'écran se ferme", viewModel.onBackWithin())
    }

    @Test
    fun everyServiceAgendulaOffersIsOffered() {
        val names = CalDavProvider.selectable.map { it.label }
        assertEquals(
            setOf("Nextcloud", "Fastmail", "iCloud", "mailbox.org", "Posteo", "Zoho", "Yandex", "Google"),
            names.toSet(),
        )
        assertEquals("Google, qui ne marche pas, vient en dernier", "Google", names.last())
    }

    @Test
    fun nextcloudAsksForTheServerAddress() {
        viewModel.onProviderChosen(ProviderChoice.Service(CalDavProvider.NEXTCLOUD))

        assertFalse(at<AddAccountStep.EnterAddress>().asksForEmail)
        assertEquals(2, state.stepNumber)
        assertEquals(4, state.totalSteps)
    }

    @Test
    fun aHostedServiceAsksForTheEmailAddress() {
        viewModel.onProviderChosen(ProviderChoice.Service(CalDavProvider.POSTEO))
        assertTrue(at<AddAccountStep.EnterAddress>().asksForEmail)
    }

    @Test
    fun googleIsRefusedWithAnExplanation() {
        viewModel.onProviderChosen(ProviderChoice.Service(CalDavProvider.GOOGLE))

        assertEquals(AddAccountStep.ChooseProvider(ProviderChoice.Service(CalDavProvider.GOOGLE)), step)
        assertEquals(ServerQuirk.GOOGLE_UNSUPPORTED, state.quirk)
    }

    @Test
    fun aGmailAddressTypedByHandIsRefusedWithoutAnyRequest() {
        otherServer("chuck@gmail.com")

        at<AddAccountStep.EnterAddress>()
        assertEquals(AddAccountMessage.GoogleUnsupported, state.fatal)
        assertTrue(gateway.discoveries.isEmpty())
    }

    @Test
    fun icloudFirstExplainsTheAppPassword() {
        val icloud = ProviderChoice.Service(CalDavProvider.ICLOUD)
        viewModel.onProviderChosen(icloud)

        assertEquals(AddAccountStep.PrepareAccess(icloud, ServerQuirk.ICLOUD_APP_SPECIFIC_PASSWORD), step)
        assertEquals(5, state.totalSteps)
        assertEquals(2, state.stepNumber)

        viewModel.onSetupAcknowledged()
        assertTrue(at<AddAccountStep.EnterAddress>().asksForEmail)
        assertEquals(3, state.stepNumber)

        assertTrue(viewModel.onBackWithin())
        at<AddAccountStep.PrepareAccess>()
        assertTrue(viewModel.onBackWithin())
        assertEquals(AddAccountStep.ChooseProvider(icloud), step)
    }

    // --- Étape 2 : l'adresse ---

    @Test
    fun anEmptyAddressGoesNowhere() {
        otherServer("   ")
        at<AddAccountStep.EnterAddress>()
        assertTrue(gateway.discoveries.isEmpty())
    }

    @Test
    fun anAddressThatIsNotAServerSaysWhy() {
        gateway.onDiscover = { CalDavDiscovery.Outcome.NotCalDav(Cause.NOT_A_DAV_SERVER, "pas de DAV") }
        otherServer()

        val address = at<AddAccountStep.EnterAddress>()
        assertEquals(Cause.NOT_A_DAV_SERVER, address.error)
        assertEquals(server.toString(), address.input)
    }

    @Test
    fun anUnreachableServerSaysSo() {
        gateway.onDiscover = { CalDavDiscovery.Outcome.Failed(Cause.UNREACHABLE, "pas de réseau") }
        otherServer()
        assertEquals(Cause.UNREACHABLE, at<AddAccountStep.EnterAddress>().error)
    }

    @Test
    fun anEmailThatLeadsNowhereAsksForTheServerAddressOnce() {
        gateway.onDiscover = { CalDavDiscovery.Outcome.NotCalDav(Cause.NOT_A_DAV_SERVER, "rien") }
        viewModel.onProviderChosen(ProviderChoice.Service(CalDavProvider.POSTEO))
        viewModel.onAddressChanged("chuck@posteo.de")
        viewModel.onAddressSubmitted()

        val manual = at<AddAccountStep.EnterAddress>()
        assertTrue(manual.manualServer)
        assertFalse(manual.asksForEmail)
        assertEquals("", manual.input)

        // L'adresse du serveur, puis le nom déjà rempli avec l'adresse e-mail.
        passwordServer()
        viewModel.onAddressChanged("https://posteo.de:8443")
        viewModel.onAddressSubmitted()
        assertEquals("chuck@posteo.de", at<AddAccountStep.EnterCredentials>().username)

        // Retour, retour : on revient à l'adresse e-mail.
        assertTrue(viewModel.onBackWithin())
        assertTrue(viewModel.onBackWithin())
        assertEquals("chuck@posteo.de", at<AddAccountStep.EnterAddress>().input)
        assertTrue(at<AddAccountStep.EnterAddress>().asksForEmail)
    }

    // --- Adresse en http ---

    @Test
    fun anHttpAddressNeedsAnExplicitAgreement() {
        gateway.onDiscover = { discovery ->
            if (discovery.trust.allowCleartext) found(courses) else CalDavDiscovery.Outcome.Failed(Cause.INSECURE, "http")
        }
        otherServer("http://nas.local")

        assertEquals(AddAccountStep.ConfirmCleartext("http://nas.local"), step)
        assertFalse(gateway.discoveries.single().trust.allowCleartext)

        viewModel.onCleartextConfirmed()

        assertTrue(gateway.discoveries.last().trust.allowCleartext)
    }

    @Test
    fun refusingHttpGoesBackToTheAddress() {
        gateway.onDiscover = { CalDavDiscovery.Outcome.Failed(Cause.INSECURE, "http") }
        otherServer("http://nas.local")

        assertTrue(viewModel.onBackWithin())

        assertEquals("http://nas.local", at<AddAccountStep.EnterAddress>().input)
        assertEquals(1, gateway.discoveries.size)
    }

    @Test
    fun theAgreementForOneAddressDoesNotCoverAnother() {
        gateway.onDiscover = { CalDavDiscovery.Outcome.Failed(Cause.INSECURE, "http") }
        otherServer("http://nas.local")
        viewModel.onCleartextConfirmed()
        assertTrue(gateway.discoveries.last().trust.allowCleartext)

        viewModel.onAddressChanged("http://autre.local")
        viewModel.onAddressSubmitted()

        assertFalse(gateway.discoveries.last().trust.allowCleartext)
        assertEquals(AddAccountStep.ConfirmCleartext("http://autre.local"), step)
    }

    // --- Certificat auto-signé ---

    @Test
    fun anUnknownCertificateIsShownBeforeBeingTrusted() {
        gateway.onDiscover = { discovery ->
            when {
                discovery.trust.pinnedCertificates.isEmpty() -> CalDavDiscovery.Outcome.UntrustedCertificate(certificate)
                discovery.credentials == null -> CalDavDiscovery.Outcome.NeedsAuthentication(emptyList())
                else -> found(courses)
            }
        }
        otherServer("https://nas.local")

        assertEquals(AddAccountStep.TrustCertificate(certificate), step)
        assertEquals(2, state.stepNumber)

        viewModel.onCertificateTrusted()

        at<AddAccountStep.EnterCredentials>()
        assertEquals(setOf(certificate.fingerprint.lowercase()), gateway.discoveries.last().trust.pinnedCertificates)

        signInWithPassword()
        viewModel.onSave()

        at<AddAccountStep.Summary>()
        assertEquals(setOf(certificate.fingerprint.lowercase()), db.accounts().single().trustedCertificates)
    }

    @Test
    fun refusingTheCertificateSendsNothingMore() {
        gateway.onDiscover = { CalDavDiscovery.Outcome.UntrustedCertificate(certificate) }
        otherServer("https://nas.local")

        assertTrue(viewModel.onBackWithin())

        assertEquals("https://nas.local", at<AddAccountStep.EnterAddress>().input)
        assertEquals(1, gateway.discoveries.size)
        assertTrue(db.accounts().isEmpty())
    }

    // --- Étape 3 : nom d'utilisateur et mot de passe ---

    @Test
    fun aPlainCalDavServerAsksForUsernameAndPassword() {
        passwordServer()
        otherServer()

        assertEquals(AddAccountStep.EnterCredentials(), step)
        assertEquals(3, state.stepNumber)
        assertEquals(listOf(server), gateway.loginFlowsStarted)
    }

    @Test
    fun incompleteCredentialsAreNotSent() {
        passwordServer()
        otherServer()
        val before = gateway.discoveries.size

        viewModel.onUsernameChanged("chuck")
        viewModel.onCredentialsSubmitted()

        assertEquals(before, gateway.discoveries.size)
    }

    @Test
    fun aWrongPasswordIsSaidAndClearedFromTheField() {
        passwordServer()
        otherServer()

        signInWithPassword("mauvais")

        val credentials = at<AddAccountStep.EnterCredentials>()
        assertEquals(AddAccountMessage.CredentialsRejected, credentials.error)
        assertEquals("chuck", credentials.username)
        assertEquals("", credentials.password)
        assertTrue(db.accounts().isEmpty())
    }

    @Test
    fun thePasswordIsOnlySentToTheServerTyped() {
        passwordServer()
        otherServer()
        signInWithPassword()

        val sent = gateway.discoveries.last().credentials!!
        assertEquals("chuck", sent.username)
        assertEquals(server.host, sent.origin.host)
        assertEquals(server.toString(), gateway.discoveries.last().target)
    }

    @Test
    fun aRejectedIcloudPasswordRemindsTheAppPassword() {
        gateway.onDiscover = { discovery ->
            if (discovery.credentials == null) CalDavDiscovery.Outcome.NeedsAuthentication(emptyList()) else CalDavDiscovery.Outcome.Unauthenticated
        }
        viewModel.onProviderChosen(ProviderChoice.Service(CalDavProvider.ICLOUD))
        viewModel.onSetupAcknowledged()
        viewModel.onAddressChanged("chuck@icloud.com")
        viewModel.onAddressSubmitted()
        // Rappel dès la saisie, et après le refus.
        assertEquals(AddAccountMessage.Quirk(ServerQuirk.ICLOUD_APP_SPECIFIC_PASSWORD), at<AddAccountStep.EnterCredentials>().error)

        signInWithPassword("mot de passe du compte")

        assertEquals(AddAccountMessage.Quirk(ServerQuirk.ICLOUD_APP_SPECIFIC_PASSWORD), at<AddAccountStep.EnterCredentials>().error)
    }

    @Test
    fun listsKeptOnAnotherDomainAreExplained() {
        gateway.onDiscover = { discovery ->
            CalDavDiscovery.Outcome.NeedsAuthentication(if (discovery.credentials == null) emptyList() else listOf("autre-domaine.net"))
        }
        otherServer()
        signInWithPassword()

        assertEquals(AddAccountMessage.OutsideCredentialScope("autre-domaine.net"), at<AddAccountStep.EnterCredentials>().error)
    }

    // --- Étape 4 : les listes ---

    @Test
    fun writableListsAreTickedAndReadOnlyOnesAreNot() {
        passwordServer(collections = arrayOf(courses, maison, partagee))
        otherServer()
        signInWithPassword()

        val lists = at<AddAccountStep.ChooseLists>()
        assertEquals(listOf(courses, maison, partagee), lists.collections)
        assertEquals(setOf(courses.url, maison.url), lists.selected)
        assertEquals(4, state.stepNumber)
    }

    @Test
    fun savingKeepsOnlyTheTickedLists() {
        passwordServer(collections = arrayOf(courses, maison, partagee))
        otherServer()
        signInWithPassword()

        viewModel.onListToggled(maison.url)
        viewModel.onListToggled(partagee.url)
        viewModel.onSave()

        val summary = at<AddAccountStep.Summary>()
        assertEquals("cloud.exemple.fr", summary.title)
        assertEquals("Nextcloud", summary.secondary)
        assertEquals("chuck", summary.username)
        assertEquals(listOf("Courses", "Partagée"), summary.lists)
        assertNull(state.stepNumber)

        val account = db.accounts().single()
        assertEquals("chuck@cloud.exemple.fr", account.name)
        assertFalse(account.secret.orEmpty().contains("s3cret"))
        assertEquals(SecretCipher.Secret.Present("s3cret"), cipher.decrypt(account.secret))
        assertEquals(listOf("Courses", "Partagée"), db.lists(account.id).map { it.name })
        assertEquals(1, scheduler.syncNowCount)

        viewModel.onSummaryDone()
        assertEquals(AddAccountStep.Done, step)
    }

    @Test
    fun aServerWithoutAnyTaskListSaysSo() {
        passwordServer(collections = emptyArray())
        otherServer()
        signInWithPassword()

        at<AddAccountStep.EnterAddress>()
        assertEquals(AddAccountMessage.NoUsableLists, state.fatal)
    }

    @Test
    fun theSameAccountTwiceIsRefused() {
        passwordServer()
        otherServer()
        signInWithPassword()
        viewModel.onSave()
        viewModel.onStartOver()

        otherServer()
        signInWithPassword()
        viewModel.onSave()

        assertEquals(AddAccountMessage.AlreadyExists, state.fatal)
        assertEquals(1, db.accounts().size)
    }

    @Test
    fun aPhoneThatCannotEncryptSavesNothing() {
        cipher.working = false
        passwordServer()
        otherServer()
        signInWithPassword()
        viewModel.onSave()

        assertEquals(AddAccountMessage.KeystoreRefused, state.fatal)
        assertTrue(db.accounts().isEmpty())
    }

    @Test
    fun goingBackFromTheListsForgetsThePassword() {
        passwordServer()
        otherServer()
        signInWithPassword()

        assertTrue(viewModel.onBackWithin())
        at<AddAccountStep.EnterAddress>()
        viewModel.onAddressSubmitted()

        assertEquals("le mot de passe n'est pas renvoyé tout seul", null, gateway.discoveries.last().credentials)
        assertEquals(AddAccountStep.EnterCredentials(), step)
    }

    // --- Connexion par le navigateur (Nextcloud) ---

    @Test
    fun aNextcloudOpensItsSignInPageInTheBrowser() = runTest {
        gateway.loginFlow = flow
        otherServer()

        assertEquals(AddAccountStep.WaitingForBrowser(), step)
        assertEquals(flow.loginUrl, state.openInBrowser)
        assertEquals(3, state.stepNumber)

        viewModel.onBrowserLaunched()
        assertNull(state.openInBrowser)
        assertEquals("rien n'est demandé avant deux secondes", 0, gateway.polls)
    }

    @Test
    fun approvingInTheBrowserLeadsToTheLists() = runTest {
        gateway.loginFlow = flow
        gateway.pollResults += listOf(NextcloudLoginFlow.PollResult.Pending, approved())
        gateway.onDiscover = { discovery ->
            if (discovery.credentials == null) CalDavDiscovery.Outcome.NeedsAuthentication(emptyList()) else found(courses, partagee)
        }
        otherServer()
        viewModel.onBrowserLaunched()

        advance(POLL)
        at<AddAccountStep.WaitingForBrowser>()
        advance(POLL)

        at<AddAccountStep.ChooseLists>()
        val sent = gateway.discoveries.last().credentials!!
        assertEquals("chuck", sent.username)
        assertEquals("mot-de-passe-d-appli", sent.password)

        viewModel.onSave()
        advance(POLL * 3)

        at<AddAccountStep.Summary>()
        assertEquals(SecretCipher.Secret.Present("mot-de-passe-d-appli"), cipher.decrypt(db.accounts().single().secret))
        assertTrue("le mot de passe gardé par le compte n'est pas rendu", gateway.revokedIssued.isEmpty())
        assertEquals("on ne redemande plus rien au serveur", 2, gateway.polls)
    }

    @Test
    fun aMintedPasswordThatEndsUpUnusedIsHandedBack() = runTest {
        gateway.loginFlow = flow
        gateway.pollResults += approved()
        gateway.onDiscover = { discovery ->
            if (discovery.credentials == null) CalDavDiscovery.Outcome.NeedsAuthentication(emptyList()) else found(courses)
        }
        otherServer()
        advance(POLL)
        at<AddAccountStep.ChooseLists>()

        // L'utilisateur renonce avant d'enregistrer.
        viewModel.onStartOver()

        val handedBack = gateway.revokedIssued.single()
        assertEquals("mot-de-passe-d-appli", handedBack.password)
        assertEquals(server, handedBack.origin)
        assertTrue(db.accounts().isEmpty())
        assertEquals(AddAccountStep.ChooseProvider(), step)
    }

    @Test
    fun anApprovalThatNeverComesExpires() = runTest {
        gateway.loginFlow = flow
        gateway.pollResults += NextcloudLoginFlow.PollResult.Expired("trop tard")
        otherServer()

        advance(POLL)

        assertEquals(AddAccountMessage.BrowserApprovalExpired, at<AddAccountStep.WaitingForBrowser>().error)

        // « Réessayer » demande une nouvelle page au serveur.
        viewModel.onBrowserRetry()
        assertEquals(2, gateway.loginFlowsStarted.size)
        assertEquals(flow.loginUrl, state.openInBrowser)
        assertNull(at<AddAccountStep.WaitingForBrowser>().error)
    }

    @Test
    fun aServerUnderMaintenanceSaysSoAndCanBeRetried() = runTest {
        gateway.loginFlow = flow
        gateway.pollResults += NextcloudLoginFlow.PollResult.Failed(NextcloudLoginFlow.PollResult.Cause.MAINTENANCE, "503")
        otherServer()
        advance(POLL)

        assertEquals(AddAccountMessage.BrowserMaintenance, at<AddAccountStep.WaitingForBrowser>().error)

        viewModel.onBrowserRetry()
        assertEquals("la même page est rouverte", 1, gateway.loginFlowsStarted.size)
        assertEquals(flow.loginUrl, state.openInBrowser)
    }

    @Test
    fun withoutABrowserThePasswordFormIsOffered() = runTest {
        gateway.loginFlow = flow
        otherServer()

        viewModel.onBrowserUnavailable()
        assertEquals(AddAccountMessage.BrowserUnavailable, at<AddAccountStep.WaitingForBrowser>().error)

        viewModel.onBrowserCancelled()
        assertEquals(AddAccountStep.EnterCredentials(), step)
        advance(POLL * 3)
        assertEquals("on ne demande plus rien au serveur", 0, gateway.polls)
    }

    @Test
    fun goingBackFromTheBrowserStopsAsking() = runTest {
        gateway.loginFlow = flow
        otherServer()

        assertTrue(viewModel.onBackWithin())
        advance(POLL * 3)

        at<AddAccountStep.EnterAddress>()
        assertEquals(0, gateway.polls)
        assertNull(state.openInBrowser)
    }

    @Test
    fun aSignInPageOnAnotherHostIsShownBeforeOpening() = runTest {
        val mismatch = NextcloudLoginFlow.HostMismatch(expected = "cloud.exemple.fr", actual = "interne.lan")
        gateway.loginFlow = flow.copy(hostMismatch = mismatch)
        otherServer()

        assertEquals(AddAccountStep.ConfirmBrowser(hostMismatch = mismatch, insecure = false), step)
        assertNull("rien ne s'ouvre sans accord", state.openInBrowser)

        viewModel.onBrowserConfirmed()

        assertEquals(AddAccountStep.WaitingForBrowser(hostMismatch = mismatch), step)
        assertEquals(flow.loginUrl, state.openInBrowser)
    }

    @Test
    fun aSignInPageInHttpIsShownBeforeOpening() = runTest {
        gateway.loginFlow = flow.copy(loginUrl = "http://nas.local/index.php/login/v2/flow/abc".toHttpUrl())
        otherServer()

        assertEquals(AddAccountStep.ConfirmBrowser(insecure = true), step)

        assertTrue(viewModel.onBackWithin())
        at<AddAccountStep.EnterAddress>()
        viewModel.onBrowserConfirmed()
        at<AddAccountStep.EnterAddress>()
    }

    // --- Se reconnecter ---

    @Test
    fun signingInAgainKeepsTheAccountAndItsLists() = runTest {
        passwordServer()
        otherServer()
        signInWithPassword()
        viewModel.onSave()
        val account = db.accounts().single()
        db.updateAccount(account.copy(needsSignIn = true))

        // Le mot de passe a changé sur le serveur.
        passwordServer("nouveau")
        viewModel.startReauthentication(account.id)

        val address = at<AddAccountStep.EnterAddress>()
        assertTrue(state.reauthenticating)
        assertEquals("https://cloud.exemple.fr", address.input)
        assertFalse("retour : l'écran se ferme", viewModel.onBackWithin())

        viewModel.onAddressSubmitted()
        assertEquals("chuck", at<AddAccountStep.EnterCredentials>().username)
        viewModel.onPasswordChanged("nouveau")
        viewModel.onCredentialsSubmitted()

        assertEquals("pas de choix de listes : on a fini", AddAccountStep.Done, step)
        val after = db.accounts().single()
        assertEquals(account.id, after.id)
        assertFalse(after.needsSignIn)
        assertEquals(SecretCipher.Secret.Present("nouveau"), cipher.decrypt(after.secret))
        assertEquals(listOf("Courses"), db.lists(after.id).map { it.name })
    }

    @Test
    fun signingInAgainKeepsWhatTheAccountAlreadyAccepted() = runTest {
        gateway.onDiscover = { discovery ->
            when {
                !discovery.trust.allowCleartext -> CalDavDiscovery.Outcome.Failed(Cause.INSECURE, "http")
                discovery.credentials == null -> CalDavDiscovery.Outcome.NeedsAuthentication(emptyList())
                else -> found(
                    collection("courses", "Courses", base = "http://nas.local".toHttpUrl()),
                    principal = "http://nas.local/dav/principals/chuck/".toHttpUrl(),
                )
            }
        }
        otherServer("http://nas.local")
        viewModel.onCleartextConfirmed()
        signInWithPassword()
        viewModel.onSave()
        val account = db.accounts().single()
        assertTrue(account.allowCleartext)

        viewModel.startReauthentication(account.id)
        assertEquals("http://nas.local", at<AddAccountStep.EnterAddress>().input)
        viewModel.onAddressSubmitted()

        // Pas de nouvelle question sur le http : il était déjà accepté pour cette adresse.
        at<AddAccountStep.EnterCredentials>()
        assertTrue(gateway.discoveries.last().trust.allowCleartext)
    }

    // --- Outils ---

    private fun TestScope.advance(millis: Long) {
        advanceTimeBy(millis)
        testScheduler.runCurrent()
    }

    private companion object {
        const val POLL = 2_000L
    }
}
