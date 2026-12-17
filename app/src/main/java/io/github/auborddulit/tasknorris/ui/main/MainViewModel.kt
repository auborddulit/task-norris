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
import io.github.auborddulit.tasknorris.domain.Suggestion
import io.github.auborddulit.tasknorris.domain.SuggestionHistory
import io.github.auborddulit.tasknorris.domain.CheckAction
import io.github.auborddulit.tasknorris.domain.CheckedMode
import io.github.auborddulit.tasknorris.domain.DisplayPreferences
import io.github.auborddulit.tasknorris.domain.ListChoice
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.domain.TasksRepository
import io.github.auborddulit.tasknorris.domain.buildListContent
import io.github.auborddulit.tasknorris.domain.checkActionFor
import io.github.auborddulit.tasknorris.domain.descendantsOf
import io.github.auborddulit.tasknorris.domain.arrangeLists
import io.github.auborddulit.tasknorris.domain.displayedLists
import io.github.auborddulit.tasknorris.domain.normalizeTitle
import io.github.auborddulit.tasknorris.domain.planAppend
import io.github.auborddulit.tasknorris.domain.planReorder
import io.github.auborddulit.tasknorris.domain.selectedListId
import io.github.auborddulit.tasknorris.domain.viewFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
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
 * Vérifie l'état d'Agendula, affiche les listes en onglets, et porte toutes les
 * actions sur les éléments : cocher, ajouter, modifier, déplacer, supprimer.
 *
 * L'état d'Agendula est relu à chaque [refresh] (appelé quand l'appli revient au
 * premier plan) : il suffit d'installer Agendula ou d'accorder la permission puis
 * de revenir dans Task Norris.
 *
 * [appScope] survit à l'écran : une suppression en attente y va au bout même si
 * l'utilisateur quitte l'appli.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val locator: AgendulaLocator,
    private val repositoryFor: (AgendulaBuild) -> TasksRepository,
    private val settings: AppSettings,
    private val history: SuggestionHistory,
    private val appScope: CoroutineScope,
    private val retryDelayMillis: Long = 1_000,
) : ViewModel() {

    private val refreshRequests = MutableStateFlow(0)
    private val retryRequests = MutableStateFlow(0)
    private val permissionPermanentlyDenied = MutableStateFlow(false)

    /** Dépôt d'Agendula en cours d'utilisation, et dernières lectures. */
    private var repository: TasksRepository? = null
    private var latestTasks: List<Task> = emptyList()
    private var latestLists: List<TaskList> = emptyList()
    private var latestModes: Map<Long, CheckedMode> = emptyMap()

    /** Tâches masquées en attendant leur suppression, ou déjà supprimées. */
    private val hiddenTaskIds = MutableStateFlow<Set<Long>>(emptySet())
    private var messageSerial = 0L

    private val _message = MutableStateFlow<UserMessage?>(null)

    /** Message à afficher. Une suppression attend [undoDeletion] ou [deletionExpired]. */
    val message: StateFlow<UserMessage?> = _message.asStateFlow()

    private val _confirmation = MutableStateFlow<Confirmation?>(null)

    /** Action en attente de confirmation : [confirm] ou [dismissConfirmation]. */
    val confirmation: StateFlow<Confirmation?> = _confirmation.asStateFlow()

    private val _listChoices = MutableStateFlow<List<ListChoice>>(emptyList())

    /** Toutes les listes d'Agendula, dans l'ordre choisi, pour les réglages. */
    val listChoices: StateFlow<List<ListChoice>> = _listChoices.asStateFlow()

    /** Réglages d'affichage de l'appli. */
    val display: StateFlow<DisplayPreferences> =
        settings.display.stateIn(viewModelScope, SharingStarted.Eagerly, DisplayPreferences())

    private val status: Flow<AgendulaStatus> =
        refreshRequests.map { locator.status() }.distinctUntilChanged()

    val uiState: StateFlow<MainUiState> =
        combine(status, retryRequests, permissionPermanentlyDenied) { status, _, denied -> status to denied }
            .flatMapLatest { (status, denied) -> stateFor(status, denied) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainUiState.Loading)

    // --- État d'Agendula ---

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

    // --- Onglets et réglages de liste ---

    /** L'utilisateur a ouvert cet onglet : il sera rouvert au prochain lancement. */
    fun selectList(listId: Long) {
        viewModelScope.launch { settings.setLastListId(listId) }
    }

    fun setCheckedMode(listId: Long, mode: CheckedMode) {
        viewModelScope.launch { settings.setCheckedMode(listId, mode) }
    }

    // --- Réglages de l'appli ---

    /** Coche ou décoche une liste dans « Listes affichées ». La dernière liste cochée ne peut pas être décochée. */
    fun setListShown(listId: Long, shown: Boolean) {
        val choices = _listChoices.value
        if (!shown && choices.none { it.shown && it.list.id != listId }) return
        _listChoices.value = choices.map { if (it.list.id == listId) it.copy(shown = shown) else it }
        viewModelScope.launch { settings.setListShown(listId, shown) }
    }

    /** Nouvel ordre des onglets, après un glisser-déposer dans les réglages. */
    fun setTabOrder(listIds: List<Long>) {
        val byId = _listChoices.value.associateBy { it.list.id }
        _listChoices.value = listIds.mapNotNull(byId::get)
        viewModelScope.launch { settings.setTabOrder(listIds) }
    }

    fun updateDisplay(transform: (DisplayPreferences) -> DisplayPreferences) {
        viewModelScope.launch { settings.updateDisplay(transform) }
    }

    // --- Éléments ---

    /**
     * Coche ou décoche un élément. Un élément coché donne un bandeau « Annuler » ;
     * en mode Supprimer, il part ensuite à la corbeille.
     */
    fun setDone(task: Task, done: Boolean) {
        if (task.isDone == done) return
        val mode = latestModes[task.listId] ?: CheckedMode.DEFAULT
        val hasSubtasks = descendantsOf(task.id, latestTasks).isNotEmpty()
        when {
            !done -> write(task.listId) { it.setDone(task.id, false) }
            checkActionFor(mode, hasSubtasks) == CheckAction.CheckThenDelete -> {
                val deletion = startDeletion(task, hidden = setOf(task.id), uncheckOnUndo = true)
                write(task.listId, onFailure = { cancelDeletion(deletion) }) { it.setDone(task.id, true) }
            }
            else -> {
                val checked = UserMessage.Checked(task.title, task.id, task.listId, ++messageSerial)
                post(checked)
                write(task.listId, onFailure = { dismiss(checked) }) { it.setDone(task.id, true) }
            }
        }
    }

    /** « Annuler » touché après avoir coché : l'élément redevient à faire. */
    fun undoCheck(checked: UserMessage.Checked) {
        dismiss(checked)
        write(checked.listId) { it.setDone(checked.taskId, false) }
    }

    /**
     * Ajoute un élément en bas des éléments à faire. Renvoie faux si le texte est
     * vide : le champ garde alors ce qui a été saisi.
     */
    fun addTask(listId: Long, input: String): Boolean {
        val title = normalizeTitle(input) ?: return false
        val plan = planAppend(latestTasks.filter { it.listId == listId })
        remember(listId, title)
        write(listId) { it.appendTask(listId, title, plan) }
        return true
    }

    /** Suggestion touchée : un élément coché est décoché, sinon le texte est ajouté. */
    fun applySuggestion(listId: Long, suggestion: Suggestion) {
        val checked = suggestion.checkedTask
        if (checked != null) {
            remember(listId, suggestion.title)
            setDone(checked, done = false)
        } else {
            addTask(listId, suggestion.title)
        }
    }

    /** Change le texte d'un élément. Un texte vide ou inchangé ne fait rien. */
    fun rename(task: Task, input: String) {
        val title = normalizeTitle(input) ?: return
        if (title == task.title) return
        remember(task.listId, title)
        write(task.listId) { it.rename(task.id, title) }
    }

    /**
     * Glisser-déposer terminé. [orderedIds] : les éléments à faire dans le nouvel
     * ordre affiché, [movedId] : celui qu'on a déplacé.
     */
    fun reorder(listId: Long, orderedIds: List<Long>, movedId: Long) {
        val byId = latestTasks.associateBy(Task::id)
        val todo = orderedIds.mapNotNull(byId::get)
        val sortings = planReorder(todo, movedId)
        if (sortings.isEmpty()) return
        write(listId) { it.reorder(sortings) }
    }

    /** Supprime un élément et ses sous-tâches, tout de suite, avec un bandeau « Annuler ». */
    fun requestDelete(task: Task) {
        val hidden = setOf(task.id) + descendantsOf(task.id, latestTasks).map(Task::id)
        startDeletion(task, hidden, uncheckOnUndo = false)
    }

    /** Déplace un élément en bas d'une autre liste. Une tâche mère demande d'abord confirmation. */
    fun requestMove(task: Task, target: TaskList) {
        if (target.id == task.listId) return
        val subtasks = descendantsOf(task.id, latestTasks)
        if (subtasks.isEmpty()) {
            move(task, target)
        } else {
            _confirmation.value = Confirmation.MoveWithSubtasks(task, target, subtasks.size)
        }
    }

    /**
     * « Vider les cochés » : tous les éléments cochés de la liste (et leurs sous-tâches)
     * disparaissent tout de suite, et sont supprimés à la fin du bandeau « Annuler ».
     */
    fun clearChecked(listId: Long) {
        if (latestLists.none { it.id == listId }) return
        val alreadyHidden = hiddenTaskIds.value
        val done = latestTasks.filter { it.listId == listId && it.isDone && !it.isRecurring && it.id !in alreadyHidden }
        if (done.isEmpty()) return
        val doneIds = done.map(Task::id).toSet()
        val hidden = doneIds + done.flatMap { task -> descendantsOf(task.id, latestTasks).map(Task::id) }
        rememberTitles(listId, done.map(Task::title))
        val deletion = UserMessage.Deleted(
            title = done.first().title,
            rootIds = doneIds,
            hiddenIds = hidden,
            uncheckOnUndo = false,
            serial = ++messageSerial,
            cleared = true,
        )
        hiddenTaskIds.update { it + hidden }
        post(deletion)
    }

    fun confirm() {
        val confirmation = _confirmation.value ?: return
        _confirmation.value = null
        when (confirmation) {
            is Confirmation.MoveWithSubtasks -> move(confirmation.task, confirmation.target)
        }
    }

    fun dismissConfirmation() {
        _confirmation.value = null
    }

    // --- Suppression avec « Annuler » ---

    /** « Annuler » touché : l'élément revient, et redevient à faire s'il avait été coché. */
    fun undoDeletion(deletion: UserMessage.Deleted) {
        if (_message.value == deletion) _message.value = null
        hiddenTaskIds.update { it - deletion.hiddenIds }
        if (deletion.uncheckOnUndo) {
            val listId = latestTasks.firstOrNull { it.id in deletion.rootIds }?.listId ?: return
            write(listId) { repo -> deletion.rootIds.forEach { repo.setDone(it, false) } }
        }
    }

    /** La barre « Annuler » a disparu : la suppression a lieu. */
    fun deletionExpired(deletion: UserMessage.Deleted) {
        if (_message.value == deletion) _message.value = null
        commit(deletion)
    }

    /** L'appli passe en arrière-plan : les suppressions en attente ont lieu tout de suite. */
    fun commitPendingDeletions() {
        val pending = _message.value as? UserMessage.Deleted ?: return
        _message.value = null
        commit(pending)
    }

    fun messageShown() {
        if (_message.value is UserMessage.Error) _message.value = null
    }

    /** Le bandeau d'un élément coché a disparu sans « Annuler ». */
    fun checkExpired(checked: UserMessage.Checked) = dismiss(checked)

    // --- Interne ---

    private fun move(task: Task, target: TaskList) {
        val plan = planAppend(latestTasks.filter { it.listId == target.id })
        // La liste en lecture seule peut être la source ou la cible : on ne marque rien.
        write(task.listId, markReadOnly = false) {
            it.move(task.id, target.id, plan, detachFromParent = task.parentId != null)
        }
    }

    /** Garde un texte dans l'historique des suggestions, pour le proposer même une fois l'élément supprimé. */
    private fun remember(listId: Long, title: String) = rememberTitles(listId, listOf(title))

    private fun rememberTitles(listId: Long, titles: List<String>) {
        if (titles.isEmpty()) return
        appScope.launch { history.record(listId, titles) }
    }

    private fun startDeletion(task: Task, hidden: Set<Long>, uncheckOnUndo: Boolean): UserMessage.Deleted {
        remember(task.listId, task.title)
        val deletion = UserMessage.Deleted(task.title, setOf(task.id), hidden, uncheckOnUndo, ++messageSerial)
        hiddenTaskIds.update { it + hidden }
        post(deletion)
        return deletion
    }

    private fun cancelDeletion(deletion: UserMessage.Deleted) {
        hiddenTaskIds.update { it - deletion.hiddenIds }
        dismiss(deletion)
    }

    /** Retire un message s'il est encore affiché. */
    private fun dismiss(message: UserMessage) {
        if (_message.value == message) _message.value = null
    }

    /**
     * Supprime pour de bon. Lancé dans la portée de l'appli : la suppression a
     * lieu même si l'écran est fermé entre-temps.
     */
    private fun commit(deletion: UserMessage.Deleted) {
        val repository = repository ?: return
        val listId = latestTasks.firstOrNull { it.id in deletion.rootIds }?.listId
        appScope.launch {
            try {
                try {
                    repository.delete(deletion.rootIds)
                } catch (_: IllegalStateException) {
                    delay(retryDelayMillis)
                    repository.delete(deletion.rootIds)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                hiddenTaskIds.update { it - deletion.hiddenIds }
                onWriteFailed(listId, e)
            }
        }
    }

    /** Affiche un message. Une suppression encore en attente a lieu avant d'être remplacée. */
    private fun post(message: UserMessage) {
        val previous = _message.value
        _message.value = message
        if (previous is UserMessage.Deleted && previous != message) commit(previous)
    }

    private fun stateFor(status: AgendulaStatus, denied: Boolean): Flow<MainUiState> {
        if (status !is AgendulaStatus.Ready) _listChoices.value = emptyList()
        return when (status) {
            AgendulaStatus.NotInstalled -> flowOf(welcome(WelcomeProblem.NotInstalled))
            is AgendulaStatus.TooOld -> flowOf(welcome(WelcomeProblem.TooOld(status.installedVersion)))
            is AgendulaStatus.PermissionMissing ->
                flowOf(welcome(WelcomeProblem.PermissionMissing(status.build, denied)))
            is AgendulaStatus.Ready -> listsState(status.build)
        }
    }

    private fun listsState(build: AgendulaBuild): Flow<MainUiState> {
        val repository = repositoryFor(build).also { this.repository = it }
        return repository.observeLists()
            .onEach { lists ->
                // Une liste vide peut venir d'un changement de stockage d'Agendula :
                // on ne perd pas les réglages pour autant.
                if (lists.isNotEmpty()) {
                    val ids = lists.map(TaskList::id).toSet()
                    settings.forgetListsExcept(ids)
                    history.forgetListsExcept(ids)
                }
            }
            .combine(settings.tabPreferences) { lists, prefs -> arrangeLists(lists, prefs) }
            .onEach { _listChoices.value = it }
            .map { displayedLists(it) }
            .distinctUntilChanged()
            .onEach { latestLists = it }
            .flatMapLatest { lists ->
                if (lists.isEmpty()) {
                    flowOf(welcome(WelcomeProblem.NoLists(build)))
                } else {
                    tabsState(build, repository, lists)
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

    private fun tabsState(
        build: AgendulaBuild,
        repository: TasksRepository,
        lists: List<TaskList>,
    ): Flow<MainUiState> = combine(
        repository.observeTasks(lists.map(TaskList::id).toSet()).onEach { latestTasks = it },
        settings.readOnlyListIds,
        settings.lastListId,
        settings.checkedModes.onEach { latestModes = it },
        hiddenTaskIds,
    ) { tasks, readOnly, lastListId, modes, hidden -> TabInputs(tasks, readOnly, lastListId, modes, hidden) }
        .combine(history.histories) { inputs, histories ->
            val byList = inputs.tasks.filter { it.id !in inputs.hidden }.groupBy(Task::listId)
            MainUiState.Lists(
                build = build,
                tabs = lists.map { list ->
                    val mode = inputs.modes[list.id] ?: CheckedMode.DEFAULT
                    val tasks = byList[list.id].orEmpty()
                    ListTab(
                        list = list,
                        view = viewFor(buildListContent(tasks), mode),
                        readOnly = list.id in inputs.readOnly,
                        checkedMode = mode,
                        tasks = tasks,
                        history = histories[list.id].orEmpty(),
                    )
                },
                selectedListId = selectedListId(lists, inputs.lastListId) ?: lists.first().id,
            )
        }

    private data class TabInputs(
        val tasks: List<Task>,
        val readOnly: Set<Long>,
        val lastListId: Long?,
        val modes: Map<Long, CheckedMode>,
        val hidden: Set<Long>,
    )

    /**
     * Lance une écriture. Une `IllegalStateException` (Agendula qui démarre) est
     * retentée une fois ; les autres erreurs donnent un message, jamais un plantage.
     */
    private fun write(
        listId: Long,
        markReadOnly: Boolean = true,
        onFailure: () -> Unit = {},
        block: suspend (TasksRepository) -> Unit,
    ) {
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
                onFailure()
                onWriteFailed(if (markReadOnly) listId else null, e)
            }
        }
    }

    private suspend fun onWriteFailed(listId: Long?, error: Exception) {
        val kind = when (error) {
            is UnsupportedOperationException -> {
                listId?.let { settings.markReadOnly(it) }
                ErrorKind.ReadOnlyList
            }
            is IllegalStateException -> ErrorKind.ExternalStorage
            is SecurityException -> {
                refresh()
                ErrorKind.WritePermissionLost
            }
            else -> ErrorKind.WriteFailed
        }
        post(UserMessage.Error(kind))
    }

    private fun welcome(problem: WelcomeProblem) = MainUiState.Welcome(problem)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as TaskNorrisApplication
                MainViewModel(app.agendulaLocator, app::tasksRepository, app.settings, app.suggestionHistory, app.appScope)
            }
        }
    }
}
