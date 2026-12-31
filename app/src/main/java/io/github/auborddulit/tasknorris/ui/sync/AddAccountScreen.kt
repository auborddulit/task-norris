package io.github.auborddulit.tasknorris.ui.sync

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.caldav.CalDavDiscovery
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.BoutonSecondaire
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EtatConnexion
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.nextcloud.EcranConnexionNextcloud
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.data.sync.AccountConnection
import io.github.auborddulit.tasknorris.data.sync.AccountProblem
import io.github.auborddulit.tasknorris.data.sync.AccountStep

/**
 * Ajouter un compte, ou se reconnecter : l'écran de connexion du kit, puis le choix des listes.
 *
 * @param startAddress l'adresse déjà dans le champ : celle du compte pour une reconnexion.
 * @param onClose le compte est gardé, ou l'utilisateur a abandonné. Rien n'est effacé. Nul : l'écran
 *   est l'accueil d'une appli sans compte, il n'y a rien derrière.
 */
@Composable
fun AddAccountScreen(connection: AccountConnection, startAddress: String, onClose: (() -> Unit)?) {
    val step by connection.step.collectAsStateWithLifecycle()
    val etat by connection.pilote.etat.collectAsStateWithLifecycle()

    // Abandonner rend le mot de passe d'application au serveur. Pendant l'enregistrement, on attend la fin.
    val cancel = {
        if (step != AccountStep.Saving && step != AccountStep.Done) {
            connection.pilote.annuler()
            onClose?.invoke()
        }
    }
    BackHandler(enabled = onClose != null || AccountConnection.isActive(etat, step), onBack = cancel)

    val finished = step == AccountStep.Done && etat is EtatConnexion.Saisie
    LaunchedEffect(finished) {
        if (finished) {
            connection.acknowledge()
            onClose?.invoke()
        }
    }

    when (val current = step) {
        null -> Box(
            Modifier
                .fillMaxSize()
                .background(Kit.couleurs.fond)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            EcranConnexionNextcloud(
                pilote = connection.pilote,
                icone = painterResource(R.drawable.ic_trait),
                debutNom = stringResource(R.string.app_name_start),
                finNom = stringResource(R.string.app_name_end),
                phrase = stringResource(R.string.add_account_intro),
                appServeur = stringResource(R.string.add_account_server_app),
                signature = stringResource(R.string.signature),
                adresseDeDepart = startAddress,
                onFermer = onClose,
            )
        }
        AccountStep.ReadingLists -> Working(R.string.add_account_working_reading_lists, cancel)
        AccountStep.Saving, AccountStep.Done -> Working(R.string.add_account_working_saving, cancel)
        is AccountStep.ChooseLists -> ChooseLists(current, connection, cancel)
        is AccountStep.Problem -> Problem(current.reason, connection::retry, cancel)
    }
}

@Composable
private fun Working(@StringRes message: Int, onBack: () -> Unit) {
    SyncScaffold(title = stringResource(R.string.add_account_title), onBack = onBack) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 96.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator(color = Kit.couleurs.accent)
            Spacer(Modifier.height(20.dp))
            Text(stringResource(message), style = MaterialTheme.typography.bodyLarge, color = Kit.couleurs.texteSecondaire)
        }
    }
}

@Composable
private fun ChooseLists(step: AccountStep.ChooseLists, connection: AccountConnection, onBack: () -> Unit) {
    SyncScaffold(title = stringResource(R.string.add_account_title), onBack = onBack) {
        StepTitle(stringResource(R.string.add_account_lists_title))
        StepBody(stringResource(R.string.add_account_lists_body))
        Spacer(Modifier.height(16.dp))
        Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
            CollectionChoices(step.collections, step.selected, connection::toggle)
        }
        if (step.selected.isEmpty()) {
            Aide(stringResource(R.string.add_account_no_lists_selected), Modifier.padding(start = 4.dp, top = 12.dp))
        }
        Spacer(Modifier.height(24.dp))
        BoutonPrincipal(
            stringResource(R.string.add_account_save),
            onClick = connection::save,
            actif = step.selected.isNotEmpty(),
        )
    }
}

@Composable
private fun Problem(reason: AccountProblem, onRetry: () -> Unit, onCancel: () -> Unit) {
    SyncScaffold(title = stringResource(R.string.add_account_title), onBack = onCancel) {
        StepTitle(stringResource(R.string.add_account_problem_title))
        ErrorText(
            stringResource(
                when (reason) {
                    AccountProblem.NoLists -> R.string.add_account_error_no_usable_lists
                    AccountProblem.KeystoreRefused -> R.string.add_account_error_keystore
                    AccountProblem.NotSaved -> R.string.add_account_error_not_saved
                    is AccountProblem.Unreadable -> reason.cause.messageRes()
                },
            ),
        )
        Spacer(Modifier.height(24.dp))
        BoutonPrincipal(stringResource(R.string.welcome_retry_button), onClick = onRetry)
        Spacer(Modifier.height(12.dp))
        BoutonSecondaire(stringResource(R.string.cancel), onClick = onCancel)
    }
}

@StringRes
internal fun CalDavDiscovery.Outcome.Cause.messageRes(): Int = when (this) {
    CalDavDiscovery.Outcome.Cause.NOT_AN_ADDRESS,
    CalDavDiscovery.Outcome.Cause.NOT_A_DAV_SERVER,
    CalDavDiscovery.Outcome.Cause.NO_CALENDAR_SUPPORT,
    CalDavDiscovery.Outcome.Cause.INSECURE,
    -> R.string.add_account_error_no_calendar
    CalDavDiscovery.Outcome.Cause.UNREACHABLE -> R.string.add_account_error_unreachable
    CalDavDiscovery.Outcome.Cause.TLS -> R.string.account_status_certificate
    CalDavDiscovery.Outcome.Cause.NO_CALENDARS -> R.string.add_account_error_no_usable_lists
    CalDavDiscovery.Outcome.Cause.SERVER_ERROR -> R.string.add_account_error_server
}
