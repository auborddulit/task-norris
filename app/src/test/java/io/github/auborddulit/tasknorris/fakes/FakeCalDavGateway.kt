package io.github.auborddulit.tasknorris.fakes

import de.jeanlucmakiola.caldav.CalDavDiscovery
import de.jeanlucmakiola.caldav.NextcloudLoginFlow
import de.jeanlucmakiola.caldav.RemoteCalendar
import de.jeanlucmakiola.caldav.ServerTrust
import io.github.auborddulit.tasknorris.data.sync.CalDavGateway
import okhttp3.HttpUrl

/**
 * Faux réseau pour l'assistant de connexion : il répond ce que le test a
 * préparé et note tout ce qu'on lui a demandé. Rien ne sort de la machine.
 */
class FakeCalDavGateway : CalDavGateway {

    class Discovery(val target: String, val credentials: CalDavGateway.Credentials?, val trust: ServerTrust)

    /** Ce que la recherche répond, selon qu'elle porte des identifiants ou non. */
    var onDiscover: (Discovery) -> CalDavDiscovery.Outcome = {
        CalDavDiscovery.Outcome.NeedsAuthentication(emptyList())
    }
    val discoveries = mutableListOf<Discovery>()

    /** La connexion par navigateur que le serveur propose ; nul : ce n'est pas un Nextcloud. */
    var loginFlow: NextcloudLoginFlow.Flow? = null
    val loginFlowsStarted = mutableListOf<HttpUrl>()

    /** Les réponses successives à « est-ce approuvé ? » ; ensuite : « pas encore ». */
    val pollResults = ArrayDeque<NextcloudLoginFlow.PollResult>()
    var polls = 0

    val revokedIssued = mutableListOf<CalDavGateway.Credentials>()
    val revoked = mutableListOf<CalDavGateway.Credentials>()

    override suspend fun discover(
        target: String,
        credentials: CalDavGateway.Credentials?,
        trust: ServerTrust,
    ): CalDavDiscovery.Outcome {
        val discovery = Discovery(target, credentials, trust)
        discoveries += discovery
        return onDiscover(discovery)
    }

    override suspend fun startLoginFlow(server: HttpUrl, trust: ServerTrust): NextcloudLoginFlow.Flow? {
        loginFlowsStarted += server
        return loginFlow
    }

    override suspend fun pollLoginFlow(flow: NextcloudLoginFlow.Flow, trust: ServerTrust): NextcloudLoginFlow.PollResult {
        polls++
        return pollResults.removeFirstOrNull() ?: NextcloudLoginFlow.PollResult.Pending
    }

    override suspend fun revokeAppPassword(credentials: CalDavGateway.Credentials, trust: ServerTrust): Boolean {
        revoked += credentials
        return true
    }

    override suspend fun revokeIssuedAppPassword(credentials: CalDavGateway.Credentials, trust: ServerTrust): Boolean {
        revokedIssued += credentials
        return true
    }

    override fun collection(url: HttpUrl, credentials: CalDavGateway.Credentials, trust: ServerTrust): RemoteCalendar =
        error("l'assistant de connexion n'ouvre aucune liste")
}
