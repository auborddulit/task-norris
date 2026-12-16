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
import io.github.auborddulit.tasknorris.domain.TasksRepository
import io.github.auborddulit.tasknorris.domain.buildListContent
import io.github.auborddulit.tasknorris.domain.defaultList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/**
 * Vérifie l'état d'Agendula, puis affiche la liste par défaut.
 *
 * L'état d'Agendula est relu à chaque [refresh] (appelé quand l'appli revient au
 * premier plan) : il suffit d'installer Agendula ou d'accorder la permission puis
 * de revenir dans Task Norris.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val locator: AgendulaLocator,
    private val repositoryFor: (AgendulaBuild) -> TasksRepository,
) : ViewModel() {

    private val refreshRequests = MutableStateFlow(0)
    private val retryRequests = MutableStateFlow(0)
    private val permissionPermanentlyDenied = MutableStateFlow(false)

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

    private fun stateFor(status: AgendulaStatus, denied: Boolean): Flow<MainUiState> = when (status) {
        AgendulaStatus.NotInstalled -> flowOf(welcome(WelcomeProblem.NotInstalled))
        is AgendulaStatus.TooOld -> flowOf(welcome(WelcomeProblem.TooOld(status.installedVersion)))
        is AgendulaStatus.PermissionMissing ->
            flowOf(welcome(WelcomeProblem.PermissionMissing(status.build, denied)))
        is AgendulaStatus.Ready -> listState(status.build)
    }

    private fun listState(build: AgendulaBuild): Flow<MainUiState> {
        val repository = repositoryFor(build)
        return repository.observeLists()
            .map { defaultList(it) }
            .distinctUntilChanged()
            .flatMapLatest { list ->
                if (list == null) {
                    flowOf(welcome(WelcomeProblem.NoLists(build)))
                } else {
                    repository.observeTasks(list.id).map { MainUiState.ShowList(list, buildListContent(it)) }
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

    private fun welcome(problem: WelcomeProblem) = MainUiState.Welcome(problem)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as TaskNorrisApplication
                MainViewModel(app.agendulaLocator, app::tasksRepository)
            }
        }
    }
}
