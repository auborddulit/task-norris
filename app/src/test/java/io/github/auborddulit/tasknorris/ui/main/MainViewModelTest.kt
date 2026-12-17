package io.github.auborddulit.tasknorris.ui.main

import io.github.auborddulit.tasknorris.domain.AgendulaBuild
import io.github.auborddulit.tasknorris.domain.AgendulaStatus
import io.github.auborddulit.tasknorris.domain.AddMode
import io.github.auborddulit.tasknorris.domain.CheckedMode
import io.github.auborddulit.tasknorris.domain.TabPreferences
import io.github.auborddulit.tasknorris.domain.SORTING_STEP
import io.github.auborddulit.tasknorris.domain.suggestionsFor
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.fakes.FakeAppSettings
import io.github.auborddulit.tasknorris.fakes.FakeSuggestionHistory
import io.github.auborddulit.tasknorris.fakes.FakeTasksRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
    private val history = FakeSuggestionHistory()
    private lateinit var viewModel: MainViewModel

    // Portée de l'appli : sur Main, donc sur l'horloge de test de runTest.
    private lateinit var appScope: CoroutineScope

    private val shopping = TaskList(7, "Courses perso", 0, visible = true, accountName = "nc")
    private val memo = TaskList(8, "Mémo perso", 0, visible = true, accountName = "nc")
    private val hidden = TaskList(9, "Archives", 0, visible = false, accountName = "nc")

    private fun task(
        id: Long,
        listId: Long = 7,
        done: Boolean = false,
        sorting: Long? = id * SORTING_STEP,
        parentId: Long? = null,
    ) = Task(id, listId = listId, title = "t$id", isDone = done, sorting = sorting, parentId = parentId, isRecurring = false)

    private fun repoTask(id: Long) = repository.tasks.value.single { it.id == id }

    private fun shown(listId: Long = 7) = lists.tab(listId)!!.view.let { it.todo + it.shownDone }.map { it.id }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        viewModel = MainViewModel(
            locator = { status },
            repositoryFor = { repository },
            settings = settings,
            history = history,
            appScope = appScope,
            retryDelayMillis = 10,
        )
    }

    @After
    fun tearDown() {
        appScope.cancel()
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
        assertEquals(listOf(2L), tab.view.todo.map { it.id })
        assertEquals(listOf(1L), tab.view.shownDone.map { it.id })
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
        assertEquals(listOf(1L), lists.tabs[0].view.todo.map { it.id })
        assertEquals(listOf(2L, 3L), lists.tabs[1].view.todo.map { it.id })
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
        assertEquals(listOf(1L, 2L), lists.tabs.single().view.todo.map { it.id })
    }

    // --- Cocher ---

    @Test
    fun checkingMovesTheItemToTheCheckedSection() = runTest {
        repository.tasks.value = listOf(task(1), task(2))
        readyWithLists(shopping)

        viewModel.setDone(lists.tabs.single().view.todo.first(), done = true)

        val content = lists.tabs.single().view
        assertEquals(listOf(2L), content.todo.map { it.id })
        assertEquals(listOf(1L), content.shownDone.map { it.id })
        val checked = viewModel.message.value as UserMessage.Checked
        assertEquals("t1", checked.title)
        assertEquals(1L, checked.taskId)
    }

    @Test
    fun undoAfterCheckingUnchecksTheItem() = runTest {
        repository.tasks.value = listOf(task(1), task(2))
        readyWithLists(shopping)
        viewModel.setDone(lists.tabs.single().view.todo.first(), done = true)

        viewModel.undoCheck(viewModel.message.value as UserMessage.Checked)

        assertFalse(repoTask(1).isDone)
        assertEquals(listOf(1L, 2L), lists.tabs.single().view.todo.map { it.id })
        assertNull(viewModel.message.value)
    }

    @Test
    fun checkBannerEndingKeepsTheItemChecked() = runTest {
        repository.tasks.value = listOf(task(1))
        readyWithLists(shopping)
        viewModel.setDone(lists.tabs.single().view.todo.single(), done = true)

        viewModel.checkExpired(viewModel.message.value as UserMessage.Checked)

        assertTrue(repoTask(1).isDone)
        assertNull(viewModel.message.value)
    }

    @Test
    fun refusedCheckShowsTheErrorInsteadOfUndo() = runTest {
        repository.tasks.value = listOf(task(1))
        readyWithLists(shopping)
        repository.writeFailures += UnsupportedOperationException("lecture seule")

        viewModel.setDone(lists.tabs.single().view.todo.single(), done = true)

        assertFalse(repoTask(1).isDone)
        assertEquals(UserMessage.Error(ErrorKind.ReadOnlyList), viewModel.message.value)
    }

    @Test
    fun uncheckingPutsTheItemBackInPlace() = runTest {
        repository.tasks.value = listOf(task(1), task(2, done = true), task(3))
        readyWithLists(shopping)

        viewModel.setDone(lists.tabs.single().view.shownDone.single(), done = false)

        assertEquals(listOf(1L, 2L, 3L), lists.tabs.single().view.todo.map { it.id })
        assertNull(viewModel.message.value)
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
        assertEquals(listOf(1L, 3L), lists.tabs.single().view.todo.map { it.id })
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

        viewModel.setDone(lists.tabs.single().view.todo.single(), done = true)

        assertTrue(lists.tabs.single().readOnly)
        assertEquals(setOf(7L), settings.readOnlyListIds.value)
        assertEquals(UserMessage.Error(ErrorKind.ReadOnlyList), viewModel.message.value)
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

        assertEquals(UserMessage.Error(ErrorKind.ExternalStorage), viewModel.message.value)
        assertFalse(lists.tabs.single().readOnly)
    }

    @Test
    fun lostWritePermissionIsReported() = runTest {
        repository.tasks.value = listOf(task(1))
        readyWithLists(shopping)
        repository.writeFailures += SecurityException("permission retirée")

        viewModel.setDone(lists.tabs.single().view.todo.single(), done = true)

        assertEquals(UserMessage.Error(ErrorKind.WritePermissionLost), viewModel.message.value)
    }

    @Test
    fun otherWriteErrorsGiveAGenericMessage() = runTest {
        readyWithLists(shopping)
        repository.writeFailures += IllegalArgumentException("valeur refusée")

        viewModel.addTask(7, "Lait")

        assertEquals(UserMessage.Error(ErrorKind.WriteFailed), viewModel.message.value)
    }

    // --- Modes des éléments cochés ---

    @Test
    fun hideModeKeepsCheckedItemsOutOfTheList() = runTest {
        settings.checkedModes.value = mapOf(7L to CheckedMode.Hide)
        repository.tasks.value = listOf(task(1), task(2, done = true))
        readyWithLists(shopping)

        val tab = lists.tabs.single()
        assertEquals(CheckedMode.Hide, tab.checkedMode)
        assertEquals(listOf(1L), shown())
        assertEquals(1, tab.view.doneCount)
    }

    @Test
    fun changingTheModeIsRememberedPerList() = runTest {
        readyWithLists(shopping, memo)

        viewModel.setCheckedMode(8, CheckedMode.Delete)

        assertEquals(CheckedMode.StrikeAtBottom, lists.tab(7)!!.checkedMode)
        assertEquals(CheckedMode.Delete, lists.tab(8)!!.checkedMode)
        assertEquals(mapOf(8L to CheckedMode.Delete), settings.checkedModes.value)
    }

    @Test
    fun deleteModeChecksFirstThenDeletesWhenTheUndoBarEnds() = runTest {
        settings.checkedModes.value = mapOf(7L to CheckedMode.Delete)
        repository.tasks.value = listOf(task(1), task(2))
        readyWithLists(shopping)

        viewModel.setDone(lists.tabs.single().view.todo.first(), done = true)

        assertTrue(repoTask(1).isDone)
        assertEquals(listOf(2L), shown())
        val deletion = viewModel.message.value as UserMessage.Deleted
        assertEquals("t1", deletion.title)
        assertTrue(repository.deleted.isEmpty())

        viewModel.deletionExpired(deletion)

        assertEquals(listOf(setOf(1L)), repository.deleted)
        assertNull(viewModel.message.value)
        assertEquals(listOf(2L), repository.tasks.value.map { it.id })
    }

    @Test
    fun undoInDeleteModeUnchecksTheItem() = runTest {
        settings.checkedModes.value = mapOf(7L to CheckedMode.Delete)
        repository.tasks.value = listOf(task(1), task(2))
        readyWithLists(shopping)
        viewModel.setDone(lists.tabs.single().view.todo.first(), done = true)

        viewModel.undoDeletion(viewModel.message.value as UserMessage.Deleted)

        assertFalse(repoTask(1).isDone)
        assertEquals(listOf(1L, 2L), lists.tabs.single().view.todo.map { it.id })
        assertTrue(repository.deleted.isEmpty())
        assertNull(viewModel.message.value)
    }

    @Test
    fun deleteModeOnlyChecksAParentTask() = runTest {
        settings.checkedModes.value = mapOf(7L to CheckedMode.Delete)
        repository.tasks.value = listOf(task(1), task(2, parentId = 1))
        readyWithLists(shopping)

        viewModel.setDone(lists.tabs.single().view.todo.first(), done = true)

        assertTrue(repoTask(1).isDone)
        // Rien n'est supprimé : le bandeau propose seulement de décocher.
        assertEquals(1L, (viewModel.message.value as UserMessage.Checked).taskId)
        assertTrue(repository.deleted.isEmpty())
        assertEquals(listOf(1L), lists.tabs.single().view.shownDone.map { it.id })
    }

    @Test
    fun refusedCheckInDeleteModeKeepsTheItem() = runTest {
        settings.checkedModes.value = mapOf(7L to CheckedMode.Delete)
        repository.tasks.value = listOf(task(1))
        readyWithLists(shopping)
        repository.writeFailures += UnsupportedOperationException("lecture seule")

        viewModel.setDone(lists.tabs.single().view.todo.single(), done = true)

        assertEquals(listOf(1L), shown())
        assertEquals(UserMessage.Error(ErrorKind.ReadOnlyList), viewModel.message.value)
        assertTrue(repository.deleted.isEmpty())
    }

    // --- Supprimer ---

    @Test
    fun deletedItemDisappearsAndIsDeletedWhenTheAppGoesToTheBackground() = runTest {
        repository.tasks.value = listOf(task(1), task(2))
        readyWithLists(shopping)

        viewModel.requestDelete(repoTask(1))
        assertEquals(listOf(2L), shown())
        assertTrue(repository.deleted.isEmpty())

        viewModel.commitPendingDeletions()

        assertEquals(listOf(setOf(1L)), repository.deleted)
        assertNull(viewModel.message.value)
    }

    @Test
    fun undoBringsADeletedItemBack() = runTest {
        repository.tasks.value = listOf(task(1), task(2, done = true))
        readyWithLists(shopping)
        viewModel.requestDelete(repoTask(2))

        viewModel.undoDeletion(viewModel.message.value as UserMessage.Deleted)

        assertEquals(listOf(1L, 2L), shown())
        // Supprimé depuis la feuille : il reste coché.
        assertTrue(repoTask(2).isDone)
        assertTrue(repository.deleted.isEmpty())
    }

    @Test
    fun aSecondDeletionCommitsTheFirst() = runTest {
        repository.tasks.value = listOf(task(1), task(2), task(3))
        readyWithLists(shopping)

        viewModel.requestDelete(repoTask(1))
        viewModel.requestDelete(repoTask(2))

        assertEquals(listOf(setOf(1L)), repository.deleted)
        assertEquals("t2", (viewModel.message.value as UserMessage.Deleted).title)
        assertEquals(listOf(3L), shown())
    }

    @Test
    fun deletingAParentHidesItsSubtasksWithoutAsking() = runTest {
        repository.tasks.value = listOf(task(1), task(2, parentId = 1), task(3))
        readyWithLists(shopping)

        viewModel.requestDelete(repoTask(1))
        assertNull(viewModel.confirmation.value)
        assertEquals(listOf(3L), shown())
        val deletion = viewModel.message.value as UserMessage.Deleted
        assertEquals(1, deletion.subtaskCount)
        assertTrue(repository.deleted.isEmpty())

        viewModel.deletionExpired(deletion)
        assertEquals(listOf(setOf(1L)), repository.deleted)
        assertEquals(listOf(3L), repository.tasks.value.map { it.id })
    }

    @Test
    fun undoBringsBackAParentAndItsSubtasks() = runTest {
        repository.tasks.value = listOf(task(1), task(2, parentId = 1), task(3))
        readyWithLists(shopping)
        viewModel.requestDelete(repoTask(1))

        viewModel.undoDeletion(viewModel.message.value as UserMessage.Deleted)

        assertEquals(listOf(1L, 2L, 3L), shown())
        assertTrue(repository.deleted.isEmpty())
        assertNull(viewModel.message.value)
    }

    @Test
    fun refusedDeletionBringsTheItemBack() = runTest {
        repository.tasks.value = listOf(task(1))
        readyWithLists(shopping)
        viewModel.requestDelete(repoTask(1))
        repository.writeFailures += UnsupportedOperationException("lecture seule")

        viewModel.deletionExpired(viewModel.message.value as UserMessage.Deleted)

        assertEquals(listOf(1L), shown())
        assertEquals(UserMessage.Error(ErrorKind.ReadOnlyList), viewModel.message.value)
        assertTrue(lists.tabs.single().readOnly)
    }

    // --- Modifier et déplacer ---

    @Test
    fun renameTrimsTheTextAndSkipsUselessWrites() = runTest {
        repository.tasks.value = listOf(task(1))
        readyWithLists(shopping)

        viewModel.rename(repoTask(1), "  Lait d'avoine ")
        assertEquals("Lait d'avoine", repoTask(1).title)

        val attempts = repository.writeAttempts
        viewModel.rename(repoTask(1), "Lait d'avoine")
        viewModel.rename(repoTask(1), "   ")
        assertEquals(attempts, repository.writeAttempts)
    }

    @Test
    fun movedItemGoesToTheBottomOfTheOtherList() = runTest {
        repository.tasks.value = listOf(task(1), task(2, listId = 8), task(3, listId = 8, sorting = null))
        readyWithLists(shopping, memo)

        viewModel.requestMove(repoTask(1), memo)

        assertTrue(shown(7).isEmpty())
        assertEquals(listOf(2L, 3L, 1L), lists.tab(8)!!.view.todo.map { it.id })
        assertEquals(3 * SORTING_STEP + SORTING_STEP, repoTask(1).sorting)
    }

    @Test
    fun movedSubtaskLeavesItsParent() = runTest {
        repository.tasks.value = listOf(task(1), task(2, parentId = 1))
        readyWithLists(shopping, memo)

        viewModel.requestMove(repoTask(2), memo)

        assertNull(viewModel.confirmation.value)
        assertEquals(8L, repoTask(2).listId)
        assertNull(repoTask(2).parentId)
    }

    @Test
    fun movingAParentAsksFirstThenTakesItsSubtasks() = runTest {
        repository.tasks.value = listOf(task(1), task(2, parentId = 1))
        readyWithLists(shopping, memo)

        viewModel.requestMove(repoTask(1), memo)
        assertEquals(Confirmation.MoveWithSubtasks(repoTask(1), memo, subtaskCount = 1), viewModel.confirmation.value)

        viewModel.confirm()
        assertEquals(listOf(1L, 2L), shown(8))
        assertEquals(1L, repoTask(2).parentId)
    }

    @Test
    fun refusedMoveDoesNotMarkAListReadOnly() = runTest {
        repository.tasks.value = listOf(task(1))
        readyWithLists(shopping, memo)
        repository.writeFailures += UnsupportedOperationException("lecture seule")

        viewModel.requestMove(repoTask(1), memo)

        assertEquals(UserMessage.Error(ErrorKind.ReadOnlyList), viewModel.message.value)
        assertTrue(settings.readOnlyListIds.value.isEmpty())
    }

    // --- Vider les cochés ---

    @Test
    fun clearCheckedHidesThenDeletesAllCheckedItems() = runTest {
        settings.checkedModes.value = mapOf(7L to CheckedMode.Hide)
        repository.tasks.value = listOf(task(1), task(2, done = true), task(3, done = true), task(4, listId = 8, done = true))
        readyWithLists(shopping, memo)

        viewModel.clearChecked(7)
        assertNull(viewModel.confirmation.value)
        assertEquals(listOf(1L), lists.tab(7)!!.tasks.map { it.id })
        val deletion = viewModel.message.value as UserMessage.Deleted
        assertTrue(deletion.cleared)
        assertEquals(setOf(2L, 3L), deletion.rootIds)
        assertTrue(repository.deleted.isEmpty())

        viewModel.deletionExpired(deletion)
        assertEquals(listOf(setOf(2L, 3L)), repository.deleted)
        assertEquals(listOf(1L, 4L), repository.tasks.value.map { it.id })
    }

    @Test
    fun clearCheckedAlsoHidesUncheckedSubtasks() = runTest {
        repository.tasks.value = listOf(task(1, done = true), task(2, parentId = 1), task(3))
        readyWithLists(shopping)

        viewModel.clearChecked(7)

        assertEquals(listOf(3L), shown())
        val deletion = viewModel.message.value as UserMessage.Deleted
        assertEquals(setOf(1L), deletion.rootIds)
        assertEquals(setOf(1L, 2L), deletion.hiddenIds)
    }

    @Test
    fun undoAfterClearingBringsTheCheckedItemsBack() = runTest {
        repository.tasks.value = listOf(task(1), task(2, done = true), task(3, done = true))
        readyWithLists(shopping)
        viewModel.clearChecked(7)

        viewModel.undoDeletion(viewModel.message.value as UserMessage.Deleted)

        assertEquals(listOf(1L, 2L, 3L), shown())
        assertTrue(repoTask(2).isDone && repoTask(3).isDone)
        assertTrue(repository.deleted.isEmpty())
    }

    @Test
    fun clearCheckedWithNothingCheckedDoesNothing() = runTest {
        repository.tasks.value = listOf(task(1))
        readyWithLists(shopping)

        viewModel.clearChecked(7)

        assertNull(viewModel.confirmation.value)
        assertNull(viewModel.message.value)
    }

    // --- Réordonner ---

    @Test
    fun droppedItemGetsASortingBetweenItsNewNeighbours() = runTest {
        repository.tasks.value = listOf(task(1), task(2), task(3))
        readyWithLists(shopping)

        viewModel.reorder(7, orderedIds = listOf(1, 3, 2), movedId = 3)

        assertEquals(listOf(mapOf(3L to 1500L)), repository.reorders)
        assertEquals(listOf(1L, 3L, 2L), lists.tabs.single().view.todo.map { it.id })
    }

    @Test
    fun droppingInPlaceWritesNothing() = runTest {
        repository.tasks.value = listOf(task(1), task(2))
        readyWithLists(shopping)

        viewModel.reorder(7, orderedIds = listOf(1, 2), movedId = 2)

        assertEquals(0, repository.writeAttempts)
    }

    @Test
    fun refusedReorderMarksTheListReadOnly() = runTest {
        repository.tasks.value = listOf(task(1), task(2))
        readyWithLists(shopping)
        repository.writeFailures += UnsupportedOperationException("lecture seule")

        viewModel.reorder(7, orderedIds = listOf(2, 1), movedId = 2)

        assertTrue(lists.tabs.single().readOnly)
        assertEquals(listOf(1L, 2L), lists.tabs.single().view.todo.map { it.id })
    }

    // --- Suggestions ---

    @Test
    fun typedTextsGoToTheListHistory() = runTest {
        repository.tasks.value = listOf(task(1))
        readyWithLists(shopping, memo)

        viewModel.addTask(7, "Lait")
        viewModel.addTask(8, "Stylos")
        viewModel.rename(repoTask(1), "Pain complet")

        assertEquals(listOf("Pain complet", "Lait"), lists.tab(7)!!.history)
        assertEquals(listOf("Stylos"), lists.tab(8)!!.history)
    }

    @Test
    fun deletedItemsStaySuggested() = runTest {
        repository.tasks.value = listOf(task(1), task(2, done = true))
        readyWithLists(shopping)

        viewModel.requestDelete(repoTask(1))
        viewModel.commitPendingDeletions()
        viewModel.clearChecked(7)
        viewModel.commitPendingDeletions()

        assertEquals(listOf("t2", "t1"), history.histories.value[7])
        assertEquals(listOf("t1"), suggestionsFor("t1", lists.tabs.single().history, lists.tabs.single().tasks).map { it.title })
    }

    @Test
    fun checkedSuggestionUnchecksTheItem() = runTest {
        repository.tasks.value = listOf(task(1, done = true))
        readyWithLists(shopping)
        val suggestion = suggestionsFor("t", lists.tabs.single().history, lists.tabs.single().tasks).single()

        viewModel.applySuggestion(7, suggestion)

        assertFalse(repoTask(1).isDone)
        assertTrue(repository.appended.isEmpty())
    }

    @Test
    fun otherSuggestionAddsTheItem() = runTest {
        history.histories.value = mapOf(7L to listOf("Fromage râpé"))
        readyWithLists(shopping)
        val suggestion = suggestionsFor("fro", lists.tabs.single().history, lists.tabs.single().tasks).single()

        viewModel.applySuggestion(7, suggestion)

        assertEquals("Fromage râpé", repository.appended.single().second)
    }

    @Test
    fun vanishedListLosesItsHistory() = runTest {
        history.histories.value = mapOf(7L to listOf("Lait"), 8L to listOf("Stylos"))
        readyWithLists(shopping, memo)

        repository.lists.value = listOf(shopping)

        assertEquals(mapOf(7L to listOf("Lait")), history.histories.value)
    }

    // --- Réglages de l'appli ---

    @Test
    fun settingsListEveryListWithItsChoice() = runTest {
        readyWithLists(shopping, hidden, memo)
        assertEquals(listOf(7L to true, 9L to false, 8L to true), viewModel.listChoices.value.map { it.list.id to it.shown })
    }

    @Test
    fun checkingAListInTheSettingsAddsItsTab() = runTest {
        readyWithLists(shopping, hidden, memo)

        viewModel.setListShown(9, true)
        viewModel.setListShown(7, false)

        assertEquals(listOf(9L, 8L), lists.tabs.map { it.list.id })
        assertEquals(mapOf(9L to true, 7L to false), settings.tabPreferences.value.choices)
    }

    @Test
    fun theLastShownListCannotBeUnchecked() = runTest {
        readyWithLists(shopping, hidden)

        viewModel.setListShown(7, false)

        assertTrue(settings.tabPreferences.value.choices.isEmpty())
        assertEquals(listOf(7L), lists.tabs.map { it.list.id })
    }

    @Test
    fun tabOrderFollowsTheSettings() = runTest {
        readyWithLists(shopping, memo)

        viewModel.setTabOrder(listOf(8, 7))

        assertEquals(listOf(8L, 7L), lists.tabs.map { it.list.id })
        assertEquals(TabPreferences(order = listOf(8, 7)), settings.tabPreferences.value)
    }

    @Test
    fun displayPreferencesAreSaved() = runTest {
        readyWithLists(shopping)

        viewModel.updateDisplay { it.copy(addMode = AddMode.Button) }

        assertEquals(AddMode.Button, viewModel.display.value.addMode)
    }

    @Test
    fun settingsShowNoListsWhileAgendulaIsMissing() = runTest {
        collect()
        assertTrue(viewModel.listChoices.value.isEmpty())
    }
}
