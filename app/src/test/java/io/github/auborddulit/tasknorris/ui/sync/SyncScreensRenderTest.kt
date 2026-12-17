package io.github.auborddulit.tasknorris.ui.sync

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.jeanlucmakiola.caldav.CalDavDiscovery
import de.jeanlucmakiola.caldav.CalDavProvider
import de.jeanlucmakiola.caldav.CalendarComponent
import de.jeanlucmakiola.caldav.CollectionInfo
import de.jeanlucmakiola.caldav.NextcloudLoginFlow
import de.jeanlucmakiola.caldav.ServerCertificate
import de.jeanlucmakiola.caldav.ServerTrust
import io.github.auborddulit.kit.KitTheme
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.data.sync.NoticeRecord
import io.github.auborddulit.tasknorris.data.sync.SyncAccounts
import io.github.auborddulit.tasknorris.data.sync.SyncDatabase
import io.github.auborddulit.tasknorris.domain.DisplayPreferences
import io.github.auborddulit.tasknorris.domain.ListChoice
import io.github.auborddulit.tasknorris.domain.SyncMode
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.fakes.FakeAppSettings
import io.github.auborddulit.tasknorris.fakes.FakeCalDavGateway
import io.github.auborddulit.tasknorris.fakes.FakeSecretCipher
import io.github.auborddulit.tasknorris.fakes.FakeSyncScheduler
import io.github.auborddulit.tasknorris.ui.about.AboutScreen
import io.github.auborddulit.tasknorris.ui.main.WelcomeProblem
import io.github.auborddulit.tasknorris.ui.settings.AgendulaSummary
import io.github.auborddulit.tasknorris.ui.settings.AppSettingsScreen
import io.github.auborddulit.tasknorris.ui.welcome.WelcomeAction
import io.github.auborddulit.tasknorris.ui.welcome.WelcomeScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Les nouveaux écrans, réellement affichés (en français) : aucun ne plante, les
 * textes attendus sont là, et l'assistant se parcourt du début à la fin au doigt.
 * Le réseau est faux : rien ne sort de la machine.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-w411dp-h891dp")
class SyncScreensRenderTest {

    // L'activité vide qui porte les écrans n'est pas dans le manifeste de l'appli : on la déclare pour le test.
    @get:Rule(order = 0)
    val hostActivity = object : TestWatcher() {
        override fun starting(description: Description) {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager)
                .addActivityIfNotPresent(ComponentName(app.packageName, ComponentActivity::class.java.name))
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val db = SyncDatabase(app, name = null)
    private val cipher = FakeSecretCipher()
    private val scheduler = FakeSyncScheduler()
    private val gateway = FakeCalDavGateway()
    private val accounts = SyncAccounts(db, cipher, gateway, scheduler, Dispatchers.Unconfined)
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val wizard by lazy { AddAccountViewModel(accounts, gateway, appScope) }
    private val settings = FakeAppSettings(SyncMode.BuiltIn)
    private val syncSettings by lazy { SyncSettingsViewModel(settings, { accounts }, { scheduler }, appScope) }

    private val server = "https://cloud.exemple.fr".toHttpUrl()
    private val principal = "https://cloud.exemple.fr/remote.php/dav/principals/users/chuck/".toHttpUrl()
    private val courses = collection("courses", "Courses")
    private val partagee = collection("partagee", "Partagée", readOnly = true)

    private fun collection(slug: String, name: String, readOnly: Boolean = false) = CollectionInfo(
        url = server.resolve("/remote.php/dav/calendars/chuck/$slug/")!!,
        displayName = name,
        color = null,
        components = setOf(CalendarComponent.TODO),
        readOnly = readOnly,
        isShared = readOnly,
        supportsSyncCollection = false,
        maxResourceSize = null,
    )

    private fun found(vararg collections: CollectionInfo) = CalDavDiscovery.Outcome.Found(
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

    @After
    fun tearDown() {
        appScope.cancel()
        db.close()
    }

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun show(content: @Composable () -> Unit) = compose.setContent { KitTheme { content() } }

    private fun shown(@StringRes id: Int, vararg args: Any) =
        compose.onAllNodesWithText(text(id, *args), substring = true).onFirst().assertExists()

    private fun shown(value: String) = compose.onAllNodesWithText(value, substring = true).onFirst().assertExists()

    private fun tap(@StringRes id: Int) = compose.onNodeWithText(text(id)).performScrollTo().performClick()

    /** Un champ dont le texte affiché à l'écran contient [value]. */
    private fun showsInClear(value: String) = SemanticsMatcher("affiche « $value »") { node ->
        node.config.getOrNull(SemanticsProperties.EditableText)?.text?.contains(value) == true
    }

    private fun passwordServer() {
        gateway.onDiscover = { discovery ->
            when (discovery.credentials?.password) {
                null -> CalDavDiscovery.Outcome.NeedsAuthentication(listOf(server.host))
                "s3cret" -> found(courses, partagee)
                else -> CalDavDiscovery.Outcome.Unauthenticated
            }
        }
    }

    private fun account(): Long = runBlocking {
        val outcome = accounts.create("chuck", "s3cret", found(courses, partagee), listOf(courses), ServerTrust.DEFAULT)
        (outcome as SyncAccounts.Outcome.Created).accountId
    }

    // --- Choix du mode ---

    @Test
    fun theModeChooserOffersBothModes() {
        var chosen: SyncMode? = null
        // Comme dans l'appli : l'écran défile si le téléphone est petit ou le texte grand.
        show { ModeChoiceScreen(onChosen = { chosen = it }, modifier = Modifier.verticalScroll(rememberScrollState())) }

        shown(R.string.mode_choose_title)
        shown(R.string.mode_agendula)
        shown(R.string.mode_agendula_body)
        tap(R.string.mode_builtin)

        assertEquals(SyncMode.BuiltIn, chosen)
    }

    // --- Assistant « Ajouter un compte » ---

    @Test
    fun theWizardGoesFromTheServiceToTheSavedAccountByTouch() {
        passwordServer()
        var closed = false
        show { AddAccountScreen(reauthenticate = null, onClose = { closed = true }, viewModel = wizard) }

        // 1. Le service : tous ceux d'Agendula sont proposés.
        shown(R.string.add_account_title)
        shown(R.string.add_account_step_of, 1, 4)
        CalDavProvider.selectable.forEach { compose.onNodeWithText(it.label).performScrollTo().assertExists() }
        tap(R.string.add_account_provider_other)

        // 2. L'adresse.
        shown(R.string.add_account_step_of, 2, 4)
        compose.onNode(hasSetTextAction()).performTextInput(server.toString())
        tap(R.string.add_account_continue)

        // 3. Le nom et le mot de passe : un mauvais mot de passe est dit, puis le bon passe.
        shown(R.string.add_account_step_of, 3, 4)
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("chuck")
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("mauvais")
        tap(R.string.add_account_sign_in)
        shown(R.string.add_account_error_credentials_rejected)
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("s3cret")
        // Le mot de passe saisi n'est jamais affiché en clair.
        compose.onAllNodes(showsInClear("s3cret")).assertCountEquals(0)
        compose.onAllNodes(showsInClear("••••••")).assertCountEquals(1)
        tap(R.string.add_account_sign_in)

        // 4. Les listes.
        shown(R.string.add_account_step_of, 4, 4)
        shown("Courses")
        shown("Partagée")
        tap(R.string.add_account_save)

        // Résumé, puis fin.
        shown(R.string.add_account_summary_title)
        shown("cloud.exemple.fr")
        tap(R.string.add_account_summary_done)
        compose.waitForIdle()

        assertTrue(closed)
        assertEquals(listOf("Courses"), db.lists(db.accounts().single().id).map { it.name })
    }

    @Test
    fun everySpecialStepOfTheWizardIsDisplayed() {
        show { AddAccountScreen(reauthenticate = null, onClose = {}, viewModel = wizard) }
        compose.waitForIdle()

        // Google : refusé avec une explication.
        compose.runOnIdle { wizard.onProviderChosen(ProviderChoice.Service(CalDavProvider.GOOGLE)) }
        shown(R.string.add_account_provider_unsupported)

        // iCloud : l'étape qui explique le mot de passe d'application.
        compose.runOnIdle { wizard.onProviderChosen(ProviderChoice.Service(CalDavProvider.ICLOUD)) }
        shown(R.string.add_account_setup_icloud_title)
        shown(R.string.add_account_step_of, 2, 5)
        compose.runOnIdle { wizard.onSetupAcknowledged() }
        shown(R.string.add_account_email_title)

        // Adresse en http : avertissement.
        gateway.onDiscover = { CalDavDiscovery.Outcome.Failed(CalDavDiscovery.Outcome.Cause.INSECURE, "http") }
        compose.runOnIdle {
            wizard.onProviderChosen(ProviderChoice.OtherServer)
            wizard.onAddressChanged("http://nas.local")
            wizard.onAddressSubmitted()
        }
        shown(R.string.add_account_cleartext_title)
        shown(R.string.add_account_cleartext_connect)
        shown(R.string.add_account_change_address)

        // Certificat auto-signé : son empreinte est montrée.
        val certificate = ServerCertificate("AB".repeat(32), "CN=nas.local", "CN=nas.local", notAfterMillis = 1_900_000_000_000)
        gateway.onDiscover = { CalDavDiscovery.Outcome.UntrustedCertificate(certificate) }
        compose.runOnIdle {
            wizard.onAddressChanged("https://nas.local")
            wizard.onAddressSubmitted()
        }
        shown(R.string.add_account_certificate_title)
        shown(certificate.displayFingerprint)
        shown(R.string.add_account_certificate_trust)
        shown(R.string.add_account_certificate_decline)
        compose.runOnIdle { wizard.onBackWithin() }

        // Erreur d'adresse.
        gateway.onDiscover = { CalDavDiscovery.Outcome.Failed(CalDavDiscovery.Outcome.Cause.UNREACHABLE, "réseau") }
        compose.runOnIdle { wizard.onAddressSubmitted() }
        shown(R.string.add_account_error_unreachable)

        // Nextcloud : page de connexion à confirmer, puis attente du navigateur.
        gateway.onDiscover = { CalDavDiscovery.Outcome.NeedsAuthentication(emptyList()) }
        gateway.loginFlow = flow.copy(hostMismatch = NextcloudLoginFlow.HostMismatch("cloud.exemple.fr", "interne.lan"))
        compose.runOnIdle {
            wizard.onAddressChanged(server.toString())
            wizard.onAddressSubmitted()
        }
        shown(R.string.add_account_browser_confirm_title)
        shown("interne.lan")
        compose.runOnIdle { wizard.onBrowserConfirmed() }
        shown(R.string.add_account_browser_title)
        shown(R.string.add_account_browser_use_password)
        compose.runOnIdle { wizard.onBrowserUnavailable() }
        shown(R.string.add_account_browser_error_unavailable)
    }

    // --- Accueil ---

    @Test
    fun theWelcomeScreenExplainsEachBuiltInSituation() {
        val actions = mutableListOf<WelcomeAction>()
        var problem: WelcomeProblem = WelcomeProblem.NoAccount
        show { WelcomeScreen(problem, onAction = { actions += it }) }
        shown(R.string.welcome_no_account_title)
        tap(R.string.settings_sync_add_account)
        tap(R.string.mode_agendula)
        assertEquals(listOf(WelcomeAction.AddAccount, WelcomeAction.SwitchMode(SyncMode.Agendula)), actions)
    }

    @Test
    fun theWelcomeScreenOffersBuiltInSyncWhenAgendulaIsMissing() {
        val actions = mutableListOf<WelcomeAction>()
        show { WelcomeScreen(WelcomeProblem.NotInstalled, onAction = { actions += it }) }
        tap(R.string.welcome_use_builtin_button)
        assertEquals(listOf<WelcomeAction>(WelcomeAction.SwitchMode(SyncMode.BuiltIn)), actions)
    }

    @Test
    fun theOtherBuiltInWelcomeScreensAreDisplayed() {
        show {
            Column {
                WelcomeScreen(WelcomeProblem.NoSyncedLists, onAction = {}, modifier = Modifier.weight(1f))
                WelcomeScreen(WelcomeProblem.StorageError, onAction = {}, modifier = Modifier.weight(1f))
            }
        }
        shown(R.string.welcome_no_synced_lists_title)
        shown(R.string.welcome_storage_error_title)
    }

    // --- Réglages ---

    @Test
    fun theSettingsShowTheSyncSectionForBuiltInSync() {
        account()
        var mode: SyncMode? = null
        var addAccount = false
        val list = TaskList(SyncMode.FIRST_BUILT_IN_LIST_ID, "Courses", 0, visible = true, accountName = "chuck@cloud.exemple.fr")
        show {
            AppSettingsScreen(
                choices = listOf(ListChoice(list, shown = true)),
                display = DisplayPreferences(),
                agendula = AgendulaSummary(problem = null, accounts = emptyList()),
                syncMode = SyncMode.BuiltIn,
                syncSettings = syncSettings,
                onSyncMode = { mode = it },
                onAccount = {},
                onAddAccount = { addAccount = true },
                onBack = {},
                onListShown = { _, _ -> },
                onOrderChanged = {},
                onDisplayChange = {},
                onThemeChange = {},
                onAccentChange = {},
                onAbout = {},
            )
        }
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.settings_sync_add_account)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.settings_sync_frequency)).performScrollTo().assertExists()
        compose.onNodeWithText(text(R.string.menu_sync_now)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.mode_agendula_short)).performScrollTo().performClick()

        assertTrue(addAccount)
        assertEquals(1 + 1, scheduler.syncNowCount)
        assertEquals(SyncMode.Agendula, mode)
    }

    @Test
    fun theAccountScreenShowsItsStateAndNotices() {
        val id = account()
        db.setNeedsSignIn(id, true)
        db.addNotices(
            id,
            listOf(
                NoticeRecord(accountId = id, kind = NoticeRecord.Kind.DISCARDED_EDIT, listName = "Courses", title = "Lait", detail = "SERVER_NEWER", at = 1),
                NoticeRecord(accountId = id, kind = NoticeRecord.Kind.QUARANTINED, listName = "Courses", title = "Pain", detail = "upload refused: 500", at = 2),
            ),
        )
        db.notifyChanged()
        var signIn = false
        show { AccountScreen(id, syncSettings, onBack = {}, onLists = {}, onSignIn = { signIn = true }) }
        compose.waitForIdle()

        shown("cloud.exemple.fr")
        shown(R.string.account_status_sign_in)
        shown("Lait")
        shown("Pain")
        compose.onNodeWithText(text(R.string.account_sign_in_again)).performScrollTo().performClick()
        assertTrue(signIn)

        // Retirer le compte demande une confirmation.
        compose.onNodeWithText(text(R.string.account_remove)).performScrollTo().performClick()
        shown(R.string.account_remove_title, "chuck@cloud.exemple.fr")
        shown(R.string.account_remove_body)
        compose.onNodeWithText(text(R.string.account_remove_confirm)).performClick()
        compose.waitForIdle()
        assertTrue(db.accounts().isEmpty())
    }

    @Test
    fun theListsOfAnAccountCanBeChanged() {
        val id = account()
        gateway.onDiscover = { found(courses, partagee) }
        var back = false
        show { AccountListsScreen(id, syncSettings, onBack = { back = true }, onSignIn = {}) }
        compose.waitForIdle()

        shown("Courses")
        compose.onNodeWithText("Partagée").performScrollTo().performClick()
        tap(R.string.account_lists_save)
        compose.waitForIdle()

        assertTrue(back)
        assertEquals(listOf("Courses", "Partagée"), db.lists(id).map { it.name })
    }

    // --- À propos ---

    @Test
    fun aboutSaysWhatLeavesThePhoneInEachMode() {
        show {
            Column {
                Column(Modifier.weight(1f)) { AboutScreen(builtInSync = true, onBack = {}, onChangelog = {}, onOpenUrl = {}) }
                Column(Modifier.weight(1f)) { AboutScreen(builtInSync = false, onBack = {}, onChangelog = {}, onOpenUrl = {}) }
            }
        }
        compose.waitForIdle()
        compose.onAllNodesWithText(text(R.string.about_internet_builtin_title)).assertCountEquals(1)
        compose.onAllNodesWithText(text(R.string.about_internet_builtin_detail)).assertCountEquals(1)
        compose.onAllNodesWithText(text(R.string.about_internet_agendula_title)).assertCountEquals(1)
        // Le code repris est crédité dans les deux modes ; Agendula comme source des listes, seulement dans le sien.
        compose.onAllNodesWithText(text(R.string.about_credits_sync)).assertCountEquals(2)
        compose.onAllNodesWithText(text(R.string.about_credits_agendula)).assertCountEquals(1)
    }
}
