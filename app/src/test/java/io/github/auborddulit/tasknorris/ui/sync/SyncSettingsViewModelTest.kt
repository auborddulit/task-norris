package io.github.auborddulit.tasknorris.ui.sync

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.jeanlucmakiola.caldav.CalDavDiscovery
import de.jeanlucmakiola.caldav.CalendarComponent
import de.jeanlucmakiola.caldav.CollectionInfo
import de.jeanlucmakiola.caldav.ServerTrust
import io.github.auborddulit.tasknorris.data.sync.LocalTasksRepository
import io.github.auborddulit.tasknorris.data.sync.NoticeRecord
import io.github.auborddulit.tasknorris.data.sync.SyncAccounts
import io.github.auborddulit.tasknorris.data.sync.SyncDatabase
import io.github.auborddulit.tasknorris.domain.AppendPlan
import io.github.auborddulit.tasknorris.domain.SyncIntervals
import io.github.auborddulit.tasknorris.domain.SyncMode
import io.github.auborddulit.tasknorris.fakes.FakeAppSettings
import io.github.auborddulit.tasknorris.fakes.FakeCalDavGateway
import io.github.auborddulit.tasknorris.fakes.FakeSecretCipher
import io.github.auborddulit.tasknorris.fakes.FakeSyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** La section « Synchronisation » des réglages et l'écran d'un compte. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class SyncSettingsViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val db = SyncDatabase(ApplicationProvider.getApplicationContext(), name = null)
    private val cipher = FakeSecretCipher()
    private val scheduler = FakeSyncScheduler()
    private val gateway = FakeCalDavGateway()
    private val accounts = SyncAccounts(db, cipher, gateway, scheduler, dispatcher)
    private val repository = LocalTasksRepository(db, dispatcher)
    private val settings = FakeAppSettings(SyncMode.BuiltIn)
    private var created = 0
    private lateinit var appScope: CoroutineScope
    private lateinit var viewModel: SyncSettingsViewModel

    private val principal = "https://cloud.exemple.fr/remote.php/dav/principals/users/chuck/".toHttpUrl()
    private val courses = collection("courses", "Courses")
    private val maison = collection("maison", "Maison")

    private fun collection(slug: String, name: String) = CollectionInfo(
        url = "https://cloud.exemple.fr/remote.php/dav/calendars/chuck/$slug/".toHttpUrl(),
        displayName = name,
        color = null,
        components = setOf(CalendarComponent.TODO),
        readOnly = false,
        isShared = false,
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

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        gateway.onDiscover = { found(courses, maison) }
        viewModel = SyncSettingsViewModel(settings, { created++; accounts }, { scheduler }, appScope)
    }

    @After
    fun tearDown() {
        appScope.cancel()
        Dispatchers.resetMain()
        db.close()
    }

    private fun account(vararg synced: CollectionInfo = arrayOf(courses)): Long = runBlocking {
        val outcome = accounts.create("chuck", "s3cret", found(courses, maison), synced.toList(), ServerTrust.DEFAULT)
        (outcome as SyncAccounts.Outcome.Created).accountId
    }

    private fun TestScope.collect() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.summaries.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.notices.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.syncing.collect {} }
    }

    private val loaded get() = viewModel.lists.value as AccountListsState.Loaded

    @Test
    fun inAgendulaModeTheBuiltInSyncIsNeverCreated() = runTest {
        settings.syncMode.value = SyncMode.Agendula
        account()
        collect()

        assertTrue(viewModel.summaries.value.isEmpty())
        assertFalse(viewModel.syncing.value)
        assertEquals(0, created)
    }

    @Test
    fun accountsAreListedWithTheirLists() = runTest {
        val id = account(courses, maison)
        collect()

        val summary = viewModel.summaries.value.single()
        assertEquals(id, summary.id)
        assertEquals("cloud.exemple.fr", summary.host)
        assertEquals("chuck", summary.username)
        assertEquals(listOf("Courses", "Maison"), summary.listNames)
        assertFalse(summary.needsSignIn)
        assertEquals(0, summary.pendingChanges)
    }

    @Test
    fun theProgressFollowsTheRunningSync() = runTest {
        account()
        collect()
        assertFalse(viewModel.syncing.value)
        scheduler.running.value = true
        assertTrue(viewModel.syncing.value)
    }

    @Test
    fun syncNowAsksForASync() {
        viewModel.syncNow()
        assertEquals(1, scheduler.syncNowCount)
    }

    @Test
    fun changingTheFrequencyReschedulesTheBackgroundSync() = runTest {
        viewModel.setInterval(60)
        assertEquals(60, settings.syncIntervalMinutes.value)
        assertEquals(60, scheduler.periodicMinutes)

        viewModel.setInterval(SyncIntervals.MANUAL)
        assertEquals("« jamais » arrête la synchro en arrière-plan", SyncIntervals.MANUAL, scheduler.periodicMinutes)
    }

    @Test
    fun theListsOfAnAccountShowWhichOnesAreSynced() = runTest {
        val id = account(courses)

        viewModel.loadLists(id)

        assertEquals(listOf(courses, maison), loaded.collections)
        assertEquals(setOf(courses.url), loaded.selected)
        assertEquals("s3cret", gateway.discoveries.last().credentials!!.password)
    }

    @Test
    fun addingAListSyncsRightAway() = runTest {
        val id = account(courses)
        val before = scheduler.syncNowCount
        viewModel.loadLists(id)
        var done = false

        viewModel.toggleList(maison.url)
        viewModel.saveLists(id) { done = true }

        assertTrue(done)
        assertEquals(listOf("Courses", "Maison"), db.lists(id).map { it.name })
        assertEquals(before + 1, scheduler.syncNowCount)
    }

    @Test
    fun droppingAListWithUnsentChangesAsksFirst() = runTest {
        val id = account(courses, maison)
        val maisonId = db.lists(id).single { it.name == "Maison" }.id
        repository.appendTask(maisonId, "Ampoule", AppendPlan(1000, emptyMap()))
        viewModel.loadLists(id)
        var done = false

        viewModel.toggleList(maison.url)
        viewModel.saveLists(id) { done = true }

        assertEquals(DropListsWarning(pending = 1), viewModel.dropWarning.value)
        assertFalse(done)
        assertEquals("rien n'est encore retiré", 2, db.lists(id).size)

        viewModel.dismissDropWarning()
        assertNull(viewModel.dropWarning.value)
        assertEquals(2, db.lists(id).size)

        viewModel.saveLists(id) { done = true }
        viewModel.confirmDrop(id) { done = true }

        assertTrue(done)
        assertEquals(listOf("Courses"), db.lists(id).map { it.name })
    }

    @Test
    fun droppingAListWithNothingPendingAsksNothing() = runTest {
        val id = account(courses, maison)
        viewModel.loadLists(id)
        var done = false

        viewModel.toggleList(maison.url)
        viewModel.saveLists(id) { done = true }

        assertTrue(done)
        assertNull(viewModel.dropWarning.value)
        assertEquals(listOf("Courses"), db.lists(id).map { it.name })
    }

    @Test
    fun anAccountMustKeepAtLeastOneList() = runTest {
        val id = account(courses)
        viewModel.loadLists(id)
        var done = false

        viewModel.toggleList(courses.url)
        viewModel.saveLists(id) { done = true }

        assertFalse(done)
        assertEquals(1, db.lists(id).size)
    }

    @Test
    fun aStoppedAccountAsksToSignInInsteadOfCallingTheServer() = runTest {
        val id = account()
        db.setNeedsSignIn(id, true)
        val before = gateway.discoveries.size

        viewModel.loadLists(id)

        assertEquals(AccountListsState.NeedsSignIn, viewModel.lists.value)
        assertEquals(before, gateway.discoveries.size)
    }

    @Test
    fun anUnreachableServerIsReportedWithItsCause() = runTest {
        val id = account()
        gateway.onDiscover = { CalDavDiscovery.Outcome.Failed(CalDavDiscovery.Outcome.Cause.UNREACHABLE, "pas de réseau") }

        viewModel.loadLists(id)

        assertEquals(AccountListsState.Failed(CalDavDiscovery.Outcome.Cause.UNREACHABLE), viewModel.lists.value)
    }

    @Test
    fun noticesOfTheOpenAccountAreShownAndCanBeDismissed() = runTest {
        val id = account()
        db.addNotices(
            id,
            listOf(NoticeRecord(accountId = id, kind = NoticeRecord.Kind.DISCARDED_EDIT, listName = "Courses", title = "Lait", detail = "SERVER_NEWER", at = 1)),
        )
        db.notifyChanged()
        collect()
        assertTrue(viewModel.notices.value.isEmpty())

        viewModel.openAccount(id)
        assertEquals(listOf("Lait"), viewModel.notices.value.map { it.title })
        assertEquals(1, viewModel.summaries.value.single().noticeCount)

        viewModel.dismissNotices(id)
        db.notifyChanged()
        assertTrue(viewModel.notices.value.isEmpty())
    }

    @Test
    fun retryingTasksSetAsideSyncsAgain() = runTest {
        val id = account()
        val before = scheduler.syncNowCount
        viewModel.retryQuarantined(id)
        assertEquals(before + 1, scheduler.syncNowCount)
    }

    @Test
    fun removingAnAccountForgetsItOnThePhoneAndHandsThePasswordBack() = runTest {
        val id = account()
        collect()

        viewModel.removeAccount(id)

        assertTrue(db.accounts().isEmpty())
        assertTrue(db.lists().isEmpty())
        assertEquals("s3cret", gateway.revoked.single().password)
        assertTrue(viewModel.summaries.value.isEmpty())
    }
}
