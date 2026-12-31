package io.github.auborddulit.tasknorris.data.sync

import android.content.Context
import de.jeanlucmakiola.caldav.CalDavDiscovery
import de.jeanlucmakiola.caldav.CollectionInfo
import io.github.auborddulit.kit.EtatConnexion
import io.github.auborddulit.kit.code.ChiffreAndroid
import io.github.auborddulit.kit.code.Rangement
import io.github.auborddulit.kit.code.RangementPrefs
import io.github.auborddulit.kit.nextcloud.Coffre
import io.github.auborddulit.kit.nextcloud.Http
import io.github.auborddulit.kit.nextcloud.Identifiants
import io.github.auborddulit.kit.nextcloud.PiloteConnexion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Où en est l'ajout du compte, une fois la connexion acceptée dans le navigateur. */
sealed interface AccountStep {
    data object ReadingLists : AccountStep

    data class ChooseLists(val collections: List<CollectionInfo>, val selected: Set<HttpUrl>) : AccountStep

    data object Saving : AccountStep

    /** Le compte n'est pas encore gardé : réessayer, ou abandonner. */
    data class Problem(val reason: AccountProblem) : AccountStep

    /** Le compte est gardé : l'écran peut se fermer. */
    data object Done : AccountStep
}

sealed interface AccountProblem {
    /** Connexion réussie, mais aucune liste de tâches sur ce compte. */
    data object NoLists : AccountProblem

    data object KeystoreRefused : AccountProblem
    data object NotSaved : AccountProblem

    /** Les listes n'ont pas pu être lues. */
    data class Unreadable(val cause: CalDavDiscovery.Outcome.Cause) : AccountProblem
}

/**
 * Ajouter un compte, ou se reconnecter.
 *
 * La connexion est celle du kit graphisme ([pilote]) : la page du Nextcloud s'ouvre dans le
 * navigateur, et le serveur remet à l'appli un mot de passe d'application. Ici, ce qui est propre à
 * Task Norris : une fois la connexion acceptée, lire les listes du compte, faire choisir celles à
 * synchroniser, puis garder le compte. Tant que ce n'est pas fini, le pilote attend ; abandonner
 * (`pilote.annuler()`) rend le mot de passe d'application au serveur.
 *
 * Un seul objet pour toute l'appli : tourner le téléphone ou fermer l'écran n'interrompt rien.
 */
class AccountConnection(
    private val accounts: SyncAccounts,
    private val gateway: CalDavGateway,
    coffre: Coffre,
    http: Http,
    scope: CoroutineScope,
    io: CoroutineDispatcher = Dispatchers.IO,
    pollMillis: Long = PiloteConnexion.PAUSE_SONDAGE,
) {
    // Avant [pilote] : une connexion commencée avant la fermeture de l'appli reprend dès sa création.
    private val _step = MutableStateFlow<AccountStep?>(null)

    @Volatile
    private var answer: CompletableDeferred<Set<HttpUrl>>? = null

    /** Nul : c'est l'écran de connexion du kit qui est à l'affiche. */
    val step: StateFlow<AccountStep?> = _step.asStateFlow()

    val pilote = PiloteConnexion(
        coffre = coffre,
        http = http,
        portee = scope,
        unSeulCompte = false,
        avantDeGarder = { ident, _ -> setUp(ident) },
        io = io,
        pauseSondage = pollMillis,
    )

    fun toggle(url: HttpUrl) = _step.update { step ->
        if (step !is AccountStep.ChooseLists) return@update step
        step.copy(selected = if (url in step.selected) step.selected - url else step.selected + url)
    }

    /** « Ajouter le compte », avec les listes cochées. */
    fun save() {
        val selected = (_step.value as? AccountStep.ChooseLists)?.selected.orEmpty()
        if (selected.isNotEmpty()) answer?.complete(selected)
    }

    fun retry() {
        if (_step.value is AccountStep.Problem) answer?.complete(emptySet())
    }

    /** L'écran s'est fermé après [AccountStep.Done]. */
    fun acknowledge() = _step.update { if (it == AccountStep.Done) null else it }

    private suspend fun setUp(ident: Identifiants) {
        var done = false
        try {
            while (true) {
                val problem = tryToSetUp(ident) ?: break
                ask(AccountStep.Problem(problem))
            }
            done = true
        } finally {
            answer = null
            _step.value = if (done) AccountStep.Done else null
        }
    }

    /** Montre [step] et attend la réponse de l'utilisateur. */
    private suspend fun ask(step: AccountStep): Set<HttpUrl> {
        val reply = CompletableDeferred<Set<HttpUrl>>()
        answer = reply
        _step.value = step
        return reply.await()
    }

    /** Nul : le compte est gardé. */
    private suspend fun tryToSetUp(ident: Identifiants): AccountProblem? {
        _step.value = AccountStep.ReadingLists
        val found = when (val outcome = discover(ident)) {
            is CalDavDiscovery.Outcome.Found -> outcome
            is CalDavDiscovery.Outcome.NotCalDav -> return AccountProblem.Unreadable(outcome.cause)
            is CalDavDiscovery.Outcome.Failed -> return AccountProblem.Unreadable(outcome.cause)
            is CalDavDiscovery.Outcome.UntrustedCertificate ->
                return AccountProblem.Unreadable(CalDavDiscovery.Outcome.Cause.TLS)
            is CalDavDiscovery.Outcome.NeedsAuthentication,
            CalDavDiscovery.Outcome.Unauthenticated,
            null,
            -> return AccountProblem.Unreadable(CalDavDiscovery.Outcome.Cause.SERVER_ERROR)
        }
        // Une reconnexion garde les listes du compte : rien à choisir.
        val selected = when {
            accounts.isKnown(ident.utilisateur, found) -> emptyList()
            found.collections.isEmpty() -> return AccountProblem.NoLists
            else -> {
                // Les listes modifiables sont cochées d'avance ; celles en lecture seule, non.
                val writable = found.collections.filterNot { it.readOnly }.map { it.url }.toSet()
                val chosen = ask(AccountStep.ChooseLists(found.collections, writable))
                found.collections.filter { it.url in chosen }
            }
        }
        _step.value = AccountStep.Saving
        // Sans interruption possible : un compte gardé ne doit pas voir son mot de passe rendu au serveur.
        return withContext(NonCancellable) {
            when (accounts.save(ident.utilisateur, ident.motDePasse, found, selected)) {
                is SyncAccounts.Outcome.Saved -> null
                SyncAccounts.Outcome.KeystoreRefused -> AccountProblem.KeystoreRefused
                SyncAccounts.Outcome.NotSaved -> AccountProblem.NotSaved
            }
        }
    }

    private suspend fun discover(ident: Identifiants): CalDavDiscovery.Outcome? {
        val server = "${ident.serveur}/".toHttpUrlOrNull() ?: return null
        return try {
            gateway.discover(
                target = server.toString(),
                credentials = CalDavGateway.Credentials(ident.utilisateur, ident.motDePasse, server),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        /** Faux seulement quand il n'y a ni connexion en cours, ni erreur à lire, ni compte à finir d'ajouter. */
        fun isActive(etat: EtatConnexion, step: AccountStep?): Boolean =
            step != null || etat !is EtatConnexion.Saisie || etat.erreur != null

        /** Le coffre du téléphone, qui ne garde que la connexion en cours. */
        fun coffre(context: Context) = Coffre(
            PendingLoginOnly(
                RangementPrefs(context.applicationContext.getSharedPreferences("connexion", Context.MODE_PRIVATE)),
            ),
            ChiffreAndroid("tasknorris.connexion"),
        )
    }
}

/**
 * Seule la connexion en cours passe par le coffre du kit : les comptes sont dans [SyncDatabase],
 * avec leurs listes, et leur mot de passe n'est pas écrit une seconde fois.
 */
internal class PendingLoginOnly(private val rangement: Rangement) : Rangement {
    override fun lire(cle: String): String? = if (cle == PENDING) rangement.lire(cle) else null

    override fun ecrire(cle: String, valeur: String?) {
        if (cle == PENDING) rangement.ecrire(cle, valeur)
    }

    private companion object {
        /** Le nom que le kit donne à la connexion en cours. */
        const val PENDING = "demande"
    }
}
