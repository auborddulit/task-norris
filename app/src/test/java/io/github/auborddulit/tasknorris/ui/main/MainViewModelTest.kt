package io.github.auborddulit.tasknorris.ui.main

import io.github.auborddulit.tasknorris.domain.AgendulaBuild
import io.github.auborddulit.tasknorris.domain.AgendulaStatus
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.fakes.FakeTasksRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {

    private val build = AgendulaBuild.RELEASE
    private var status: AgendulaStatus = AgendulaStatus.NotInstalled
    private val repository = FakeTasksRepository()
    private lateinit var viewModel: MainViewModel

    private val shopping = TaskList(7, "Courses perso", 0, visible = true, accountName = "nc")
    private fun task(id: Long, done: Boolean = false) =
        Task(id, listId = 7, title = "t$id", isDone = done, sorting = id, parentId = null, isRecurring = false)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = MainViewModel(locator = { status }, repositoryFor = { repository })
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.collect() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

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
    fun grantedPermissionShowsTheList() = runTest {
        status = AgendulaStatus.PermissionMissing(build)
        repository.lists.value = listOf(shopping)
        repository.tasks.value = listOf(task(2), task(1, done = true))
        collect()

        status = AgendulaStatus.Ready(build)
        viewModel.onPermissionResult(granted = true, canAskAgain = true)

        val state = viewModel.uiState.value as MainUiState.ShowList
        assertEquals(shopping, state.list)
        assertEquals(listOf(2L), state.content.todo.map { it.id })
        assertEquals(listOf(1L), state.content.done.map { it.id })
    }

    @Test
    fun listFollowsChangesFromAgendula() = runTest {
        status = AgendulaStatus.Ready(build)
        repository.lists.value = listOf(shopping)
        collect()

        repository.tasks.value = listOf(task(1), task(2))

        val state = viewModel.uiState.value as MainUiState.ShowList
        assertEquals(listOf(1L, 2L), state.content.todo.map { it.id })
    }

    @Test
    fun noListShowsStorageHint() = runTest {
        status = AgendulaStatus.Ready(build)
        collect()
        assertEquals(MainUiState.Welcome(WelcomeProblem.NoLists(build)), viewModel.uiState.value)
    }

    @Test
    fun providerErrorCanBeRetried() = runTest {
        status = AgendulaStatus.Ready(build)
        repository.lists.value = listOf(shopping)
        repository.failure = IllegalStateException("Agendula démarre")
        collect()
        assertEquals(MainUiState.Welcome(WelcomeProblem.ProviderError(build)), viewModel.uiState.value)

        repository.failure = null
        viewModel.retry()
        assertEquals(shopping, (viewModel.uiState.value as MainUiState.ShowList).list)
    }

    @Test
    fun revokedPermissionShowsPermissionScreen() = runTest {
        status = AgendulaStatus.Ready(build)
        repository.failure = SecurityException("permission retirée")
        collect()
        assertEquals(
            MainUiState.Welcome(WelcomeProblem.PermissionMissing(build, permanentlyDenied = false)),
            viewModel.uiState.value,
        )
    }
}
