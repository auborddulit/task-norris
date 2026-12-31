package io.github.auborddulit.tasknorris.ui.sync

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import de.jeanlucmakiola.caldav.CalendarComponent
import de.jeanlucmakiola.caldav.CollectionInfo
import io.github.auborddulit.kit.KitTheme
import io.github.auborddulit.kit.nextcloud.Coffre
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.data.sync.AccountConnection
import io.github.auborddulit.tasknorris.data.sync.AccountRecord
import io.github.auborddulit.tasknorris.data.sync.ListRecord
import io.github.auborddulit.tasknorris.data.sync.NoticeRecord
import io.github.auborddulit.tasknorris.data.sync.SyncAccounts
import io.github.auborddulit.tasknorris.data.sync.SyncDatabase
import io.github.auborddulit.tasknorris.domain.DisplayPreferences
import io.github.auborddulit.tasknorris.domain.ListChoice
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.fakes.FakeAppSettings
import io.github.auborddulit.tasknorris.fakes.FakeCalDavGateway
import io.github.auborddulit.tasknorris.fakes.FakeChiffre
import io.github.auborddulit.tasknorris.fakes.FakeNextcloud
import io.github.auborddulit.tasknorris.fakes.FakeRangement
import io.github.auborddulit.tasknorris.fakes.FakeSecretCipher
import io.github.auborddulit.tasknorris.fakes.FakeSyncScheduler
import io.github.auborddulit.tasknorris.ui.about.AboutScreen
import io.github.auborddulit.tasknorris.ui.main.WelcomeProblem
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
import io.github.auborddulit.kit.base.R as KitR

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
    private val settings = FakeAppSettings()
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

    private fun account(): Long = runBlocking {
        val outcome = accounts.save("chuck", "s3cret", found(courses, partagee), listOf(courses))
        (outcome as SyncAccounts.Outcome.Saved).accountId
    }

    // --- Ajouter un compte ---

    private val nextcloud = FakeNextcloud()
    private val connection by lazy {
        AccountConnection(
            accounts, gateway, Coffre(FakeRangement(), FakeChiffre), nextcloud, appScope, Dispatchers.Unconfined, pollMillis = 1,
        )
    }

    private fun awaitText(@StringRes id: Int) = compose.waitUntil(5_000) {
        compose.onAllNodesWithText(text(id), substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun anAccountIsAddedByTouchFromTheAddressToTheLists() {
        gateway.onDiscover = { found(courses, partagee) }
        var closed = false
        show { AddAccountScreen(connection, startAddress = "", onClose = { closed = true }) }

        // L'écran du kit : une adresse, jamais de mot de passe.
        shown(R.string.add_account_intro)
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(1)
        compose.onNode(hasSetTextAction()).performTextInput("cloud.exemple.fr")
        tap(KitR.string.kit_connexion_bouton)
        awaitText(KitR.string.kit_connexion_attente)

        // La connexion est acceptée dans le navigateur : les listes.
        nextcloud.approved = true
        awaitText(R.string.add_account_lists_title)
        shown("Courses")
        shown("Partagée")
        tap(R.string.add_account_save)
        compose.waitUntil(5_000) { closed }

        assertEquals(listOf("Courses"), db.lists(db.accounts().single().id).map { it.name })
    }

    @Test
    fun aProblemIsExplainedAndCanBeRetried() {
        gateway.onDiscover = { found() }
        var closed = false
        show { AddAccountScreen(connection, startAddress = "cloud.exemple.fr", onClose = { closed = true }) }
        nextcloud.approved = true
        tap(KitR.string.kit_connexion_bouton)

        awaitText(R.string.add_account_error_no_usable_lists)
        shown(R.string.welcome_retry_button)
        tap(R.string.cancel)
        compose.waitUntil(5_000) { closed }
        assertTrue(db.accounts().isEmpty())
        assertEquals(1, nextcloud.revoked)
    }

    // --- Accueil ---

    @Test
    fun theWelcomeScreenOffersToAddAnAccount() {
        val actions = mutableListOf<WelcomeAction>()
        show { WelcomeScreen(WelcomeProblem.NoAccount, onAction = { actions += it }) }
        shown(R.string.welcome_no_account_title)
        tap(R.string.settings_sync_add_account)
        assertEquals(listOf<WelcomeAction>(WelcomeAction.AddAccount), actions)
    }

    @Test
    fun theOtherWelcomeScreensAreDisplayed() {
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
    fun theSettingsShowTheSyncSection() {
        account()
        var addAccount = false
        val list = TaskList(SyncDatabase.FIRST_LIST_ID, "Courses", 0, visible = true, accountName = "chuck@cloud.exemple.fr")
        show {
            AppSettingsScreen(
                choices = listOf(ListChoice(list, shown = true)),
                display = DisplayPreferences(),
                syncSettings = syncSettings,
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

        assertTrue(addAccount)
        assertEquals(1 + 1, scheduler.syncNowCount)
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
        compose.onNodeWithText(text(KitR.string.kit_connexion_se_reconnecter)).performScrollTo().performClick()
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
    fun aStoppedAccountSaysWhyAndCanStillBeRemoved() {
        val fastmail = db.insertAccount(
            AccountRecord(name = "chuck@fastmail.com", principalUrl = "https://caldav.fastmail.com/dav/", username = "chuck", secret = null),
        )
        db.insertList(ListRecord(accountId = fastmail, url = "https://caldav.fastmail.com/dav/c/", name = "Courses", color = 1))
        val maison = db.insertAccount(
            AccountRecord(name = "chuck@nas", principalUrl = "http://nas/remote.php/dav/", username = "chuck", secret = null),
        )
        var opened by mutableStateOf(fastmail)
        var address: String? = null
        show { AccountScreen(opened, syncSettings, onBack = {}, onLists = {}, onSignIn = { address = it.signInAddress }) }
        compose.waitForIdle()

        shown(R.string.account_status_stopped)
        shown(R.string.account_stopped_not_nextcloud)
        shown("Courses")
        compose.onAllNodesWithText(text(KitR.string.kit_connexion_se_reconnecter)).assertCountEquals(0)
        compose.onNodeWithText(text(R.string.account_remove)).performScrollTo().assertExists()

        opened = maison
        compose.waitForIdle()
        shown(R.string.account_stopped_not_https)
        tap(KitR.string.kit_connexion_se_reconnecter)
        assertEquals("https://nas", address)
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
    fun aboutSaysWhatLeavesThePhone() {
        show { AboutScreen(onBack = {}, onChangelog = {}, onOpenUrl = {}) }
        compose.waitForIdle()
        compose.onAllNodesWithText(text(R.string.about_internet_builtin_title)).assertCountEquals(1)
        compose.onAllNodesWithText(text(R.string.about_internet_builtin_detail)).assertCountEquals(1)
        compose.onAllNodesWithText(text(R.string.about_credits_sync)).assertCountEquals(1)
    }
}
