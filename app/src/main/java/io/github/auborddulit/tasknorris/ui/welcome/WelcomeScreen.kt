package io.github.auborddulit.tasknorris.ui.welcome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.auborddulit.kit.EcranVide
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.ui.main.WelcomeProblem

/**
 * L'accueil quand un compte est là mais qu'il n'y a rien à montrer. Sans compte, c'est l'écran de
 * connexion qui s'affiche (voir MainScreen).
 */
@Composable
fun WelcomeScreen(problem: WelcomeProblem, onRetry: () -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    val unreadable = problem == WelcomeProblem.StorageError
    Box(modifier, contentAlignment = Alignment.Center) {
        EcranVide(
            icone = painterResource(R.drawable.ic_trait),
            titre = stringResource(
                if (unreadable) R.string.welcome_storage_error_title else R.string.welcome_no_synced_lists_title,
            ),
            texte = stringResource(
                if (unreadable) R.string.welcome_storage_error_body else R.string.welcome_no_synced_lists_body,
            ),
            action = stringResource(
                if (unreadable) R.string.welcome_retry_button else R.string.welcome_open_sync_settings_button,
            ),
            onAction = if (unreadable) onRetry else onSettings,
            modifier = Modifier.verticalScroll(rememberScrollState()),
        )
    }
}
