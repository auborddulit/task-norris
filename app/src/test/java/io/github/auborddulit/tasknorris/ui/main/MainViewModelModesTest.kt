package io.github.auborddulit.tasknorris.ui.main

import io.github.auborddulit.tasknorris.domain.AgendulaBuild
import io.github.auborddulit.tasknorris.domain.AgendulaStatus
import io.github.auborddulit.tasknorris.domain.BuiltInStatus
import io.github.auborddulit.tasknorris.domain.CheckedMode
import io.github.auborddulit.tasknorris.domain.SORTING_STEP
import io.github.auborddulit.tasknorris.domain.SyncAlert
import io.github.auborddulit.tasknorris.domain.SyncMode
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.fakes.FakeAppSettings
import io.github.auborddulit.tasknorris.fakes.FakeBuiltInLists
import io.github.auborddulit.tasknorris.fakes.FakeSuggestionHistory
import io.github.auborddulit.tasknorris.fakes.FakeTasksRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Les deux modes : « Passer par Agendula » et « Synchro intégrée ». */
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelModesTest {

    private val build = AgendulaBuild.RELEASE
    private var status: AgendulaStatus = AgendulaStatus.Ready(build)
    private val agendula = FakeTasksRepository()
    private val builtIn = FakeBuiltInLists()
    private var builtInCreated = 0
    private val history = FakeSuggestionHistory()
    private var now = 1_000_000L
    private lateinit var appScope: CoroutineScope

    private val agendulaList = TaskList(7, "Courses Agendula", 0, visible = true, accountName = "nc")
    private val first = SyncMode.FIRST_BUILT_IN_LIST_ID
    private val ownList = TaskList(first, "Courses", 0, visible = true, accountName = "chuck@cloud")
    private val sharedList = TaskList(first + 1, "Partagée", 0, visible = true, accountName = "chuck@cloud", readOnly = true)

    private fun task(id: Long, listId: Long) =
        Task(id, listId = listId, title = "t$id", isDone = false, sorting = id * SORTING_STEP, parentId = null, isRecurring = false)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        agendula.lists.value = listOf(agendulaList)
        agendula.tasks.value = listOf(task(1, 7))
    }

    @After
    fun tearDown() {
        appScope.cancel()
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(settings: FakeAppSettings): MainViewModel {
        val viewModel = MainViewModel(
            locator = { status },
            repositoryFor = { agendula },
            settings = settings,
            history = history,
            appScope = appScope,
            retryDelayMillis = 10,
            builtIn = { builtInCreated++; builtIn },
            nowMillis = { now },
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.syncAlert.collect {} }
        return viewModel
    }

    private fun signedIn(vararg lists: TaskList) {
        builtIn.repository.lists.value = lists.toList()
        builtIn.status.value = BuiltInStatus(hasAccounts = true)
    }

    private val MainViewModel.lists get() = uiState.value as MainUiState.Lists

    // --- Premier lancement ---

    @Test
    fun aNewInstallAsksWhichModeToUse() = runTest {
        val viewModel = viewModel(FakeAppSettings(mode = null))

        assertEquals(MainUiState.ChooseMode, viewModel.uiState.value)
        assertEquals("rien ne démarre avant le choix", 0, builtInCreated)
    }

    @Test
    fun choosingAgendulaShowsItsLists() = runTest {
        val settings = FakeAppSettings(mode = null)
        val viewModel = viewModel(settings)

        viewModel.setSyncMode(SyncMode.Agendula)

        assertEquals(SyncMode.Agendula, settings.syncMode.value)
        assertEquals(listOf(7L), viewModel.lists.tabs.map { it.list.id })
        assertEquals(build, viewModel.lists.build)
    }

    @Test
    fun choosingBuiltInAsksForAnAccount() = runTest {
        val viewModel = viewModel(FakeAppSettings(mode = null))

        viewModel.setSyncMode(SyncMode.BuiltIn)

        assertEquals(MainUiState.Welcome(WelcomeProblem.NoAccount), viewModel.uiState.value)
        assertEquals(1, builtIn.started)
    }

    // --- Mode Agendula : comme avant ---

    @Test
    fun agendulaModeNeverTouchesTheBuiltInSync() = runTest {
        val viewModel = viewModel(FakeAppSettings())

        viewModel.refresh()
        viewModel.syncNow()

        assertEquals(listOf(7L), viewModel.lists.tabs.map { it.list.id })
        assertEquals(0, builtInCreated)
        assertEquals(0, builtIn.syncRequests)
        assertNull(viewModel.syncAlert.value)
    }

    @Test
    fun agendulaProblemsAreStillReported() = runTest {
        status = AgendulaStatus.NotInstalled
        val viewModel = viewModel(FakeAppSettings())

        val welcome = viewModel.uiState.value as MainUiState.Welcome
        assertEquals(WelcomeProblem.NotInstalled, welcome.problem)
        assertTrue(welcome.problem.isAgendulaProblem)
    }

    // --- Synchro intégrée ---

    @Test
    fun builtInModeShowsTheListsKeptOnThePhone() = runTest {
        signedIn(ownList, sharedList)
        builtIn.repository.tasks.value = listOf(task(1, first), task(2, first + 1))
        // Agendula n'est même pas installé : cela ne gêne pas.
        status = AgendulaStatus.NotInstalled

        val viewModel = viewModel(FakeAppSettings(SyncMode.BuiltIn))

        assertEquals(listOf(first, first + 1), viewModel.lists.tabs.map { it.list.id })
        assertNull("pas d'Agendula derrière ces listes", viewModel.lists.build)
        assertEquals(listOf(false, true), viewModel.lists.tabs.map { it.readOnly })
        assertFalse(WelcomeProblem.NoAccount.isAgendulaProblem)
    }

    @Test
    fun anAccountWithoutAnySyncedListSaysSo() = runTest {
        signedIn()
        val viewModel = viewModel(FakeAppSettings(SyncMode.BuiltIn))
        assertEquals(MainUiState.Welcome(WelcomeProblem.NoSyncedLists), viewModel.uiState.value)
    }

    @Test
    fun addingAnAccountShowsItsLists() = runTest {
        val viewModel = viewModel(FakeAppSettings(SyncMode.BuiltIn))
        assertEquals(MainUiState.Welcome(WelcomeProblem.NoAccount), viewModel.uiState.value)

        signedIn(ownList)

        assertEquals(listOf(first), viewModel.lists.tabs.map { it.list.id })
    }

    @Test
    fun removingTheLastAccountGoesBackToTheWelcomeScreen() = runTest {
        signedIn(ownList)
        val viewModel = viewModel(FakeAppSettings(SyncMode.BuiltIn))

        builtIn.repository.lists.value = emptyList()
        builtIn.status.value = BuiltInStatus(hasAccounts = false)

        assertEquals(MainUiState.Welcome(WelcomeProblem.NoAccount), viewModel.uiState.value)
    }

    @Test
    fun aBrokenLocalStoreIsAMessageNotACrash() = runTest {
        builtIn.startFailure = IllegalStateException("base illisible")
        val viewModel = viewModel(FakeAppSettings(SyncMode.BuiltIn))
        assertEquals(MainUiState.Welcome(WelcomeProblem.StorageError), viewModel.uiState.value)
    }

    @Test
    fun checkingATaskWritesToTheLocalStore() = runTest {
        signedIn(ownList)
        builtIn.repository.tasks.value = listOf(task(1, first))
        val viewModel = viewModel(FakeAppSettings(SyncMode.BuiltIn))

        viewModel.setDone(builtIn.repository.tasks.value.single(), true)

        assertTrue(builtIn.repository.tasks.value.single().isDone)
        assertFalse("Agendula n'est pas touché", agendula.tasks.value.single().isDone)
    }

    @Test
    fun aRefusedWriteDoesNotMarkTheListReadOnlyForGood() = runTest {
        signedIn(ownList)
        builtIn.repository.tasks.value = listOf(task(1, first))
        val settings = FakeAppSettings(SyncMode.BuiltIn)
        val viewModel = viewModel(settings)

        builtIn.repository.writeFailures += UnsupportedOperationException("lecture seule")
        viewModel.setDone(builtIn.repository.tasks.value.single(), true)

        // En synchro intégrée, c'est la base locale qui sait ce qui est en lecture seule.
        assertEquals(emptySet<Long>(), settings.readOnlyListIds.value)
        assertFalse(builtIn.repository.tasks.value.single().isDone)
    }

    // --- Synchroniser ---

    @Test
    fun openingTheAppSyncsButNotMoreThanOnceAMinute() = runTest {
        signedIn(ownList)
        val viewModel = viewModel(FakeAppSettings(SyncMode.BuiltIn))
        assertEquals(1, builtIn.syncRequests)

        now += 30_000
        viewModel.refresh()
        assertEquals(1, builtIn.syncRequests)

        now += 31_000
        viewModel.refresh()
        assertEquals(2, builtIn.syncRequests)
    }

    @Test
    fun syncNowAlwaysSyncs() = runTest {
        signedIn(ownList)
        val viewModel = viewModel(FakeAppSettings(SyncMode.BuiltIn))

        viewModel.syncNow()
        viewModel.syncNow()

        assertEquals(3, builtIn.syncRequests)
    }

    @Test
    fun alertsFollowTheAccountState() = runTest {
        signedIn(ownList)
        val viewModel = viewModel(FakeAppSettings(SyncMode.BuiltIn))
        assertNull(viewModel.syncAlert.value)

        builtIn.status.value = BuiltInStatus(hasAccounts = true, alert = SyncAlert.SignInNeeded)
        assertEquals(SyncAlert.SignInNeeded, viewModel.syncAlert.value)

        builtIn.status.value = BuiltInStatus(hasAccounts = true, alert = SyncAlert.Notices)
        assertEquals(SyncAlert.Notices, viewModel.syncAlert.value)
    }

    // --- Passer d'un mode à l'autre ---

    @Test
    fun switchingToAgendulaStopsTheBuiltInSyncAndKeepsItsSettings() = runTest {
        signedIn(ownList)
        val settings = FakeAppSettings(SyncMode.BuiltIn)
        settings.setCheckedMode(first, CheckedMode.Hide)
        history.record(first, listOf("Lait"))
        val viewModel = viewModel(settings)

        viewModel.setSyncMode(SyncMode.Agendula)

        assertEquals(1, builtIn.stopped)
        assertEquals(listOf(7L), viewModel.lists.tabs.map { it.list.id })
        assertNull(viewModel.syncAlert.value)
        // Les réglages des listes de la synchro intégrée attendent un éventuel retour.
        assertEquals(CheckedMode.Hide, settings.checkedModes.value[first])
        assertEquals(listOf("Lait"), history.histories.value[first])
    }

    @Test
    fun switchingToBuiltInKeepsTheAgendulaSettings() = runTest {
        signedIn(ownList)
        val settings = FakeAppSettings()
        settings.setCheckedMode(7, CheckedMode.Hide)
        history.record(7, listOf("Pain"))
        val viewModel = viewModel(settings)
        assertEquals(listOf(7L), viewModel.lists.tabs.map { it.list.id })

        viewModel.setSyncMode(SyncMode.BuiltIn)

        assertEquals(listOf(first), viewModel.lists.tabs.map { it.list.id })
        assertEquals(1, builtIn.started)
        assertEquals(0, builtIn.stopped)
        assertEquals(CheckedMode.Hide, settings.checkedModes.value[7])
        assertEquals(listOf("Pain"), history.histories.value[7])
        assertEquals("rien n'est écrit chez Agendula", 0, agendula.writeAttempts)
    }

    @Test
    fun choosingTheCurrentModeAgainChangesNothing() = runTest {
        signedIn(ownList)
        val viewModel = viewModel(FakeAppSettings(SyncMode.BuiltIn))

        viewModel.setSyncMode(SyncMode.BuiltIn)

        assertEquals(1, builtIn.started)
        assertEquals(0, builtIn.stopped)
    }

    @Test
    fun aListThatLeavesTheBuiltInSyncLosesOnlyItsOwnSettings() = runTest {
        signedIn(ownList, sharedList)
        val settings = FakeAppSettings(SyncMode.BuiltIn)
        settings.setCheckedMode(first + 1, CheckedMode.Hide)
        settings.setCheckedMode(7, CheckedMode.Delete)
        viewModel(settings)

        builtIn.repository.lists.value = listOf(ownList)

        assertEquals(mapOf(7L to CheckedMode.Delete), settings.checkedModes.value)
    }
}
