package io.github.auborddulit.tasknorris.ui.main

import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.ui.list.ListsScreen
import io.github.auborddulit.tasknorris.ui.welcome.AgendulaIntents
import io.github.auborddulit.tasknorris.ui.welcome.WelcomeAction
import io.github.auborddulit.tasknorris.ui.welcome.WelcomeScreen

/** Écran principal : la barre du haut (option A), puis l'accueil ou la liste. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainViewModel = viewModel(factory = MainViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val activity = LocalActivity.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    message?.let { current ->
        val text = stringResource(current.textRes())
        LaunchedEffect(current) {
            snackbarHostState.showSnackbar(text)
            viewModel.messageShown()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result.isNotEmpty() && result.values.all { it }
        val canAskAgain = activity != null &&
            result.keys.any { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
        viewModel.onPermissionResult(granted, canAskAgain)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) },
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
                modifier = contentModifier,
            )
        }
    }
}

private fun UserMessage.textRes(): Int = when (this) {
    UserMessage.ReadOnlyList -> R.string.message_read_only_list
    UserMessage.ExternalStorage -> R.string.message_external_storage
    UserMessage.WritePermissionLost -> R.string.message_write_permission_lost
    UserMessage.WriteFailed -> R.string.message_write_failed
}
