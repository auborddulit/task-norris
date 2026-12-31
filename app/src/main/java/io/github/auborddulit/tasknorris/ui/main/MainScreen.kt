package io.github.auborddulit.tasknorris.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.EnTeteAccueil
import io.github.auborddulit.kit.ModeTheme
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.TaskNorrisApplication
import io.github.auborddulit.tasknorris.data.sync.AccountConnection
import io.github.auborddulit.tasknorris.data.sync.AccountSummary
import io.github.auborddulit.tasknorris.domain.SyncAlert
import io.github.auborddulit.tasknorris.ui.sync.AccountListsScreen
import io.github.auborddulit.tasknorris.ui.sync.AccountScreen
import io.github.auborddulit.tasknorris.ui.sync.AddAccountScreen
import io.github.auborddulit.tasknorris.ui.sync.SyncSettingsViewModel
import io.github.auborddulit.kit.Kit
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.auborddulit.tasknorris.domain.shareText
import io.github.auborddulit.tasknorris.ui.about.AboutScreen
import io.github.auborddulit.tasknorris.ui.Intents
import io.github.auborddulit.tasknorris.ui.about.ChangelogScreen
import io.github.auborddulit.tasknorris.ui.list.ListSettingsScreen
import io.github.auborddulit.tasknorris.ui.list.ListsScreen
import io.github.auborddulit.tasknorris.ui.settings.AppSettingsScreen
import io.github.auborddulit.tasknorris.ui.welcome.WelcomeAction
import io.github.auborddulit.tasknorris.ui.welcome.WelcomeScreen
import kotlinx.coroutines.withTimeoutOrNull
import io.github.auborddulit.kit.base.R as KitR

/** Durée du bandeau « Annuler » après avoir coché ou supprimé. */
private const val UNDO_MILLIS = 5_000L

/**
 * Écran principal : l'en-tête du kit (icône, nom, menu ⋮ de la liste, ⚙), puis
 * l'accueil ou les listes. Les réglages, l'À propos et « Quoi de neuf » s'ouvrent par-dessus.
 */
@Composable
fun MainScreen(viewModel: MainViewModel = viewModel(factory = MainViewModel.Factory)) {
    val connection = (LocalContext.current.applicationContext as TaskNorrisApplication).sync.connection
    val connectionState by connection.pilote.etat.collectAsStateWithLifecycle()
    val connectionStep by connection.step.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val confirmation by viewModel.confirmation.collectAsStateWithLifecycle()
    val display by viewModel.display.collectAsStateWithLifecycle()
    val listChoices by viewModel.listChoices.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var listSettingsFor by rememberSaveable { mutableStateOf<Long?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    var showChangelog by rememberSaveable { mutableStateOf(false) }
    // Ajout d'un compte (ou reconnexion, avec l'adresse de son serveur), détail d'un compte, ses listes.
    var showAddAccount by rememberSaveable { mutableStateOf(false) }
    var signInAddress by rememberSaveable { mutableStateOf("") }
    var accountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showAccountLists by rememberSaveable { mutableStateOf(false) }
    val syncAlert by viewModel.syncAlert.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    // En arrière-plan, l'appli peut être arrêtée : les suppressions en attente ont lieu tout de suite.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.commitPendingDeletions() }

    UndoBanners(message, snackbarHostState, viewModel)

    val lists = state as? MainUiState.Lists
    fun signInAgain(account: AccountSummary) {
        signInAddress = account.signInAddress
        showAddAccount = true
        // L'adresse d'un compte en http est à vérifier avant d'essayer en https.
        if (account.stop == null) connection.pilote.demarrer(account.signInAddress)
    }

    // La connexion s'ouvre par-dessus tout, et revient d'elle-même si Android a fermé l'appli
    // pendant que l'utilisateur était dans le navigateur.
    if (showAddAccount || AccountConnection.isActive(connectionState, connectionStep)) {
        AddAccountScreen(
            connection = connection,
            startAddress = signInAddress,
            onClose = {
                showAddAccount = false
                signInAddress = ""
            },
        )
        return
    }
    if (showSettings) {
        val syncSettings: SyncSettingsViewModel = viewModel(factory = SyncSettingsViewModel.Factory)
        val openAccount = accountId
        when {
            openAccount != null && showAccountLists -> {
                BackHandler { showAccountLists = false }
                AccountListsScreen(
                    accountId = openAccount,
                    viewModel = syncSettings,
                    onBack = { showAccountLists = false },
                    onSignIn = ::signInAgain,
                )
            }
            openAccount != null -> {
                BackHandler { accountId = null }
                AccountScreen(
                    accountId = openAccount,
                    viewModel = syncSettings,
                    onBack = { accountId = null },
                    onLists = { showAccountLists = true },
                    onSignIn = ::signInAgain,
                )
            }
            showAbout && showChangelog -> {
                BackHandler { showChangelog = false }
                ChangelogScreen(onBack = { showChangelog = false })
            }
            showAbout -> {
                BackHandler { showAbout = false }
                AboutScreen(
                    onBack = { showAbout = false },
                    onChangelog = { showChangelog = true },
                    onOpenUrl = { url -> Intents.openUrl(context, url) },
                )
            }
            else -> {
                BackHandler { showSettings = false }
                AppSettingsScreen(
                    choices = listChoices,
                    display = display,
                    syncSettings = syncSettings,
                    onAccount = { id ->
                        showAccountLists = false
                        accountId = id
                    },
                    onAddAccount = { showAddAccount = true },
                    onBack = { showSettings = false },
                    onListShown = viewModel::setListShown,
                    onOrderChanged = viewModel::setTabOrder,
                    onDisplayChange = viewModel::updateDisplay,
                    onThemeChange = { mode: ModeTheme -> viewModel.updateDisplay { it.copy(theme = mode.cle) } },
                    onAccentChange = { accent: Accent -> viewModel.updateDisplay { it.copy(accent = accent.cle) } },
                    onAbout = { showAbout = true },
                )
            }
        }
        return
    }
    val settingsTab = listSettingsFor?.let { id -> lists?.tab(id) }
    if (settingsTab != null && lists != null) {
        BackHandler { listSettingsFor = null }
        ListSettingsScreen(
            tab = settingsTab,
            onBack = { listSettingsFor = null },
            onModeSelected = { mode -> viewModel.setCheckedMode(settingsTab.list.id, mode) },
            onAisleSorting = { sorted -> viewModel.setAisleSorting(settingsTab.list.id, sorted) },
        )
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            EnTeteAccueil(
                icone = painterResource(R.drawable.ic_trait),
                debutNom = stringResource(R.string.app_name_start),
                finNom = stringResource(R.string.app_name_end),
                onReglages = { showSettings = true },
                modifier = Modifier.statusBarsPadding(),
                actions = {
                    val selected = lists?.tab(lists.selectedListId)
                    if (selected != null) {
                        val shareTitle = stringResource(R.string.share_title, selected.list.name)
                        MainMenu(
                            selected = selected,
                            onShare = {
                                Intents.shareText(
                                    context,
                                    shareText(selected.list.name, selected.view.todo),
                                    shareTitle,
                                )
                            },
                            onClearChecked = { viewModel.clearChecked(selected.list.id) },
                            onListSettings = { listSettingsFor = selected.list.id },
                            onSyncNow = viewModel::syncNow,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .consumeWindowInsets(innerPadding)
        when (val current = state) {
            MainUiState.Loading -> Box(contentModifier)
            is MainUiState.Welcome -> WelcomeScreen(
                problem = current.problem,
                onAction = { action ->
                    when (action) {
                        WelcomeAction.Retry -> viewModel.retry()
                        WelcomeAction.AddAccount -> showAddAccount = true
                        WelcomeAction.OpenSettings -> showSettings = true
                    }
                },
                modifier = contentModifier,
            )
            is MainUiState.Lists -> Column(contentModifier) {
                // Ce que la synchro ne règle pas seule : un bandeau mène aux réglages.
                syncAlert?.let { alert -> SyncAlertBanner(alert, onClick = { showSettings = true }) }
                ListsScreen(
                state = current,
                snackbarHostState = snackbarHostState,
                onSelectList = viewModel::selectList,
                onSetDone = viewModel::setDone,
                onAdd = viewModel::addTask,
                onRename = viewModel::rename,
                onDelete = viewModel::requestDelete,
                onMove = viewModel::requestMove,
                onReorder = viewModel::reorder,
                onReorderAisles = viewModel::reorderAisles,
                onChangeAisle = viewModel::changeAisle,
                onSuggestion = viewModel::applySuggestion,
                modifier = Modifier.fillMaxSize(),
                display = display,
                )
            }
        }
    }

    confirmation?.let {
        ConfirmationDialog(it, onConfirm = viewModel::confirm, onDismiss = viewModel::dismissConfirmation)
    }
}

/** Bandeau au-dessus des onglets : reconnexion nécessaire, ou modifications abandonnées. */
@Composable
private fun SyncAlertBanner(alert: SyncAlert, onClick: () -> Unit) {
    val colors = Kit.couleurs
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.carte)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, end = 8.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(
                when (alert) {
                    SyncAlert.SignInNeeded -> R.string.sync_alert_sign_in
                    SyncAlert.Notices -> R.string.sync_alert_notices
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = if (alert == SyncAlert.SignInNeeded) colors.erreur else colors.texte,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp),
        )
        Text(
            stringResource(R.string.sync_alert_action),
            style = MaterialTheme.typography.labelLarge,
            color = colors.accent,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

/**
 * Le bandeau du bas : une erreur, ou ce qui vient de se faire avec « Annuler »
 * (élément coché, supprimé, cochés vidés). Pas de question de confirmation.
 */
@Composable
private fun UndoBanners(message: UserMessage?, snackbarHostState: SnackbarHostState, viewModel: MainViewModel) {
    val undo = stringResource(KitR.string.kit_annuler)
    when (val current = message) {
        is UserMessage.Error -> {
            val text = stringResource(current.kind.textRes())
            LaunchedEffect(current) {
                snackbarHostState.showSnackbar(text)
                viewModel.messageShown()
            }
        }
        is UserMessage.Checked -> {
            val text = stringResource(R.string.checked_message, current.title)
            LaunchedEffect(current) {
                val result = withTimeoutOrNull(UNDO_MILLIS) {
                    snackbarHostState.showSnackbar(text, actionLabel = undo, duration = SnackbarDuration.Indefinite)
                }
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.undoCheck(current)
                } else {
                    viewModel.checkExpired(current)
                }
            }
        }
        is UserMessage.Deleted -> {
            val text = when {
                current.cleared -> pluralStringResource(R.plurals.cleared_message, current.rootIds.size, current.rootIds.size)
                current.subtaskCount > 0 -> pluralStringResource(
                    R.plurals.deleted_with_subtasks_message,
                    current.subtaskCount,
                    current.title,
                    current.subtaskCount,
                )
                else -> stringResource(R.string.deleted_message, current.title)
            }
            LaunchedEffect(current) {
                val result = withTimeoutOrNull(UNDO_MILLIS) {
                    snackbarHostState.showSnackbar(text, actionLabel = undo, duration = SnackbarDuration.Indefinite)
                }
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.undoDeletion(current)
                } else {
                    viewModel.deletionExpired(current)
                }
            }
        }
        null -> Unit
    }
}

private fun ErrorKind.textRes(): Int = when (this) {
    ErrorKind.ReadOnlyList -> R.string.message_read_only_list
    ErrorKind.WriteFailed -> R.string.message_write_failed
}
