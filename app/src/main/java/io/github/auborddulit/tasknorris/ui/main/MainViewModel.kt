package io.github.auborddulit.tasknorris.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.auborddulit.tasknorris.TaskNorrisApplication
import io.github.auborddulit.tasknorris.domain.AgendulaBuild
import io.github.auborddulit.tasknorris.domain.AgendulaLocator
import io.github.auborddulit.tasknorris.domain.AgendulaStatus
import io.github.auborddulit.tasknorris.domain.AppSettings
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.domain.TasksRepository
import io.github.auborddulit.tasknorris.domain.buildListContent
import io.github.auborddulit.tasknorris.domain.displayedLists
import io.github.auborddulit.tasknorris.domain.normalizeTitle
import io.github.auborddulit.tasknorris.domain.planAppend
import io.github.auborddulit.tasknorris.domain.selectedListId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Vérifie l'état d'Agendula, affiche les listes en onglets, coche et ajoute.
 *
 * L'état d'Agendula est relu à chaque [refresh] (appelé quand l'appli revient au
 * premier plan) : il suffit d'installer Agendula ou d'accorder la permission puis
 * de revenir dans Task Norris.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val locator: AgendulaLocator,
    private val repositoryFor: (AgendulaBuild) -> TasksRepository,
    private val settings: AppSettings,
    private val retryDelayMillis: Long = 1_000,
) : ViewModel() {

    private val refreshRequests = MutableStateFlow(0)
    private val retryRequests = MutableStateFlow(0)
    private val permissionPermanentlyDenied = MutableStateFlow(false)

    /** Dépôt d'Agendula en cours d'utilisation, et dernières tâches lues. */
    private var repository: TasksRepository? = null
    private var latestTasks: List<Task> = emptyList()

    private val _message = MutableStateFlow<UserMessage?>(null)

    /** Message à afficher, puis à acquitter avec [messageShown]. */
    val message: StateFlow<UserMessage?> = _message.asStateFlow()

    private val status: Flow<AgendulaStatus> =
        refreshRequests.map { locator.status() }.distinctUntilChanged()

    val uiState: StateFlow<MainUiState> =
        combine(status, retryRequests, permissionPermanentlyDenied) { status, _, denied -> status to denied }
            .flatMapLatest { (status, denied) -> stateFor(status, denied) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainUiState.Loading)

    /** Relit l'état d'Agendula (installé, version, permissions). */
    fun refresh() {
        refreshRequests.update { it + 1 }
    }

    /** Relance la lecture après une erreur du fournisseur. */
    fun retry() {
        retryRequests.update { it + 1 }
        refresh()
    }

    /**
     * Résultat de la demande de permission. [canAskAgain] est faux quand Android
     * ne montrera plus la demande : il faut alors ouvrir ses réglages.
     */
    fun onPermissionResult(granted: Boolean, canAskAgain: Boolean) {
        permissionPermanentlyDenied.value = !granted && !canAskAgain
        refresh()
    }

    /** L'utilisateur a ouvert cet onglet : il sera rouvert au prochain lancement. */
    fun selectList(listId: Long) {
        viewModelScope.launch { settings.setLastListId(listId) }
    }

    /** Coche ou décoche un élément. */
    fun setDone(task: Task, done: Boolean) {
        if (task.isDone == done) return
        write(task.listId) { it.setDone(task.id, done) }
    }

    /**
     * Ajoute un élément en bas des éléments à faire. Renvoie faux si le texte est
     * vide : le champ garde alors ce qui a été saisi.
     */
    fun addTask(listId: Long, input: String): Boolean {
        val title = normalizeTitle(input) ?: return false
        val plan = planAppend(latestTasks.filter { it.listId == listId })
        write(listId) { it.appendTask(listId, title, plan) }
        return true
    }

    fun messageShown() {
        _message.value = null
    }

    private fun stateFor(status: AgendulaStatus, denied: Boolean): Flow<MainUiState> = when (status) {
        AgendulaStatus.NotInstalled -> flowOf(welcome(WelcomeProblem.NotInstalled))
        is AgendulaStatus.TooOld -> flowOf(welcome(WelcomeProblem.TooOld(status.installedVersion)))
        is AgendulaStatus.PermissionMissing ->
            flowOf(welcome(WelcomeProblem.PermissionMissing(status.build, denied)))
        is AgendulaStatus.Ready -> listsState(status.build)
    }

    private fun listsState(build: AgendulaBuild): Flow<MainUiState> {
        val repository = repositoryFor(build).also { this.repository = it }
        return repository.observeLists()
            .onEach { lists ->
                // Une liste vide peut venir d'un changement de stockage d'Agendula :
                // on ne perd pas les réglages pour autant.
                if (lists.isNotEmpty()) settings.forgetListsExcept(lists.map(TaskList::id).toSet())
            }
            .map { displayedLists(it) }
            .distinctUntilChanged()
            .flatMapLatest { lists ->
                if (lists.isEmpty()) {
                    flowOf(welcome(WelcomeProblem.NoLists(build)))
                } else {
                    val ids = lists.map(TaskList::id).toSet()
                    combine(
                        repository.observeTasks(ids).onEach { latestTasks = it },
                        settings.readOnlyListIds,
                        settings.lastListId,
                    ) { tasks, readOnly, lastListId ->
                        val byList = tasks.groupBy(Task::listId)
                        MainUiState.Lists(
                            tabs = lists.map { list ->
                                ListTab(list, buildListContent(byList[list.id].orEmpty()), list.id in readOnly)
                            },
                            selectedListId = selectedListId(lists, lastListId) ?: lists.first().id,
                        )
                    }
                }
            }
            .catch { error ->
                emit(
                    welcome(
                        if (error is SecurityException) {
                            WelcomeProblem.PermissionMissing(build, permanentlyDenied = false)
                        } else {
                            WelcomeProblem.ProviderError(build)
                        },
                    ),
                )
            }
    }

    /**
     * Lance une écriture. Une `IllegalStateException` (Agendula qui démarre) est
     * retentée une fois ; les autres erreurs donnent un message, jamais un plantage.
     */
    private fun write(listId: Long, block: suspend (TasksRepository) -> Unit) {
        val repository = repository ?: return
        viewModelScope.launch {
            try {
                try {
                    block(repository)
                } catch (_: IllegalStateException) {
                    delay(retryDelayMillis)
                    block(repository)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onWriteFailed(listId, e)
            }
        }
    }

    private suspend fun onWriteFailed(listId: Long, error: Exception) {
        _message.value = when (error) {
            is UnsupportedOperationException -> {
                settings.markReadOnly(listId)
                UserMessage.ReadOnlyList
            }
            is IllegalStateException -> UserMessage.ExternalStorage
            is SecurityException -> {
                refresh()
                UserMessage.WritePermissionLost
            }
            else -> UserMessage.WriteFailed
        }
    }

    private fun welcome(problem: WelcomeProblem) = MainUiState.Welcome(problem)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as TaskNorrisApplication
                MainViewModel(app.agendulaLocator, app::tasksRepository, app.settings)
            }
        }
    }
}
