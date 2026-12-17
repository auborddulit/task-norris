package io.github.auborddulit.tasknorris.ui.main

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.EnTeteAccueil
import io.github.auborddulit.kit.ModeTheme
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.domain.shareText
import io.github.auborddulit.tasknorris.ui.about.AboutScreen
import io.github.auborddulit.tasknorris.ui.about.ChangelogScreen
import io.github.auborddulit.tasknorris.ui.list.ListSettingsScreen
import io.github.auborddulit.tasknorris.ui.list.ListsScreen
import io.github.auborddulit.tasknorris.ui.settings.AgendulaSummary
import io.github.auborddulit.tasknorris.ui.settings.AppSettingsScreen
import io.github.auborddulit.tasknorris.ui.welcome.AgendulaIntents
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
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val confirmation by viewModel.confirmation.collectAsStateWithLifecycle()
    val display by viewModel.display.collectAsStateWithLifecycle()
    val listChoices by viewModel.listChoices.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val activity = LocalActivity.current
    var listSettingsFor by rememberSaveable { mutableStateOf<Long?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    var showChangelog by rememberSaveable { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    // En arrière-plan, l'appli peut être arrêtée : les suppressions en attente ont lieu tout de suite.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.commitPendingDeletions() }

    UndoBanners(message, snackbarHostState, viewModel)

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result.isNotEmpty() && result.values.all { it }
        val canAskAgain = activity != null &&
            result.keys.any { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
        viewModel.onPermissionResult(granted, canAskAgain)
    }

    val lists = state as? MainUiState.Lists
    if (showSettings) {
        when {
            showAbout && showChangelog -> {
                BackHandler { showChangelog = false }
                ChangelogScreen(onBack = { showChangelog = false })
            }
            showAbout -> {
                BackHandler { showAbout = false }
                AboutScreen(
                    onBack = { showAbout = false },
                    onChangelog = { showChangelog = true },
                    onOpenUrl = { url -> AgendulaIntents.openUrl(context, url) },
                )
            }
            else -> {
                BackHandler { showSettings = false }
                AppSettingsScreen(
                    choices = listChoices,
                    display = display,
                    agendula = AgendulaSummary(
                        problem = (state as? MainUiState.Welcome)?.problem,
                        accounts = listChoices.map { it.list.accountName }.filter(String::isNotBlank).distinct(),
                    ),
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
            onOpenAgendula = { AgendulaIntents.openAgendula(context, lists.build) },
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
                                AgendulaIntents.shareText(
                                    context,
                                    shareText(selected.list.name, selected.view.todo),
                                    shareTitle,
                                )
                            },
                            onClearChecked = { viewModel.clearChecked(selected.list.id) },
                            onListSettings = { listSettingsFor = selected.list.id },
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
                        WelcomeAction.InstallAgendula -> AgendulaIntents.openStorePage(context)
                        is WelcomeAction.RequestPermission ->
                            permissionLauncher.launch(action.build.permissions.toTypedArray())
                        WelcomeAction.OpenAppSettings -> AgendulaIntents.openAppSettings(context)
                        is WelcomeAction.OpenAgendula -> AgendulaIntents.openAgendula(context, action.build)
                        WelcomeAction.Retry -> viewModel.retry()
                    }
                },
                modifier = contentModifier,
            )
            is MainUiState.Lists -> ListsScreen(
                state = current,
                snackbarHostState = snackbarHostState,
                onSelectList = viewModel::selectList,
                onSetDone = viewModel::setDone,
                onAdd = viewModel::addTask,
                onRename = viewModel::rename,
                onDelete = viewModel::requestDelete,
                onMove = viewModel::requestMove,
                onReorder = viewModel::reorder,
                onSuggestion = viewModel::applySuggestion,
                modifier = contentModifier,
                display = display,
            )
        }
    }

    confirmation?.let {
        ConfirmationDialog(it, onConfirm = viewModel::confirm, onDismiss = viewModel::dismissConfirmation)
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
    ErrorKind.ExternalStorage -> R.string.message_external_storage
    ErrorKind.WritePermissionLost -> R.string.message_write_permission_lost
    ErrorKind.WriteFailed -> R.string.message_write_failed
}
