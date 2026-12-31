package io.github.auborddulit.tasknorris.fakes

import de.jeanlucmakiola.caldav.CalDavDiscovery
import de.jeanlucmakiola.caldav.RemoteCalendar
import io.github.auborddulit.tasknorris.data.sync.CalDavGateway
import okhttp3.HttpUrl

/**
 * Faux réseau pour l'ajout d'un compte et ses réglages : il répond ce que le test a
 * préparé et note tout ce qu'on lui a demandé. Rien ne sort de la machine.
 */
class FakeCalDavGateway : CalDavGateway {

    class Discovery(val target: String, val credentials: CalDavGateway.Credentials?)

    /** Ce que la recherche des listes répond. */
    var onDiscover: (Discovery) -> CalDavDiscovery.Outcome = {
        CalDavDiscovery.Outcome.NeedsAuthentication(emptyList())
    }
    val discoveries = mutableListOf<Discovery>()
    val revoked = mutableListOf<CalDavGateway.Credentials>()

    override suspend fun discover(target: String, credentials: CalDavGateway.Credentials?): CalDavDiscovery.Outcome {
        val discovery = Discovery(target, credentials)
        discoveries += discovery
        return onDiscover(discovery)
    }

    override suspend fun revokeAppPassword(credentials: CalDavGateway.Credentials): Boolean {
        revoked += credentials
        return true
    }

    override fun collection(url: HttpUrl, credentials: CalDavGateway.Credentials): RemoteCalendar =
        error("aucun de ces essais n'ouvre une liste")
}
