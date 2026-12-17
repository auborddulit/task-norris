/*
 * Adapté d'Agendula (https://codeberg.org/jlmakiola/agendula), fichiers
 * app/src/full/java/de/jeanlucmakiola/agendula/ui/accounts/add/AddAccountViewModel.kt
 * et AddAccountMessage.kt.
 * Copyright (c) 2026 Jean-Luc Makiola. Licence MIT : texte dans NOTICE.md,
 * à la racine du dépôt.
 * SPDX-License-Identifier: MIT
 *
 * Changements pour Task Norris : pas d'injection de dépendances ; l'état vit
 * dans le ViewModel seul (pas de reprise après un arrêt de l'appli par Android
 * pendant la connexion par navigateur) ; une reconnexion ne redemande pas les
 * listes à synchroniser.
 */
package io.github.auborddulit.tasknorris.ui.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.jeanlucmakiola.caldav.CalDavDiscovery
import de.jeanlucmakiola.caldav.CalDavProvider
import de.jeanlucmakiola.caldav.CollectionInfo
import de.jeanlucmakiola.caldav.NextcloudLoginFlow
import de.jeanlucmakiola.caldav.ServerCertificate
import de.jeanlucmakiola.caldav.ServerQuirk
import de.jeanlucmakiola.caldav.ServerTrust
import de.jeanlucmakiola.caldav.ServiceDiscovery
import io.github.auborddulit.tasknorris.TaskNorrisApplication
import io.github.auborddulit.tasknorris.data.sync.CalDavGateway
import io.github.auborddulit.tasknorris.data.sync.SyncAccounts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Le service choisi à la première étape : un fournisseur connu, ou « autre serveur CalDAV ». */
sealed interface ProviderChoice {
    val provider: CalDavProvider?

    data class Service(override val provider: CalDavProvider) : ProviderChoice

    data object OtherServer : ProviderChoice {
        override val provider: CalDavProvider? get() = null
    }
}

/** Ce que l'assistant dit à l'utilisateur ; l'écran en fait une phrase. */
sealed interface AddAccountMessage {
    sealed interface Progress : AddAccountMessage {
        data object Discovering : Progress
        data object SigningIn : Progress
        data object ReadingLists : Progress
        data object Saving : Progress
    }

    sealed interface Problem : AddAccountMessage

    data object GoogleUnsupported : Problem
    data object AlreadyExists : Problem
    data object NoUsableLists : Problem
    data object NotSaved : Problem
    data object KeystoreRefused : Problem
    data object CredentialsRejected : Problem
    data object BrowserApprovalExpired : Problem
    data object BrowserRateLimited : Problem
    data object BrowserMaintenance : Problem
    data object BrowserFailed : Problem
    data object BrowserUnavailable : Problem

    /** Le serveur garde des listes sur un autre domaine, où ce mot de passe n'est pas envoyé. */
    data class OutsideCredentialScope(val host: String) : Problem

    data class Quirk(val quirk: ServerQuirk) : Problem
}

/** Les étapes de l'assistant « Ajouter un compte ». */
sealed interface AddAccountStep {
    data class ChooseProvider(val choice: ProviderChoice? = null) : AddAccountStep

    /** Ce qu'il faut préparer chez le fournisseur avant de saisir quoi que ce soit (mot de passe d'appli). */
    data class PrepareAccess(val choice: ProviderChoice, val quirk: ServerQuirk) : AddAccountStep

    data class EnterAddress(
        val choice: ProviderChoice,
        val input: String = "",
        val error: CalDavDiscovery.Outcome.Cause? = null,
        /** L'adresse e-mail n'a pas suffi : on demande l'adresse du serveur. */
        val manualServer: Boolean = false,
    ) : AddAccountStep {
        val asksForEmail: Boolean get() = choice.provider?.hosted == true && !manualServer
    }

    data class Working(val message: AddAccountMessage.Progress) : AddAccountStep

    data class EnterCredentials(
        val username: String = "",
        val password: String = "",
        val error: AddAccountMessage? = null,
    ) : AddAccountStep

    /** La page de connexion mérite un regard avant d'y saisir un mot de passe. */
    data class ConfirmBrowser(
        val hostMismatch: NextcloudLoginFlow.HostMismatch? = null,
        val insecure: Boolean = false,
    ) : AddAccountStep

    /** Adresse en http : rien n'est envoyé avant un accord explicite. */
    data class ConfirmCleartext(val address: String) : AddAccountStep

    /** Certificat que le téléphone ne reconnaît pas (auto-signé) : à comparer avant de faire confiance. */
    data class TrustCertificate(val certificate: ServerCertificate) : AddAccountStep

    data class WaitingForBrowser(
        val hostMismatch: NextcloudLoginFlow.HostMismatch? = null,
        val error: AddAccountMessage? = null,
    ) : AddAccountStep

    data class ChooseLists(val collections: List<CollectionInfo>, val selected: Set<HttpUrl>) : AddAccountStep

    data class Summary(
        val title: String,
        val secondary: String?,
        val username: String,
        val lists: List<String>,
    ) : AddAccountStep

    data object Done : AddAccountStep
}

data class AddAccountUiState(
    val step: AddAccountStep = AddAccountStep.ChooseProvider(),
    val quirk: ServerQuirk? = null,
    /** Le serveur a annoncé une adresse que le téléphone ne joint pas : on le dit à la fin. */
    val originMismatch: NextcloudLoginFlow.HostMismatch? = null,
    val hasSetupStep: Boolean = false,
    /** Un problème sans suite possible à cette étape, affiché sous le champ d'adresse. */
    val fatal: AddAccountMessage? = null,
    /** Page à ouvrir dans le navigateur ; l'écran appelle [AddAccountViewModel.onBrowserLaunched] ensuite. */
    val openInBrowser: HttpUrl? = null,
    val reauthenticating: Boolean = false,
) {
    val totalSteps: Int get() = if (hasSetupStep) ADD_ACCOUNT_STEPS + 1 else ADD_ACCOUNT_STEPS

    /** Numéro de l'étape affichée, de 1 à [totalSteps] ; nul quand il n'y a rien à compter. */
    val stepNumber: Int?
        get() {
            val shift = if (hasSetupStep) 1 else 0
            return when (step) {
                is AddAccountStep.ChooseProvider -> 1
                is AddAccountStep.PrepareAccess -> 2
                is AddAccountStep.EnterAddress,
                is AddAccountStep.ConfirmCleartext,
                is AddAccountStep.TrustCertificate,
                -> 2 + shift
                is AddAccountStep.EnterCredentials,
                is AddAccountStep.ConfirmBrowser,
                is AddAccountStep.WaitingForBrowser,
                -> 3 + shift
                is AddAccountStep.ChooseLists -> 4 + shift
                is AddAccountStep.Working, is AddAccountStep.Summary, AddAccountStep.Done -> null
            }
        }
}

/** Fournisseur, adresse, connexion, listes. Une étape de plus quand le fournisseur demande une préparation. */
const val ADD_ACCOUNT_STEPS = 4

/**
 * L'assistant « Ajouter un compte » : toutes les façons de se connecter
 * qu'Agendula propose.
 *
 * - fournisseur connu (adresse e-mail, serveur trouvé seul) ou autre serveur CalDAV (adresse) ;
 * - connexion par le navigateur quand le serveur est un Nextcloud (mot de passe
 *   d'appli créé par le serveur, jamais saisi ici), sinon nom d'utilisateur et mot de passe ;
 * - adresse en http après un accord explicite ; certificat auto-signé après comparaison de l'empreinte.
 *
 * [appScope] : rendre au serveur un mot de passe d'appli devenu inutile doit
 * aller au bout même si l'écran est fermé.
 */
class AddAccountViewModel(
    private val accounts: SyncAccounts,
    private val gateway: CalDavGateway,
    private val appScope: CoroutineScope,
    private val pollIntervalMillis: Long = POLL_INTERVAL_MILLIS,
) : ViewModel() {

    private val mutableState = MutableStateFlow(AddAccountUiState())
    val state: StateFlow<AddAccountUiState> = mutableState.asStateFlow()

    private var current: AddAccountUiState
        get() = mutableState.value
        set(value) {
            mutableState.value = value
        }

    private fun updateState(transform: (AddAccountUiState) -> AddAccountUiState) {
        current = transform(current)
    }

    private var choice: ProviderChoice? = null

    /** Ce que le champ d'adresse contient ; [typedInput] : ce qui a été envoyé à la recherche. */
    private var addressInput = ""
    private var typedInput = ""

    /** La racine du serveur : le domaine auquel le mot de passe est réservé. */
    private var serverRoot: HttpUrl? = null
    private var username = ""
    private var appPassword = ""
    private var reauthAccountId: Long? = null
    private var suggestedUsername = ""

    /** L'adresse e-mail qui n'a mené à aucun serveur : on demande alors l'adresse du serveur. */
    private var fallbackEmail: String? = null
    private var found: CalDavDiscovery.Outcome.Found? = null
    private var pollJob: Job? = null
    private var work: Job? = null

    /** Une connexion par navigateur qui attend un accord avant d'ouvrir la page. */
    private var unconfirmedFlow: NextcloudLoginFlow.Flow? = null
    private var browserFlow: NextcloudLoginFlow.Flow? = null

    /** Ce que l'utilisateur a accepté pour ce serveur (http, certificat), et pour quelle adresse. */
    private var trust: ServerTrust = ServerTrust.DEFAULT
    private var trustAddress: String? = null

    /** Les certificats viennent du compte à reconnecter : un nouveau les remplace au lieu de s'y ajouter. */
    private var inheritedPins = false
    private var trustLoad: Job? = null

    private class TrustPrompt(val answer: CompletableDeferred<Unit>, val back: AddAccountStep)

    private var trustPrompt: TrustPrompt? = null
    private var hostsNeedingAuth: List<String> = emptyList()

    /** Le mot de passe d'appli que le serveur vient de créer, tant qu'aucun compte ne le garde. */
    private var minted: CalDavGateway.Credentials? = null

    // --- Étape 1 : le fournisseur ---

    fun onProviderChosen(picked: ProviderChoice) {
        if (picked != choice) addressInput = ""
        choice = picked
        clearFallback()
        val quirk = picked.provider?.let(ServerQuirk::forProvider)
        val setup = quirk?.hasSetupSteps == true
        updateState {
            it.copy(
                step = when {
                    // Google ne propose pas les tâches en CalDAV : on reste sur le choix.
                    quirk?.isFatal == true -> AddAccountStep.ChooseProvider(picked)
                    setup -> AddAccountStep.PrepareAccess(picked, quirk)
                    else -> addressStep(addressInput)
                },
                quirk = quirk,
                hasSetupStep = setup,
                fatal = null,
            )
        }
    }

    /** Reconnecte un compte arrêté : mêmes étapes, adresse et nom déjà remplis. */
    fun startReauthentication(accountId: Long) {
        onStartOver()
        reauthAccountId = accountId
        updateState { it.copy(step = AddAccountStep.Working(AddAccountMessage.Progress.Discovering), reauthenticating = true) }
        trustLoad = viewModelScope.launch {
            val account = runCatching { accounts.account(accountId) }.getOrNull()
            suggestedUsername = account?.username.orEmpty()
            val principal = account?.principalUrl?.toHttpUrlOrNull()
            val provider = principal?.let(CalDavProvider::forPrincipal)?.takeIf { it in CalDavProvider.selectable }
            onProviderChosen(provider?.let(ProviderChoice::Service) ?: ProviderChoice.OtherServer)
            addressInput = when {
                provider?.hosted == true -> account.username.takeIf { '@' in it }.orEmpty()
                principal != null -> serverAddressOf(principal)
                else -> ""
            }
            updateState { state ->
                val step = state.step
                state.copy(
                    step = if (step is AddAccountStep.EnterAddress) addressStep(addressInput) else step,
                    reauthenticating = true,
                )
            }
            // Ce que le compte acceptait déjà (http, certificat) reste accepté pour la même adresse.
            val stored = account?.let(SyncAccounts::trustOf) ?: ServerTrust.DEFAULT
            trust = stored
            trustAddress = addressInput
            inheritedPins = stored.pinnedCertificates.isNotEmpty()
        }
    }

    fun onSetupAcknowledged() {
        if (current.step !is AddAccountStep.PrepareAccess) return
        updateState { it.copy(step = addressStep(addressInput), fatal = null) }
    }

    // --- Étape 2 : l'adresse ---

    fun onAddressChanged(value: String) {
        val picked = choice ?: ProviderChoice.OtherServer
        choice = picked
        addressInput = value
        updateState { it.copy(step = addressStep(value), quirk = quirkFor(value), fatal = null) }
    }

    fun onUsernameChanged(value: String) = updateCredentials { it.copy(username = value) }

    fun onPasswordChanged(value: String) = updateCredentials { it.copy(password = value) }

    fun onAddressSubmitted() {
        val input = (current.step as? AddAccountStep.EnterAddress)?.input?.trim().orEmpty()
        if (input.isEmpty()) return
        discardMintedPassword()
        username = ""
        appPassword = ""
        found = null
        hostsNeedingAuth = emptyList()
        unconfirmedFlow = null
        updateState { it.copy(originMismatch = null) }
        typedInput = input
        addressInput = input
        val quirk = ServerQuirk.forInput(input)
        if (quirk?.isFatal == true) {
            updateState {
                it.copy(step = addressStep(input), fatal = AddAccountMessage.GoogleUnsupported, quirk = quirk)
            }
            return
        }
        serverRoot = ServiceDiscovery.serverRootFor(input)
        discoverAddress()
    }

    private fun discoverAddress() {
        working(AddAccountMessage.Progress.Discovering)
        launchWork {
            trustLoad?.join()
            // Un accord donné pour une adresse ne vaut pas pour une autre.
            if (typedInput != trustAddress) {
                trust = ServerTrust.DEFAULT
                inheritedPins = false
                trustAddress = typedInput
            }
            val outcome = discoverTrusting(addressStep(typedInput), AddAccountMessage.Progress.Discovering) {
                gateway.discover(typedInput, trust = trust)
            } ?: return@launchWork
            when (outcome) {
                is CalDavDiscovery.Outcome.Found -> onDiscovered(outcome)
                is CalDavDiscovery.Outcome.NeedsAuthentication -> {
                    hostsNeedingAuth = outcome.hosts
                    offerSignIn()
                }
                CalDavDiscovery.Outcome.Unauthenticated -> offerSignIn()
                is CalDavDiscovery.Outcome.NotCalDav -> backToAddressOrServer(outcome.cause)
                is CalDavDiscovery.Outcome.Failed -> if (needsCleartextConsent(outcome.cause)) {
                    updateState { it.copy(step = AddAccountStep.ConfirmCleartext(typedInput)) }
                } else {
                    backToAddressOrServer(outcome.cause)
                }
                is CalDavDiscovery.Outcome.UntrustedCertificate -> Unit
            }
        }
    }

    /** Une adresse saisie en http, pas encore acceptée. Une adresse sans « http:// » est essayée en https. */
    private fun needsCleartextConsent(cause: CalDavDiscovery.Outcome.Cause): Boolean =
        cause == CalDavDiscovery.Outcome.Cause.INSECURE && !trust.allowCleartext &&
            typedInput.toHttpUrlOrNull()?.isHttps == false

    fun onCleartextConfirmed() {
        if (current.step !is AddAccountStep.ConfirmCleartext) return
        trust = trust.copy(allowCleartext = true)
        trustAddress = typedInput
        discoverAddress()
    }

    fun onCertificateTrusted() {
        val step = current.step as? AddAccountStep.TrustCertificate ?: return
        val prompt = trustPrompt ?: return
        trustPrompt = null
        val fingerprint = step.certificate.fingerprint
        trust = if (inheritedPins) {
            trust.copy(pinnedCertificates = setOf(fingerprint.lowercase()))
        } else {
            trust.withCertificate(fingerprint)
        }
        inheritedPins = false
        prompt.answer.complete(Unit)
    }

    /**
     * Lance [discover] ; devant un certificat inconnu, montre l'écran de
     * confiance et recommence une fois le certificat accepté. Nul : l'utilisateur
     * a refusé ou est revenu en arrière.
     */
    private suspend fun discoverTrusting(
        back: AddAccountStep,
        progress: AddAccountMessage.Progress,
        discover: suspend () -> CalDavDiscovery.Outcome,
    ): CalDavDiscovery.Outcome? {
        while (true) {
            val outcome = discover()
            if (outcome !is CalDavDiscovery.Outcome.UntrustedCertificate) return outcome
            val prompt = TrustPrompt(CompletableDeferred(), back)
            trustPrompt = prompt
            updateState { it.copy(step = AddAccountStep.TrustCertificate(outcome.certificate), openInBrowser = null) }
            try {
                prompt.answer.await()
            } catch (_: CancellationException) {
                return null
            }
            working(progress)
        }
    }

    /** Une adresse e-mail qui ne mène à aucun serveur : on demande l'adresse du serveur, une fois. */
    private fun backToAddressOrServer(cause: CalDavDiscovery.Outcome.Cause) {
        val email = ServiceDiscovery.emailOf(typedInput)
        if (fallbackEmail != null || email == null || cause !in NO_SERVER_FOUND) {
            return backToAddress(cause)
        }
        fallbackEmail = email
        addressInput = ""
        updateState {
            it.copy(
                step = addressStep("", cause.takeIf { it == CalDavDiscovery.Outcome.Cause.UNREACHABLE }),
                quirk = quirkFor(""),
            )
        }
    }

    private fun clearFallback() {
        fallbackEmail = null
    }

    private fun prefilledUsername(): String = suggestedUsername.ifBlank {
        fallbackEmail?.let { ServiceDiscovery.emailOf(typedInput) ?: it }.orEmpty()
    }

    // --- Étape 3 : la connexion ---

    fun onCredentialsSubmitted() {
        val step = current.step as? AddAccountStep.EnterCredentials ?: return
        if (step.username.isBlank() || step.password.isEmpty()) return
        username = step.username.trim()
        appPassword = step.password
        discoverWithCredentials()
    }

    private fun discoverWithCredentials() {
        working(AddAccountMessage.Progress.SigningIn)
        launchWork {
            val root = serverRoot ?: return@launchWork backToAddress(CalDavDiscovery.Outcome.Cause.NOT_AN_ADDRESS)
            val credentials = CalDavGateway.Credentials(username, appPassword, root)
            val outcome = discoverTrusting(
                AddAccountStep.EnterCredentials(username = username),
                AddAccountMessage.Progress.SigningIn,
            ) { gateway.discover(typedInput, credentials, trust) } ?: return@launchWork
            when (outcome) {
                is CalDavDiscovery.Outcome.Found -> onDiscovered(outcome)
                is CalDavDiscovery.Outcome.NeedsAuthentication -> {
                    hostsNeedingAuth = outcome.hosts
                    credentialsRejected()
                }
                CalDavDiscovery.Outcome.Unauthenticated -> credentialsRejected()
                is CalDavDiscovery.Outcome.NotCalDav -> backToAddressOrServer(outcome.cause)
                is CalDavDiscovery.Outcome.Failed -> backToAddressOrServer(outcome.cause)
                is CalDavDiscovery.Outcome.UntrustedCertificate -> Unit
            }
        }
    }

    private fun credentialsRejected() = updateState {
        it.copy(
            step = AddAccountStep.EnterCredentials(
                username = username,
                password = "",
                error = quirkHint() ?: crossDomainHint() ?: AddAccountMessage.CredentialsRejected,
            ),
        )
    }

    /** Un Nextcloud se connecte par le navigateur ; tout autre serveur demande un nom et un mot de passe. */
    private suspend fun offerSignIn() {
        val root = serverRoot ?: return backToAddress(CalDavDiscovery.Outcome.Cause.NOT_AN_ADDRESS)
        val flow = gateway.startLoginFlow(root, trust)
        if (flow == null) {
            updateState {
                it.copy(step = AddAccountStep.EnterCredentials(username = prefilledUsername(), error = quirkHint()))
            }
            return
        }
        val insecure = !flow.loginUrl.isHttps
        if (flow.hostMismatch != null || insecure) {
            unconfirmedFlow = flow
            updateState {
                it.copy(step = AddAccountStep.ConfirmBrowser(hostMismatch = flow.hostMismatch, insecure = insecure))
            }
            return
        }
        launchBrowser(flow)
    }

    fun onBrowserConfirmed() {
        val flow = unconfirmedFlow ?: return
        unconfirmedFlow = null
        launchBrowser(flow)
    }

    private fun launchBrowser(flow: NextcloudLoginFlow.Flow) {
        browserFlow = flow
        updateState {
            it.copy(
                step = AddAccountStep.WaitingForBrowser(hostMismatch = flow.hostMismatch),
                openInBrowser = flow.loginUrl,
            )
        }
        startPolling(flow)
    }

    /** Demande au serveur, toutes les deux secondes, si la connexion a été approuvée dans le navigateur. */
    private fun startPolling(flow: NextcloudLoginFlow.Flow) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            repeat(MAX_POLL_ATTEMPTS) {
                delay(pollIntervalMillis)
                // La réponse « approuvé » ne se lit qu'une fois : elle ne doit pas se perdre en route.
                val result = withContext(NonCancellable) { runCatching { gateway.pollLoginFlow(flow, trust) }.getOrNull() }
                when (result) {
                    is NextcloudLoginFlow.PollResult.Approved -> {
                        withContext(NonCancellable) {
                            browserFlow = null
                            username = result.credentials.loginName
                            appPassword = result.credentials.appPassword
                            serverRoot = result.credentials.server
                            minted = CalDavGateway.Credentials(username, appPassword, result.credentials.server)
                        }
                        result.hostMismatch?.let { mismatch -> updateState { it.copy(originMismatch = mismatch) } }
                        discoverApproved(result.credentials.server)
                        return@launch
                    }
                    NextcloudLoginFlow.PollResult.Pending, null -> Unit
                    is NextcloudLoginFlow.PollResult.Expired -> {
                        browserFailed(AddAccountMessage.BrowserApprovalExpired)
                        return@launch
                    }
                    is NextcloudLoginFlow.PollResult.Failed -> {
                        browserFailed(
                            when (result.cause) {
                                NextcloudLoginFlow.PollResult.Cause.RATE_LIMITED -> AddAccountMessage.BrowserRateLimited
                                NextcloudLoginFlow.PollResult.Cause.MAINTENANCE -> AddAccountMessage.BrowserMaintenance
                                NextcloudLoginFlow.PollResult.Cause.SERVER_ERROR -> AddAccountMessage.BrowserFailed
                            },
                        )
                        return@launch
                    }
                }
            }
            browserFailed(AddAccountMessage.BrowserApprovalExpired)
        }
    }

    private suspend fun discoverApproved(server: HttpUrl) {
        working(AddAccountMessage.Progress.ReadingLists)
        val outcome = discoverTrusting(addressStep(typedInput), AddAccountMessage.Progress.ReadingLists) {
            gateway.discover(
                target = server.toString(),
                credentials = CalDavGateway.Credentials(username, appPassword, server),
                trust = trust,
            )
        } ?: return
        when (outcome) {
            is CalDavDiscovery.Outcome.Found -> onDiscovered(outcome)
            is CalDavDiscovery.Outcome.Failed -> backToAddress(outcome.cause)
            is CalDavDiscovery.Outcome.NotCalDav -> backToAddress(outcome.cause)
            is CalDavDiscovery.Outcome.NeedsAuthentication -> {
                hostsNeedingAuth = outcome.hosts
                val stranger = outsideCredentialScope(outcome.hosts)
                if (stranger != null) {
                    fatal(AddAccountMessage.OutsideCredentialScope(stranger))
                } else {
                    backToAddress(CalDavDiscovery.Outcome.Cause.SERVER_ERROR)
                }
            }
            CalDavDiscovery.Outcome.Unauthenticated -> backToAddress(CalDavDiscovery.Outcome.Cause.SERVER_ERROR)
            is CalDavDiscovery.Outcome.UntrustedCertificate -> Unit
        }
    }

    fun onBrowserRetry() {
        val error = (current.step as? AddAccountStep.WaitingForBrowser)?.error ?: return
        pollJob?.cancel()
        val flow = browserFlow
        if (flow != null && error != AddAccountMessage.BrowserApprovalExpired) {
            launchBrowser(flow)
        } else {
            working(AddAccountMessage.Progress.SigningIn)
            launchWork { offerSignIn() }
        }
    }

    /** « Utiliser un mot de passe » : on quitte le navigateur pour le nom et le mot de passe. */
    fun onBrowserCancelled() {
        discardMintedPassword()
        unconfirmedFlow = null
        browserFlow = null
        pollJob?.cancel()
        updateState {
            it.copy(
                step = AddAccountStep.EnterCredentials(username = prefilledUsername(), error = null),
                openInBrowser = null,
            )
        }
    }

    fun onBrowserLaunched() = updateState { it.copy(openInBrowser = null) }

    /** Aucun navigateur sur le téléphone pour ouvrir la page de connexion. */
    fun onBrowserUnavailable() {
        pollJob?.cancel()
        browserFailed(AddAccountMessage.BrowserUnavailable)
    }

    // --- Étape 4 : les listes ---

    fun onListToggled(url: HttpUrl) {
        val step = current.step as? AddAccountStep.ChooseLists ?: return
        val selected = if (url in step.selected) step.selected - url else step.selected + url
        updateState { it.copy(step = step.copy(selected = selected)) }
    }

    fun onSave() {
        val step = current.step as? AddAccountStep.ChooseLists ?: return
        val discovered = found ?: return
        save(discovered, step.collections.filter { it.url in step.selected }.toSet())
    }

    private fun save(discovered: CalDavDiscovery.Outcome.Found, chosen: Set<CollectionInfo>) {
        if (username.isBlank() || appPassword.isEmpty()) {
            updateState { it.copy(step = AddAccountStep.EnterCredentials()) }
            return
        }
        working(AddAccountMessage.Progress.Saving)
        viewModelScope.launch {
            val outcome = runCatching {
                accounts.create(
                    username = username,
                    password = appPassword,
                    found = discovered,
                    selected = chosen,
                    trust = trust,
                    reauthenticating = reauthAccountId,
                )
            }.getOrElse { SyncAccounts.Outcome.NotSaved }
            when (outcome) {
                is SyncAccounts.Outcome.Created -> {
                    // Le compte garde ce mot de passe : il n'est plus à rendre au serveur.
                    if (minted?.password == appPassword) minted = null else discardMintedPassword()
                    appPassword = ""
                    updateState {
                        it.copy(step = if (reauthAccountId != null) AddAccountStep.Done else summaryOf(discovered, chosen))
                    }
                }
                SyncAccounts.Outcome.AlreadyExists -> fatal(AddAccountMessage.AlreadyExists)
                SyncAccounts.Outcome.KeystoreRefused -> fatal(AddAccountMessage.KeystoreRefused)
                SyncAccounts.Outcome.NotSaved -> fatal(AddAccountMessage.NotSaved)
            }
        }
    }

    fun onSummaryDone() = updateState { it.copy(step = AddAccountStep.Done) }

    // --- Retour et abandon ---

    /** Retour à l'étape précédente. Faux : rien à défaire ici, l'écran se ferme. */
    fun onBackWithin(): Boolean = when (current.step) {
        is AddAccountStep.EnterAddress -> {
            val email = fallbackEmail
            if (email != null) {
                clearFallback()
                addressInput = email
                typedInput = email
                updateState { it.copy(step = addressStep(email), fatal = null, quirk = quirkFor(email)) }
                true
            } else if (current.reauthenticating) {
                false
            } else {
                updateState { it.copy(step = providerOrSetupStep(), fatal = null) }
                true
            }
        }
        is AddAccountStep.PrepareAccess -> {
            updateState { it.copy(step = AddAccountStep.ChooseProvider(choice), fatal = null) }
            true
        }
        is AddAccountStep.EnterCredentials, is AddAccountStep.ChooseLists -> {
            discardMintedPassword()
            username = ""
            appPassword = ""
            found = null
            hostsNeedingAuth = emptyList()
            updateState { it.copy(step = addressStep(typedInput), fatal = null, originMismatch = null) }
            true
        }
        is AddAccountStep.ConfirmBrowser -> {
            unconfirmedFlow = null
            updateState { it.copy(step = addressStep(typedInput), fatal = null) }
            true
        }
        is AddAccountStep.WaitingForBrowser -> {
            pollJob?.cancel()
            browserFlow = null
            updateState { it.copy(step = addressStep(typedInput), fatal = null, openInBrowser = null) }
            true
        }
        is AddAccountStep.ConfirmCleartext -> {
            updateState { it.copy(step = addressStep(typedInput), fatal = null) }
            true
        }
        is AddAccountStep.TrustCertificate -> {
            val prompt = trustPrompt
            trustPrompt = null
            prompt?.answer?.cancel()
            updateState { it.copy(step = prompt?.back ?: addressStep(typedInput), fatal = null) }
            true
        }
        is AddAccountStep.Working -> {
            work?.cancel()
            updateState { it.copy(step = addressStep(typedInput), fatal = null) }
            true
        }
        else -> false
    }

    private fun providerOrSetupStep(): AddAccountStep {
        val picked = choice ?: return AddAccountStep.ChooseProvider(null)
        val quirk = picked.provider?.let(ServerQuirk::forProvider)
        return if (quirk?.hasSetupSteps == true) {
            AddAccountStep.PrepareAccess(picked, quirk)
        } else {
            AddAccountStep.ChooseProvider(picked)
        }
    }

    /** Remet l'assistant à zéro : à chaque ouverture, et quand on le quitte en route. */
    fun onStartOver() {
        discardMintedPassword()
        unconfirmedFlow = null
        browserFlow = null
        choice = null
        pollJob?.cancel()
        pollJob = null
        work?.cancel()
        work = null
        found = null
        addressInput = ""
        typedInput = ""
        serverRoot = null
        username = ""
        appPassword = ""
        hostsNeedingAuth = emptyList()
        reauthAccountId = null
        suggestedUsername = ""
        fallbackEmail = null
        trustLoad?.cancel()
        trustLoad = null
        trust = ServerTrust.DEFAULT
        trustAddress = null
        inheritedPins = false
        trustPrompt?.answer?.cancel()
        trustPrompt = null
        current = AddAccountUiState()
    }

    override fun onCleared() {
        discardMintedPassword()
        pollJob?.cancel()
    }

    /**
     * Rend au serveur le mot de passe d'appli qu'il vient de créer et qu'aucun
     * compte ne garde : sans cela il resterait dans la liste des appareils du serveur.
     */
    private fun discardMintedPassword() {
        val credentials = minted ?: return
        minted = null
        val trust = trust
        appScope.launch { runCatching { gateway.revokeIssuedAppPassword(credentials, trust) } }
    }

    // --- Interne ---

    private fun launchWork(block: suspend () -> Unit) {
        work?.cancel()
        work = viewModelScope.launch { block() }
    }

    private fun onDiscovered(outcome: CalDavDiscovery.Outcome.Found) {
        found = outcome
        // Une reconnexion garde les listes du compte : rien à choisir.
        if (reauthAccountId != null) {
            save(outcome, emptySet())
            return
        }
        if (outcome.collections.isEmpty()) {
            fatal(AddAccountMessage.NoUsableLists)
            return
        }
        updateState {
            it.copy(
                step = AddAccountStep.ChooseLists(
                    collections = outcome.collections,
                    // Les listes modifiables sont cochées d'avance ; celles en lecture seule, non.
                    selected = outcome.collections.filterNot { c -> c.readOnly }.map { c -> c.url }.toSet(),
                ),
                openInBrowser = null,
            )
        }
    }

    private fun working(message: AddAccountMessage.Progress) =
        updateState { it.copy(step = AddAccountStep.Working(message), fatal = null) }

    private fun fatal(reason: AddAccountMessage) = updateState {
        it.copy(step = addressStep(typedInput), fatal = reason)
    }

    private fun backToAddress(cause: CalDavDiscovery.Outcome.Cause) = updateState {
        it.copy(step = addressStep(typedInput, cause))
    }

    private fun addressStep(input: String, error: CalDavDiscovery.Outcome.Cause? = null) =
        AddAccountStep.EnterAddress(
            choice = choice ?: ProviderChoice.OtherServer,
            input = input,
            error = error,
            manualServer = fallbackEmail != null,
        )

    private fun summaryOf(discovered: CalDavDiscovery.Outcome.Found, chosen: Set<CollectionInfo>): AddAccountStep.Summary {
        val provider = CalDavProvider.forPrincipal(discovered.principal)
        val host = discovered.principal.host.removePrefix("www.")
        val hosted = provider?.hosted == true
        return AddAccountStep.Summary(
            title = if (hosted) provider.label else host,
            secondary = if (hosted) host else provider?.label,
            username = username,
            lists = chosen.map(SyncAccounts::displayNameOf),
        )
    }

    private fun browserFailed(reason: AddAccountMessage) = updateState {
        val step = it.step as? AddAccountStep.WaitingForBrowser ?: AddAccountStep.WaitingForBrowser()
        it.copy(step = step.copy(error = reason), openInBrowser = null)
    }

    private fun updateCredentials(transform: (AddAccountStep.EnterCredentials) -> AddAccountStep.EnterCredentials) {
        val step = current.step as? AddAccountStep.EnterCredentials ?: return
        updateState { it.copy(step = transform(step)) }
    }

    private fun quirkFor(input: String): ServerQuirk? =
        choice?.provider?.let(ServerQuirk::forProvider) ?: ServerQuirk.forInput(input)

    private fun quirkHint(): AddAccountMessage? =
        when (val quirk = quirkFor(typedInput)) {
            ServerQuirk.FASTMAIL_APP_PASSWORD,
            ServerQuirk.ICLOUD_APP_SPECIFIC_PASSWORD,
            -> AddAccountMessage.Quirk(quirk)
            else -> null
        }

    private fun crossDomainHint(): AddAccountMessage? =
        outsideCredentialScope(hostsNeedingAuth)?.let { AddAccountMessage.OutsideCredentialScope(it) }

    /** Un hôte qui demande une connexion hors du domaine auquel le mot de passe est réservé. */
    private fun outsideCredentialScope(hosts: List<String>): String? {
        val root = serverRoot ?: return null
        val scope = root.topPrivateDomain() ?: root.host
        return hosts.firstOrNull { host ->
            val literal = if (':' in host) "[$host]" else host
            val candidate = "https://$literal".toHttpUrlOrNull() ?: return@firstOrNull false
            !(candidate.topPrivateDomain() ?: candidate.host).equals(scope, ignoreCase = true)
        }
    }

    companion object {
        const val POLL_INTERVAL_MILLIS = 2_000L

        /** 600 essais à 2 s : les 20 minutes que Nextcloud laisse pour approuver. */
        const val MAX_POLL_ATTEMPTS = 600

        /** Les causes après lesquelles une adresse e-mail laisse la place à l'adresse du serveur. */
        val NO_SERVER_FOUND = setOf(
            CalDavDiscovery.Outcome.Cause.NOT_A_DAV_SERVER,
            CalDavDiscovery.Outcome.Cause.NO_CALENDAR_SUPPORT,
            CalDavDiscovery.Outcome.Cause.UNREACHABLE,
            CalDavDiscovery.Outcome.Cause.TLS,
        )

        /** L'adresse du serveur telle qu'on la saisit, retrouvée depuis l'adresse technique du compte. */
        internal fun serverAddressOf(principal: HttpUrl): String {
            val url = principal.toString()
            val dav = url.indexOf("/remote.php/")
            return if (dav >= 0) url.substring(0, dav) else principal.resolve("/").toString().trimEnd('/')
        }

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as TaskNorrisApplication
                AddAccountViewModel(app.sync.accounts, app.sync.gateway, app.appScope)
            }
        }
    }
}
