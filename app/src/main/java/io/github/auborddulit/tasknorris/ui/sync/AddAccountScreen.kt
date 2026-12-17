package io.github.auborddulit.tasknorris.ui.sync

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.jeanlucmakiola.caldav.CalDavDiscovery
import de.jeanlucmakiola.caldav.CalDavProvider
import de.jeanlucmakiola.caldav.ServerQuirk
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.BoutonSecondaire
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.tasknorris.R
import okhttp3.HttpUrl
import java.util.Date

/**
 * L'assistant « Ajouter un compte » : toutes les façons de se connecter
 * d'Agendula, avec les composants du kit. [reauthenticate] : le compte à
 * reconnecter, ou nul pour un nouveau compte.
 */
@Composable
fun AddAccountScreen(
    reauthenticate: Long?,
    onClose: () -> Unit,
    viewModel: AddAccountViewModel = viewModel(factory = AddAccountViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // L'assistant repart de zéro à chaque ouverture ; un retour d'un changement d'écran (rotation) ne le relance pas.
    var started by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!started) {
            started = true
            if (reauthenticate != null) viewModel.startReauthentication(reauthenticate) else viewModel.onStartOver()
        }
    }

    fun close() {
        viewModel.onStartOver()
        onClose()
    }

    val back = { if (!viewModel.onBackWithin()) close() }
    BackHandler(onBack = back)

    // La page de connexion s'ouvre dans le navigateur du téléphone, jamais dans l'appli.
    state.openInBrowser?.let { url ->
        LaunchedEffect(url) {
            if (openSignInPage(context, url)) viewModel.onBrowserLaunched() else viewModel.onBrowserUnavailable()
        }
    }
    if (state.step == AddAccountStep.Done) {
        LaunchedEffect(Unit) { close() }
    }

    val title = stringResource(if (state.reauthenticating) R.string.account_sign_in_again else R.string.add_account_title)
    SyncScaffold(title = title, onBack = back) {
        state.stepNumber?.let { number ->
            Text(
                stringResource(R.string.add_account_step_of, number, state.totalSteps),
                style = MaterialTheme.typography.labelMedium,
                color = Kit.couleurs.texteSecondaire,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        when (val step = state.step) {
            is AddAccountStep.ChooseProvider -> ProviderStep(step, state, viewModel::onProviderChosen)
            is AddAccountStep.PrepareAccess -> SetupStep(step, viewModel::onSetupAcknowledged)
            is AddAccountStep.EnterAddress -> AddressStep(step, state, viewModel)
            is AddAccountStep.Working -> WorkingStep(step.message.text())
            is AddAccountStep.EnterCredentials -> CredentialsStep(step, state, viewModel)
            is AddAccountStep.ConfirmBrowser -> ConfirmBrowserStep(step, viewModel)
            is AddAccountStep.ConfirmCleartext -> CleartextStep(viewModel::onCleartextConfirmed, back)
            is AddAccountStep.TrustCertificate -> CertificateStep(step, viewModel::onCertificateTrusted, back)
            is AddAccountStep.WaitingForBrowser -> BrowserStep(step, viewModel)
            is AddAccountStep.ChooseLists -> ListsStep(step, state, viewModel)
            is AddAccountStep.Summary -> SummaryStep(step, state, viewModel::onSummaryDone)
            AddAccountStep.Done -> Unit
        }
    }
}

/**
 * Ouvre la page de connexion dans le navigateur, en onglet personnalisé quand
 * il sait le faire (l'extra suffit : pas besoin de la bibliothèque androidx.browser).
 * Faux : aucun navigateur sur le téléphone.
 */
private fun openSignInPage(context: Context, url: HttpUrl): Boolean {
    val intent = Intent(Intent.ACTION_VIEW, url.toString().toUri())
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtras(Bundle().apply { putBinder(EXTRA_CUSTOM_TABS_SESSION, null) })
    return try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

private const val EXTRA_CUSTOM_TABS_SESSION = "android.support.customtabs.extra.SESSION"

// --- Étape 1 : le fournisseur ---

@Composable
private fun ProviderStep(step: AddAccountStep.ChooseProvider, state: AddAccountUiState, onChosen: (ProviderChoice) -> Unit) {
    StepTitle(stringResource(R.string.add_account_provider_title))
    StepBody(stringResource(R.string.add_account_provider_body))
    Spacer(Modifier.height(16.dp))
    val providers = CalDavProvider.selectable
    Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
        providers.forEachIndexed { index, provider ->
            val unsupported = ServerQuirk.forProvider(provider)?.isFatal == true
            LigneReglage(
                titre = provider.label,
                sousTitre = when {
                    unsupported -> stringResource(R.string.add_account_provider_unsupported)
                    !provider.hosted -> stringResource(R.string.add_account_provider_self_hosted)
                    else -> provider.primaryDomain
                },
                onClick = { onChosen(ProviderChoice.Service(provider)) },
                chevron = !unsupported,
                couleurTitre = if (unsupported) Kit.couleurs.texteAttenue else Kit.couleurs.texte,
            )
            if (index < providers.lastIndex) Separateur()
        }
    }
    // Google choisi : on reste ici, avec la raison.
    if (step.choice?.provider?.let(ServerQuirk::forProvider)?.isFatal == true && state.quirk?.isFatal == true) {
        ErrorText(stringResource(R.string.add_account_error_google_unsupported))
    }
    TitreSection(stringResource(R.string.add_account_provider_other_header))
    Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
        LigneReglage(
            titre = stringResource(R.string.add_account_provider_other),
            sousTitre = stringResource(R.string.add_account_provider_other_summary),
            onClick = { onChosen(ProviderChoice.OtherServer) },
        )
    }
}

// --- Étape 2 (certains fournisseurs) : ce qu'il faut préparer ---

@Composable
private fun SetupStep(step: AddAccountStep.PrepareAccess, onContinue: () -> Unit) {
    val fastmail = step.quirk == ServerQuirk.FASTMAIL_APP_PASSWORD
    StepTitle(
        stringResource(if (fastmail) R.string.add_account_setup_fastmail_title else R.string.add_account_setup_icloud_title),
    )
    StepBody(stringResource(R.string.add_account_setup_body))
    Spacer(Modifier.height(16.dp))
    val steps = stringArrayResource(
        if (fastmail) R.array.add_account_setup_fastmail_steps else R.array.add_account_setup_icloud_steps,
    )
    Carte {
        steps.forEachIndexed { index, text ->
            Row {
                Text(
                    "${index + 1}.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Kit.couleurs.accent,
                    modifier = Modifier.width(28.dp),
                )
                Text(text, style = MaterialTheme.typography.bodyLarge, color = Kit.couleurs.texte)
            }
        }
        Aide(
            stringResource(
                if (fastmail) R.string.add_account_setup_fastmail_footnote else R.string.add_account_setup_icloud_footnote,
            ),
        )
    }
    Spacer(Modifier.height(24.dp))
    BoutonPrincipal(stringResource(R.string.add_account_continue), onClick = onContinue)
}

// --- Étape : l'adresse ---

@Composable
private fun AddressStep(step: AddAccountStep.EnterAddress, state: AddAccountUiState, viewModel: AddAccountViewModel) {
    val email = step.asksForEmail
    StepTitle(stringResource(if (email) R.string.add_account_email_title else R.string.add_account_server_title))
    StepBody(
        stringResource(
            when {
                email -> R.string.add_account_email_body
                step.manualServer -> R.string.add_account_server_fallback_body
                else -> R.string.add_account_server_body
            },
        ),
    )
    Spacer(Modifier.height(16.dp))
    SyncTextField(
        value = step.input,
        onValueChange = viewModel::onAddressChanged,
        label = stringResource(if (email) R.string.add_account_email_label else R.string.add_account_server_label),
        placeholder = if (email) null else stringResource(R.string.add_account_server_hint),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = if (email) KeyboardType.Email else KeyboardType.Uri,
            imeAction = ImeAction.Go,
        ),
        keyboardActions = KeyboardActions(onGo = { viewModel.onAddressSubmitted() }),
    )
    val problem = state.fatal?.text() ?: step.error?.let { stringResource(it.messageRes()) }
    when {
        problem != null -> ErrorText(problem)
        state.quirk?.isFatal == true -> ErrorText(stringResource(R.string.add_account_error_google_unsupported))
    }
    Spacer(Modifier.height(24.dp))
    BoutonPrincipal(
        stringResource(R.string.add_account_continue),
        onClick = viewModel::onAddressSubmitted,
        actif = step.input.isNotBlank(),
    )
}

@Composable
private fun WorkingStep(message: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 96.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = Kit.couleurs.accent)
        Spacer(Modifier.height(20.dp))
        Text(message, style = MaterialTheme.typography.bodyLarge, color = Kit.couleurs.texteSecondaire)
    }
}

// --- Étape : la connexion ---

@Composable
private fun CredentialsStep(step: AddAccountStep.EnterCredentials, state: AddAccountUiState, viewModel: AddAccountViewModel) {
    var showPassword by remember { mutableStateOf(false) }
    StepTitle(stringResource(R.string.add_account_credentials_title))
    StepBody(stringResource(R.string.add_account_credentials_body))
    Spacer(Modifier.height(16.dp))
    SyncTextField(
        value = step.username,
        onValueChange = viewModel::onUsernameChanged,
        label = stringResource(R.string.add_account_username_label),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
        ),
    )
    Spacer(Modifier.height(12.dp))
    SyncTextField(
        value = step.password,
        onValueChange = viewModel::onPasswordChanged,
        label = stringResource(R.string.add_account_password_label),
        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Go,
        ),
        keyboardActions = KeyboardActions(onGo = { viewModel.onCredentialsSubmitted() }),
    )
    TextButton(onClick = { showPassword = !showPassword }) {
        Text(
            stringResource(if (showPassword) R.string.add_account_password_hide else R.string.add_account_password_show),
            color = Kit.couleurs.accent,
        )
    }
    step.error?.let { ErrorText(it.text(), Modifier.padding(bottom = 4.dp)) }
    state.originMismatch?.let { mismatch ->
        Aide(
            stringResource(R.string.add_account_origin_mismatch, mismatch.actual, mismatch.expected),
            Modifier.padding(start = 4.dp, top = 8.dp, end = 4.dp),
        )
    }
    Spacer(Modifier.height(16.dp))
    BoutonPrincipal(
        stringResource(R.string.add_account_sign_in),
        onClick = viewModel::onCredentialsSubmitted,
        actif = step.username.isNotBlank() && step.password.isNotEmpty(),
    )
}

@Composable
private fun ConfirmBrowserStep(step: AddAccountStep.ConfirmBrowser, viewModel: AddAccountViewModel) {
    StepTitle(stringResource(R.string.add_account_browser_confirm_title))
    StepBody(stringResource(R.string.add_account_browser_confirm_body))
    if (step.insecure) ErrorText(stringResource(R.string.add_account_browser_insecure))
    step.hostMismatch?.let { mismatch ->
        ErrorText(stringResource(R.string.add_account_browser_host_mismatch, mismatch.actual, mismatch.expected))
    }
    Spacer(Modifier.height(24.dp))
    BoutonPrincipal(stringResource(R.string.add_account_browser_open), onClick = viewModel::onBrowserConfirmed)
    Spacer(Modifier.height(12.dp))
    BoutonSecondaire(stringResource(R.string.add_account_browser_use_password), onClick = viewModel::onBrowserCancelled)
}

@Composable
private fun BrowserStep(step: AddAccountStep.WaitingForBrowser, viewModel: AddAccountViewModel) {
    val error = step.error
    if (error == null) {
        StepTitle(stringResource(R.string.add_account_browser_title))
        StepBody(stringResource(R.string.add_account_browser_body))
        step.hostMismatch?.let { mismatch ->
            Aide(
                stringResource(R.string.add_account_browser_host_mismatch, mismatch.actual, mismatch.expected),
                Modifier.padding(start = 4.dp, top = 12.dp, end = 4.dp),
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator(color = Kit.couleurs.accent)
        }
    } else {
        StepTitle(stringResource(R.string.add_account_browser_failed_title))
        ErrorText(error.text())
        Spacer(Modifier.height(24.dp))
        // Sans navigateur, réessayer ne mènerait nulle part : il reste le mot de passe.
        if (error != AddAccountMessage.BrowserUnavailable) {
            BoutonPrincipal(stringResource(R.string.welcome_retry_button), onClick = viewModel::onBrowserRetry)
            Spacer(Modifier.height(12.dp))
        }
    }
    BoutonSecondaire(stringResource(R.string.add_account_browser_use_password), onClick = viewModel::onBrowserCancelled)
}

// --- Adresse en http, certificat inconnu ---

@Composable
private fun CleartextStep(onConfirm: () -> Unit, onChangeAddress: () -> Unit) {
    StepTitle(stringResource(R.string.add_account_cleartext_title))
    ErrorText(stringResource(R.string.add_account_cleartext_body))
    StepBody(stringResource(R.string.add_account_cleartext_note))
    Spacer(Modifier.height(24.dp))
    // Le bouton principal est le choix sûr ; continuer sans chiffrement demande un geste voulu.
    BoutonPrincipal(stringResource(R.string.add_account_change_address), onClick = onChangeAddress)
    Spacer(Modifier.height(12.dp))
    BoutonSecondaire(stringResource(R.string.add_account_cleartext_connect), onClick = onConfirm)
}

@Composable
private fun CertificateStep(step: AddAccountStep.TrustCertificate, onTrust: () -> Unit, onDecline: () -> Unit) {
    val context = LocalContext.current
    val certificate = step.certificate
    StepTitle(stringResource(R.string.add_account_certificate_title))
    StepBody(stringResource(R.string.add_account_certificate_body))
    Spacer(Modifier.height(16.dp))
    Carte {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(R.string.add_account_certificate_fingerprint),
                style = MaterialTheme.typography.labelMedium,
                color = Kit.couleurs.texteSecondaire,
            )
            // Chasse fixe : l'empreinte se compare caractère par caractère.
            Text(
                certificate.displayFingerprint,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                color = Kit.couleurs.texte,
            )
        }
        LabelledValue(stringResource(R.string.add_account_certificate_subject), certificate.subject)
        LabelledValue(stringResource(R.string.add_account_certificate_issuer), certificate.issuer)
        LabelledValue(
            stringResource(R.string.add_account_certificate_expires),
            DateFormat.getLongDateFormat(context).format(Date(certificate.notAfterMillis)),
        )
    }
    Spacer(Modifier.height(24.dp))
    BoutonPrincipal(stringResource(R.string.add_account_certificate_decline), onClick = onDecline)
    Spacer(Modifier.height(12.dp))
    BoutonSecondaire(stringResource(R.string.add_account_certificate_trust), onClick = onTrust)
}

// --- Dernière étape : les listes, puis le résumé ---

@Composable
private fun ListsStep(step: AddAccountStep.ChooseLists, state: AddAccountUiState, viewModel: AddAccountViewModel) {
    StepTitle(stringResource(R.string.add_account_lists_title))
    StepBody(stringResource(R.string.add_account_lists_body))
    Spacer(Modifier.height(16.dp))
    Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
        CollectionChoices(step.collections, step.selected, viewModel::onListToggled)
    }
    state.originMismatch?.let { mismatch ->
        Aide(
            stringResource(R.string.add_account_origin_mismatch, mismatch.actual, mismatch.expected),
            Modifier.padding(start = 4.dp, top = 12.dp, end = 4.dp),
        )
    }
    if (step.selected.isEmpty()) {
        Aide(stringResource(R.string.add_account_no_lists_selected), Modifier.padding(start = 4.dp, top = 12.dp))
    }
    Spacer(Modifier.height(24.dp))
    BoutonPrincipal(
        stringResource(R.string.add_account_save),
        onClick = viewModel::onSave,
        actif = step.selected.isNotEmpty(),
    )
}

@Composable
private fun SummaryStep(step: AddAccountStep.Summary, state: AddAccountUiState, onDone: () -> Unit) {
    StepTitle(stringResource(R.string.add_account_summary_title))
    StepBody(stringResource(R.string.add_account_summary_body))
    Spacer(Modifier.height(16.dp))
    Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
        LigneReglage(titre = step.title, sousTitre = listOfNotNull(step.secondary, step.username).joinToString(" · "))
        Separateur()
        LigneReglage(
            titre = pluralStringResource(R.plurals.account_lists_count, step.lists.size, step.lists.size),
            sousTitre = step.lists.joinToString(", "),
        )
    }
    state.originMismatch?.let { mismatch ->
        Aide(
            stringResource(R.string.add_account_origin_mismatch, mismatch.actual, mismatch.expected),
            Modifier.padding(start = 4.dp, top = 12.dp, end = 4.dp),
        )
    }
    Spacer(Modifier.height(24.dp))
    BoutonPrincipal(stringResource(R.string.add_account_summary_done), onClick = onDone)
}

// --- Textes ---

@StringRes
internal fun CalDavDiscovery.Outcome.Cause.messageRes(): Int = when (this) {
    CalDavDiscovery.Outcome.Cause.NOT_AN_ADDRESS -> R.string.add_account_error_not_an_address
    CalDavDiscovery.Outcome.Cause.NOT_A_DAV_SERVER -> R.string.add_account_error_not_dav
    CalDavDiscovery.Outcome.Cause.NO_CALENDAR_SUPPORT -> R.string.add_account_error_no_calendar
    CalDavDiscovery.Outcome.Cause.UNREACHABLE -> R.string.add_account_error_unreachable
    CalDavDiscovery.Outcome.Cause.TLS -> R.string.add_account_error_tls
    CalDavDiscovery.Outcome.Cause.INSECURE -> R.string.add_account_error_insecure
    CalDavDiscovery.Outcome.Cause.NO_CALENDARS -> R.string.add_account_error_no_calendars
    CalDavDiscovery.Outcome.Cause.SERVER_ERROR -> R.string.add_account_error_server
}

@Composable
internal fun AddAccountMessage.text(): String = when (this) {
    AddAccountMessage.Progress.Discovering -> stringResource(R.string.add_account_working_discovering)
    AddAccountMessage.Progress.SigningIn -> stringResource(R.string.add_account_working_signing_in)
    AddAccountMessage.Progress.ReadingLists -> stringResource(R.string.add_account_working_reading_lists)
    AddAccountMessage.Progress.Saving -> stringResource(R.string.add_account_working_saving)
    AddAccountMessage.GoogleUnsupported -> stringResource(R.string.add_account_error_google_unsupported)
    AddAccountMessage.AlreadyExists -> stringResource(R.string.add_account_error_already_exists)
    AddAccountMessage.NoUsableLists -> stringResource(R.string.add_account_error_no_usable_lists)
    AddAccountMessage.NotSaved -> stringResource(R.string.add_account_error_not_saved)
    AddAccountMessage.KeystoreRefused -> stringResource(R.string.add_account_error_keystore)
    AddAccountMessage.CredentialsRejected -> stringResource(R.string.add_account_error_credentials_rejected)
    AddAccountMessage.BrowserApprovalExpired -> stringResource(R.string.add_account_browser_error_expired)
    AddAccountMessage.BrowserRateLimited -> stringResource(R.string.add_account_browser_error_rate_limited)
    AddAccountMessage.BrowserMaintenance -> stringResource(R.string.add_account_browser_error_maintenance)
    AddAccountMessage.BrowserFailed -> stringResource(R.string.add_account_browser_error_failed)
    AddAccountMessage.BrowserUnavailable -> stringResource(R.string.add_account_browser_error_unavailable)
    is AddAccountMessage.OutsideCredentialScope -> stringResource(R.string.add_account_error_cross_domain, host)
    is AddAccountMessage.Quirk -> when (quirk) {
        ServerQuirk.FASTMAIL_APP_PASSWORD -> stringResource(R.string.add_account_quirk_hint_fastmail)
        ServerQuirk.ICLOUD_APP_SPECIFIC_PASSWORD -> stringResource(R.string.add_account_quirk_hint_icloud)
        else -> ""
    }
}
