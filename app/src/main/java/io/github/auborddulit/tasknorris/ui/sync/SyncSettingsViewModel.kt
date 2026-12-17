package io.github.auborddulit.tasknorris.ui.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.jeanlucmakiola.caldav.CalDavDiscovery
import de.jeanlucmakiola.caldav.CollectionInfo
import io.github.auborddulit.tasknorris.TaskNorrisApplication
import io.github.auborddulit.tasknorris.data.sync.AccountSummary
import io.github.auborddulit.tasknorris.data.sync.NoticeRecord
import io.github.auborddulit.tasknorris.data.sync.SyncAccounts
import io.github.auborddulit.tasknorris.data.sync.SyncScheduler
import io.github.auborddulit.tasknorris.domain.AppSettings
import io.github.auborddulit.tasknorris.domain.SyncIntervals
import io.github.auborddulit.tasknorris.domain.SyncMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okhttp3.HttpUrl

/** Le choix des listes synchronisées d'un compte, relu sur le serveur. */
sealed interface AccountListsState {
    data object Loading : AccountListsState

    data class Loaded(val collections: List<CollectionInfo>, val selected: Set<HttpUrl>) : AccountListsState

    /** Le compte est arrêté : il faut d'abord se reconnecter. */
    data object NeedsSignIn : AccountListsState

    data class Failed(val cause: CalDavDiscovery.Outcome.Cause?) : AccountListsState
}

/**
 * Enlever des listes ferait perdre [pending] modifications pas encore envoyées :
 * on le dit avant (cela ne se défait pas).
 */
data class DropListsWarning(val pending: Int)

/**
 * La section « Synchronisation » des réglages, en synchro intégrée : comptes,
 * fréquence, listes synchronisées, messages de la synchro.
 *
 * Rien n'est lu (ni base, ni réseau) tant que le mode est Agendula.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SyncSettingsViewModel(
    private val settings: AppSettings,
    private val accountsProvider: () -> SyncAccounts,
    private val schedulerProvider: () -> SyncScheduler,
    private val appScope: CoroutineScope,
) : ViewModel() {

    private val accounts by lazy(accountsProvider)
    private val scheduler by lazy(schedulerProvider)

    private val builtIn = settings.syncMode

    val summaries: StateFlow<List<AccountSummary>> =
        builtIn.flatMapLatest { mode -> if (mode == SyncMode.BuiltIn) accounts.observe() else flowOf(emptyList()) }
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Vrai pendant qu'une synchro tourne. */
    val syncing: StateFlow<Boolean> =
        builtIn.flatMapLatest { mode -> if (mode == SyncMode.BuiltIn) scheduler.running else flowOf(false) }
            .catch { emit(false) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val intervalMinutes: StateFlow<Int> =
        settings.syncIntervalMinutes.stateIn(viewModelScope, SharingStarted.Eagerly, SyncIntervals.DEFAULT_MINUTES)

    private val noticesFor = MutableStateFlow<Long?>(null)

    /** Les messages de la synchro pour le compte ouvert par [openAccount]. */
    val notices: StateFlow<List<NoticeRecord>> =
        noticesFor.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else accounts.observeNotices(id) }
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _lists = MutableStateFlow<AccountListsState>(AccountListsState.Loading)
    val lists: StateFlow<AccountListsState> = _lists.asStateFlow()

    private val _dropWarning = MutableStateFlow<DropListsWarning?>(null)
    val dropWarning: StateFlow<DropListsWarning?> = _dropWarning.asStateFlow()

    private var listsJob: Job? = null

    fun syncNow() = scheduler.syncNow()

    fun setInterval(minutes: Int) {
        viewModelScope.launch {
            settings.setSyncIntervalMinutes(minutes)
            scheduler.setPeriodic(SyncIntervals.sanitize(minutes), intervalChanged = true)
        }
    }

    fun openAccount(accountId: Long?) {
        noticesFor.value = accountId
    }

    /** Relit sur le serveur les listes que ce compte peut synchroniser. */
    fun loadLists(accountId: Long) {
        listsJob?.cancel()
        _lists.value = AccountListsState.Loading
        _dropWarning.value = null
        listsJob = viewModelScope.launch {
            _lists.value = when (val found = runCatching { accounts.collections(accountId) }.getOrNull()) {
                is SyncAccounts.Collections.Found -> AccountListsState.Loaded(
                    collections = found.collections,
                    selected = found.collections.map { it.url }.filter { it.toString() in found.attached }.toSet(),
                )
                SyncAccounts.Collections.NeedsSignIn -> AccountListsState.NeedsSignIn
                is SyncAccounts.Collections.Failed -> AccountListsState.Failed(found.cause)
                null -> AccountListsState.Failed(null)
            }
        }
    }

    fun toggleList(url: HttpUrl) {
        val loaded = _lists.value as? AccountListsState.Loaded ?: return
        val selected = if (url in loaded.selected) loaded.selected - url else loaded.selected + url
        _lists.value = loaded.copy(selected = selected)
    }

    /**
     * Enregistre le choix des listes. [onDone] est appelé une fois le choix
     * enregistré ; si des modifications non envoyées seraient perdues, rien n'est
     * fait et [dropWarning] demande une confirmation ([confirmDrop]).
     */
    fun saveLists(accountId: Long, onDone: () -> Unit) {
        val loaded = _lists.value as? AccountListsState.Loaded ?: return
        if (loaded.selected.isEmpty()) return
        viewModelScope.launch {
            val pending = runCatching { accounts.pendingInDropped(accountId, loaded.collections, loaded.selected) }
                .getOrDefault(0)
            if (pending > 0) {
                _dropWarning.value = DropListsWarning(pending)
            } else {
                applyLists(accountId, loaded, onDone)
            }
        }
    }

    fun confirmDrop(accountId: Long, onDone: () -> Unit) {
        val loaded = _lists.value as? AccountListsState.Loaded ?: return
        _dropWarning.value = null
        viewModelScope.launch { applyLists(accountId, loaded, onDone) }
    }

    fun dismissDropWarning() {
        _dropWarning.value = null
    }

    private suspend fun applyLists(accountId: Long, loaded: AccountListsState.Loaded, onDone: () -> Unit) {
        runCatching { accounts.setSyncedCollections(accountId, loaded.collections, loaded.selected) }
        onDone()
    }

    /** Redonne sa chance à ce que la synchro avait mis de côté. */
    fun retryQuarantined(accountId: Long) {
        viewModelScope.launch { runCatching { accounts.retryQuarantined(accountId) } }
    }

    fun dismissNotices(accountId: Long) {
        viewModelScope.launch { runCatching { accounts.dismissNotices(accountId) } }
    }

    /**
     * Retire le compte du téléphone. Dans la portée de l'appli : rendre le mot de
     * passe d'appli au serveur va au bout même si l'écran est fermé.
     */
    fun removeAccount(accountId: Long) {
        appScope.launch { runCatching { accounts.remove(accountId) } }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as TaskNorrisApplication
                SyncSettingsViewModel(app.settings, { app.sync.accounts }, { app.sync.scheduler }, app.appScope)
            }
        }
    }
}
