package io.github.auborddulit.tasknorris.ui.welcome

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
import io.github.auborddulit.tasknorris.ui.main.WelcomeProblem
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.KitTheme

/** Ce que fait le bouton de l'écran d'accueil. */
sealed interface WelcomeAction {
    data object Retry : WelcomeAction

    /** Ouvre l'assistant « Ajouter un compte ». */
    data object AddAccount : WelcomeAction

    /** Ouvre les réglages, où se choisissent les listes synchronisées. */
    data object OpenSettings : WelcomeAction
}

/** Écran d'accueil quand il n'y a aucune liste à montrer : aucun compte, aucune liste, ou base illisible. */
@Composable
fun WelcomeScreen(
    problem: WelcomeProblem,
    onAction: (WelcomeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title: Int
    val body: Int
    val button: Int
    val action: WelcomeAction
    when (problem) {
        WelcomeProblem.NoAccount -> {
            title = R.string.welcome_no_account_title
            body = R.string.welcome_no_account_body
            button = R.string.settings_sync_add_account
            action = WelcomeAction.AddAccount
        }
        WelcomeProblem.NoSyncedLists -> {
            title = R.string.welcome_no_synced_lists_title
            body = R.string.welcome_no_synced_lists_body
            button = R.string.welcome_open_sync_settings_button
            action = WelcomeAction.OpenSettings
        }
        WelcomeProblem.StorageError -> {
            title = R.string.welcome_storage_error_title
            body = R.string.welcome_storage_error_body
            button = R.string.welcome_retry_button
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
            text = stringResource(title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        // Pas de liste sur cet écran : le bouton principal pleine largeur du kit (guide de style § 6).
        BoutonPrincipal(stringResource(button), onClick = { onAction(action) })
    }
}

@Preview(showBackground = true)
@Composable
private fun WelcomeNoAccountPreview() {
    KitTheme(accent = Accent.SARCELLE) {
        WelcomeScreen(WelcomeProblem.NoAccount, onAction = {})
    }
}
