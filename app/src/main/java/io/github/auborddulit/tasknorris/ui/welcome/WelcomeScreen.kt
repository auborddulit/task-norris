package io.github.auborddulit.tasknorris.ui.welcome

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.domain.AgendulaBuild
import io.github.auborddulit.tasknorris.ui.main.WelcomeProblem
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.BoutonSecondaire
import io.github.auborddulit.tasknorris.domain.SyncMode
import io.github.auborddulit.kit.KitTheme

/** Ce que fait le bouton de l'écran d'accueil. */
sealed interface WelcomeAction {
    data object InstallAgendula : WelcomeAction
    data class RequestPermission(val build: AgendulaBuild) : WelcomeAction
    data object OpenAppSettings : WelcomeAction
    data class OpenAgendula(val build: AgendulaBuild) : WelcomeAction
    data object Retry : WelcomeAction

    /** Synchro intégrée : ouvre l'assistant « Ajouter un compte ». */
    data object AddAccount : WelcomeAction

    /** Synchro intégrée : ouvre les réglages, où se choisissent les listes synchronisées. */
    data object OpenSettings : WelcomeAction

    /** Change de mode depuis l'accueil, sans passer par les réglages. */
    data class SwitchMode(val mode: SyncMode) : WelcomeAction
}

/** Titre court de chaque problème, repris dans les réglages. */
@StringRes
fun WelcomeProblem.titleRes(): Int = when (this) {
    WelcomeProblem.NotInstalled -> R.string.welcome_not_installed_title
    is WelcomeProblem.TooOld -> R.string.welcome_too_old_title
    is WelcomeProblem.PermissionMissing -> R.string.welcome_permission_title
    is WelcomeProblem.NoLists -> R.string.welcome_no_lists_title
    is WelcomeProblem.ProviderError -> R.string.welcome_provider_error_title
    WelcomeProblem.NoAccount -> R.string.welcome_no_account_title
    WelcomeProblem.NoSyncedLists -> R.string.welcome_no_synced_lists_title
    WelcomeProblem.StorageError -> R.string.welcome_storage_error_title
}

/**
 * Écran d'accueil quand il n'y a aucune liste à montrer. En mode Agendula : il
 * manque, est trop ancien, n'a pas la permission ou ne partage aucune liste. En
 * synchro intégrée : aucun compte, ou aucune liste synchronisée. Un second
 * bouton, discret, propose l'autre mode.
 */
@Composable
fun WelcomeScreen(
    problem: WelcomeProblem,
    onAction: (WelcomeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(problem.titleRes())
    val body: String
    val button: String
    val action: WelcomeAction
    when (problem) {
        WelcomeProblem.NotInstalled -> {
            body = stringResource(R.string.welcome_not_installed_body)
            button = stringResource(R.string.welcome_not_installed_button)
            action = WelcomeAction.InstallAgendula
        }
        is WelcomeProblem.TooOld -> {
            body = stringResource(R.string.welcome_too_old_body, problem.installedVersion)
            button = stringResource(R.string.welcome_too_old_button)
            action = WelcomeAction.InstallAgendula
        }
        is WelcomeProblem.PermissionMissing -> {
            if (problem.permanentlyDenied) {
                body = stringResource(R.string.welcome_permission_denied_body)
                button = stringResource(R.string.welcome_permission_denied_button)
                action = WelcomeAction.OpenAppSettings
            } else {
                body = stringResource(R.string.welcome_permission_body)
                button = stringResource(R.string.welcome_permission_button)
                action = WelcomeAction.RequestPermission(problem.build)
            }
        }
        is WelcomeProblem.NoLists -> {
            body = stringResource(R.string.welcome_no_lists_body)
            button = stringResource(R.string.welcome_open_agendula_button)
            action = WelcomeAction.OpenAgendula(problem.build)
        }
        is WelcomeProblem.ProviderError -> {
            body = stringResource(R.string.welcome_provider_error_body)
            button = stringResource(R.string.welcome_retry_button)
            action = WelcomeAction.Retry
        }
        WelcomeProblem.NoAccount -> {
            body = stringResource(R.string.welcome_no_account_body)
            button = stringResource(R.string.settings_sync_add_account)
            action = WelcomeAction.AddAccount
        }
        WelcomeProblem.NoSyncedLists -> {
            body = stringResource(R.string.welcome_no_synced_lists_body)
            button = stringResource(R.string.welcome_open_sync_settings_button)
            action = WelcomeAction.OpenSettings
        }
        WelcomeProblem.StorageError -> {
            body = stringResource(R.string.welcome_storage_error_body)
            button = stringResource(R.string.welcome_retry_button)
            action = WelcomeAction.Retry
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_launcher_monochrome),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(120.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        // Pas de liste sur cet écran : le bouton principal pleine largeur du kit (guide de style § 6).
        BoutonPrincipal(button, onClick = { onAction(action) })
        // L'autre mode, à portée de main : on n'est pas obligé d'installer Agendula, ni de s'en passer.
        when {
            problem.isAgendulaProblem -> {
                Spacer(Modifier.height(12.dp))
                BoutonSecondaire(
                    stringResource(R.string.welcome_use_builtin_button),
                    onClick = { onAction(WelcomeAction.SwitchMode(SyncMode.BuiltIn)) },
                )
            }
            problem == WelcomeProblem.NoAccount -> {
                Spacer(Modifier.height(12.dp))
                BoutonSecondaire(
                    stringResource(R.string.mode_agendula),
                    onClick = { onAction(WelcomeAction.SwitchMode(SyncMode.Agendula)) },
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun WelcomeNotInstalledPreview() {
    KitTheme(accent = Accent.SARCELLE) {
        WelcomeScreen(WelcomeProblem.NotInstalled, onAction = {})
    }
}
