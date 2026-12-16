package io.github.auborddulit.tasknorris.ui.main

import io.github.auborddulit.tasknorris.domain.AgendulaBuild
import io.github.auborddulit.tasknorris.domain.AgendulaStatus
import io.github.auborddulit.tasknorris.domain.SORTING_STEP
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.fakes.FakeAppSettings
import io.github.auborddulit.tasknorris.fakes.FakeTasksRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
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

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {

    private val build = AgendulaBuild.RELEASE
    private var status: AgendulaStatus = AgendulaStatus.NotInstalled
    private val repository = FakeTasksRepository()
    private val settings = FakeAppSettings()
    private lateinit var viewModel: MainViewModel

    private val shopping = TaskList(7, "Courses perso", 0, visible = true, accountName = "nc")
    private val memo = TaskList(8, "Mémo perso", 0, visible = true, accountName = "nc")
    private val hidden = TaskList(9, "Archives", 0, visible = false, accountName = "nc")

    private fun task(id: Long, listId: Long = 7, done: Boolean = false, sorting: Long? = id * SORTING_STEP) =
        Task(id, listId = listId, title = "t$id", isDone = done, sorting = sorting, parentId = null, isRecurring = false)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = MainViewModel(
            locator = { status },
            repositoryFor = { repository },
            settings = settings,
            retryDelayMillis = 10,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.collect() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    private fun TestScope.readyWithLists(vararg lists: TaskList) {
        status = AgendulaStatus.Ready(build)
        repository.lists.value = lists.toList()
        collect()
    }

    private val lists get() = viewModel.uiState.value as MainUiState.Lists

    // --- État d'Agendula ---

    @Test
    fun agendulaMissingShowsInstallScreen() = runTest {
        collect()
        assertEquals(MainUiState.Welcome(WelcomeProblem.NotInstalled), viewModel.uiState.value)
    }

    @Test
    fun tooOldShowsInstalledVersion() = runTest {
        status = AgendulaStatus.TooOld("1.1.3")
        collect()
        assertEquals(MainUiState.Welcome(WelcomeProblem.TooOld("1.1.3")), viewModel.uiState.value)
    }

    @Test
    fun refreshPicksUpAnInstallDoneMeanwhile() = runTest {
        collect()
        status = AgendulaStatus.PermissionMissing(build)
        viewModel.refresh()
        assertEquals(
            MainUiState.Welcome(WelcomeProblem.PermissionMissing(build, permanentlyDenied = false)),
            viewModel.uiState.value,
        )
    }

    @Test
    fun permanentDenialAsksToOpenSettings() = runTest {
        status = AgendulaStatus.PermissionMissing(build)
        collect()
        viewModel.onPermissionResult(granted = false, canAskAgain = false)
        assertEquals(
            MainUiState.Welcome(WelcomeProblem.PermissionMissing(build, permanentlyDenied = true)),
            viewModel.uiState.value,
        )
    }

    @Test
    fun grantedPermissionShowsTheLists() = runTest {
        status = AgendulaStatus.PermissionMissing(build)
        repository.lists.value = listOf(shopping)
        repository.tasks.value = listOf(task(2), task(1, done = true))
        collect()

        status = AgendulaStatus.Ready(build)
        viewModel.onPermissionResult(granted = true, canAskAgain = true)

        val tab = lists.tabs.single()
        assertEquals(shopping, tab.list)
        assertEquals(listOf(2L), tab.content.todo.map { it.id })
        assertEquals(listOf(1L), tab.content.done.map { it.id })
    }

    @Test
    fun noListShowsStorageHint() = runTest {
        readyWithLists()
        assertEquals(MainUiState.Welcome(WelcomeProblem.NoLists(build)), viewModel.uiState.value)
    }

    @Test
    fun providerErrorCanBeRetried() = runTest {
        repository.failure = IllegalStateException("Agendula démarre")
        readyWithLists(shopping)
        assertEquals(MainUiState.Welcome(WelcomeProblem.ProviderError(build)), viewModel.uiState.value)

        repository.failure = null
        viewModel.retry()
        assertEquals(shopping, lists.tabs.single().list)
    }

    @Test
    fun revokedPermissionShowsPermissionScreen() = runTest {
        repository.failure = SecurityException("permission retirée")
        readyWithLists(shopping)
        assertEquals(
            MainUiState.Welcome(WelcomeProblem.PermissionMissing(build, permanentlyDenied = false)),
            viewModel.uiState.value,
        )
    }

    // --- Onglets ---

    @Test
    fun oneTabPerVisibleListWithItsOwnTasks() = runTest {
        repository.tasks.value = listOf(task(1), task(2, listId = 8), task(3, listId = 8), task(4, listId = 9))
        readyWithLists(shopping, hidden, memo)

        assertEquals(listOf(7L, 8L), lists.tabs.map { it.list.id })
        assertEquals(listOf(1L), lists.tabs[0].content.todo.map { it.id })
        assertEquals(listOf(2L, 3L), lists.tabs[1].content.todo.map { it.id })
        assertEquals(7L, lists.selectedListId)
    }

    @Test
    fun lastOpenedListIsReopened() = runTest {
        settings.lastListId.value = 8
        readyWithLists(shopping, memo)
        assertEquals(8L, lists.selectedListId)
        assertEquals(1, lists.selectedIndex)
    }

    @Test
    fun selectingATabRemembersIt() = runTest {
        readyWithLists(shopping, memo)
        viewModel.selectList(8)
        assertEquals(8L, settings.lastListId.value)
        assertEquals(8L, lists.selectedListId)
    }

    @Test
    fun vanishedListLosesItsSettings() = runTest {
        settings.lastListId.value = 8
        settings.readOnlyListIds.value = setOf(8)
        readyWithLists(shopping, memo)

        repository.lists.value = listOf(shopping)

        assertEquals(listOf(7L), lists.tabs.map { it.list.id })
        assertEquals(7L, lists.selectedListId)
        assertTrue(settings.readOnlyListIds.value.isEmpty())
        assertNull(settings.lastListId.value)
    }

    @Test
    fun listFollowsChangesFromAgendula() = runTest {
        readyWithLists(shopping)
        repository.tasks.value = listOf(task(1), task(2))
        assertEquals(listOf(1L, 2L), lists.tabs.single().content.todo.map { it.id })
    }

    // --- Cocher ---

    @Test
    fun checkingMovesTheItemToTheCheckedSection() = runTest {
        repository.tasks.value = listOf(task(1), task(2))
        readyWithLists(shopping)

        viewModel.setDone(lists.tabs.single().content.todo.first(), done = true)

        val content = lists.tabs.single().content
        assertEquals(listOf(2L), content.todo.map { it.id })
        assertEquals(listOf(1L), content.done.map { it.id })
    }

    @Test
    fun uncheckingPutsTheItemBackInPlace() = runTest {
        repository.tasks.value = listOf(task(1), task(2, done = true), task(3))
        readyWithLists(shopping)

        viewModel.setDone(lists.tabs.single().content.done.single(), done = false)

        assertEquals(listOf(1L, 2L, 3L), lists.tabs.single().content.todo.map { it.id })
    }

    // --- Ajouter ---

    @Test
    fun addedItemGoesToTheBottomOfTheTodoItems() = runTest {
        repository.tasks.value = listOf(task(1), task(2, done = true))
        readyWithLists(shopping)

        assertTrue(viewModel.addTask(7, "  Café en grains  "))

        val (listId, title, plan) = repository.appended.single()
        assertEquals(7L, listId)
        assertEquals("Café en grains", title)
        assertEquals(2 * SORTING_STEP + SORTING_STEP, plan.newSorting)
        assertEquals(listOf(1L, 3L), lists.tabs.single().content.todo.map { it.id })
    }

    @Test
    fun blankTextAddsNothing() = runTest {
        readyWithLists(shopping)
        assertFalse(viewModel.addTask(7, "   "))
        assertTrue(repository.appended.isEmpty())
    }

    @Test
    fun planOnlyLooksAtTheTargetList() = runTest {
        repository.tasks.value = listOf(task(1, sorting = 50_000, listId = 8), task(2))
        readyWithLists(shopping, memo)

        viewModel.addTask(7, "Lessive")

        assertEquals(2 * SORTING_STEP + SORTING_STEP, repository.appended.single().third.newSorting)
    }

    // --- Écritures refusées ---

    @Test
    fun readOnlyListLosesItsControls() = runTest {
        repository.tasks.value = listOf(task(1))
        readyWithLists(shopping)
        repository.writeFailures += UnsupportedOperationException("lecture seule")

        viewModel.setDone(lists.tabs.single().content.todo.single(), done = true)

        assertTrue(lists.tabs.single().readOnly)
        assertEquals(setOf(7L), settings.readOnlyListIds.value)
        assertEquals(UserMessage.ReadOnlyList, viewModel.message.value)
        viewModel.messageShown()
        assertNull(viewModel.message.value)
    }

    @Test
    fun agendulaStartingIsRetriedOnce() = runTest {
        readyWithLists(shopping)
        repository.writeFailures += IllegalStateException("démarre")

        viewModel.addTask(7, "Lait")
        advanceUntilIdle()

        assertEquals(2, repository.writeAttempts)
        assertEquals("Lait", repository.appended.single().second)
        assertNull(viewModel.message.value)
    }

    @Test
    fun externalStorageModeExplainsWhatToDo() = runTest {
        readyWithLists(shopping)
        repository.writeFailures += IllegalStateException("stockage externe")
        repository.writeFailures += IllegalStateException("stockage externe")

        viewModel.addTask(7, "Lait")
        advanceUntilIdle()

        assertEquals(UserMessage.ExternalStorage, viewModel.message.value)
        assertFalse(lists.tabs.single().readOnly)
    }

    @Test
    fun lostWritePermissionIsReported() = runTest {
        repository.tasks.value = listOf(task(1))
        readyWithLists(shopping)
        repository.writeFailures += SecurityException("permission retirée")

        viewModel.setDone(lists.tabs.single().content.todo.single(), done = true)

        assertEquals(UserMessage.WritePermissionLost, viewModel.message.value)
    }

    @Test
    fun otherWriteErrorsGiveAGenericMessage() = runTest {
        readyWithLists(shopping)
        repository.writeFailures += IllegalArgumentException("valeur refusée")

        viewModel.addTask(7, "Lait")

        assertEquals(UserMessage.WriteFailed, viewModel.message.value)
    }
}
