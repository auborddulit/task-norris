/*
 * Adapté d'Agendula (https://codeberg.org/jlmakiola/agendula), fichier
 * app/src/full/java/de/jeanlucmakiola/agendula/data/sync/CalDavGateway.kt.
 * Copyright (c) 2026 Jean-Luc Makiola. Licence MIT : texte dans NOTICE.md,
 * à la racine du dépôt.
 * SPDX-License-Identifier: MIT
 *
 * Changements pour Task Norris : le nom du paquet ; pas d'injection de
 * dépendances ; le « User-Agent » et la résolution DNS sont donnés à la
 * construction (les tests n'interrogent aucun DNS) ; ouverture d'une collection.
 */
package io.github.auborddulit.tasknorris.data.sync

import de.jeanlucmakiola.caldav.AppPassword
import de.jeanlucmakiola.caldav.CalDavDiscovery
import de.jeanlucmakiola.caldav.CalDavHttp
import de.jeanlucmakiola.caldav.CalendarCollection
import de.jeanlucmakiola.caldav.CalendarComponent
import de.jeanlucmakiola.caldav.DnsResolver
import de.jeanlucmakiola.caldav.NextcloudLoginFlow
import de.jeanlucmakiola.caldav.RemoteCalendar
import de.jeanlucmakiola.caldav.ServerTrust
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * The network side of the built-in sync, behind one interface.
 *
 * It exists so the sign-in state machine and the engine can be tested: which of
 * five discovery outcomes leads where, when a one-shot app password is spent,
 * and which host a credential is scoped to are exactly the sort of thing that
 * goes wrong quietly, and none of them should require a real server to exercise.
 */
interface CalDavGateway {

    /** Discovery against [target], optionally carrying credentials. */
    suspend fun discover(
        target: String,
        credentials: Credentials? = null,
        trust: ServerTrust = ServerTrust.DEFAULT,
    ): CalDavDiscovery.Outcome

    /** Starts Nextcloud Login Flow v2, or returns null if this is not a Nextcloud. */
    suspend fun startLoginFlow(
        server: HttpUrl,
        trust: ServerTrust = ServerTrust.DEFAULT,
    ): NextcloudLoginFlow.Flow?

    suspend fun pollLoginFlow(
        flow: NextcloudLoginFlow.Flow,
        trust: ServerTrust = ServerTrust.DEFAULT,
    ): NextcloudLoginFlow.PollResult

    /**
     * Hands an app password back to the server, best effort. Without it,
     * removing the account never revokes anything — the credential we minted
     * outlives the app in the user's device list.
     */
    suspend fun revokeAppPassword(
        credentials: Credentials,
        trust: ServerTrust = ServerTrust.DEFAULT,
    ): Boolean

    /**
     * The same, for a password the login flow just minted.
     *
     * ⚠️ Separate because [Credentials.origin] means something different here:
     * the *server root* the flow reported, not a principal URL. Sending it
     * through [revokeAppPassword] would derive the OCS root as though it were a
     * principal, and a subpath install's `https://host/nextcloud/` would collapse
     * to `https://host/`.
     */
    suspend fun revokeIssuedAppPassword(
        credentials: Credentials,
        trust: ServerTrust = ServerTrust.DEFAULT,
    ): Boolean

    /** Une collection de tâches, prête à être synchronisée avec ces identifiants. */
    fun collection(url: HttpUrl, credentials: Credentials, trust: ServerTrust): RemoteCalendar

    /** Credentials, and the origin whose registrable domain they are scoped to. */
    class Credentials(val username: String, val password: String, val origin: HttpUrl) {
        // Jamais de mot de passe dans un journal, même par accident.
        override fun toString(): String = "Credentials(username=$username, origin=${origin.host})"
    }
}

class OkHttpCalDavGateway(
    /**
     * Becomes the app password's **name** in Nextcloud's Settings → Security →
     * Devices & sessions. OkHttp's default would show `okhttp/4.12.0`, leaving
     * the user unable to tell what to revoke.
     */
    private val userAgent: String,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val dns: (isCancelled: () -> Boolean) -> DnsResolver = { SystemDnsResolver(it) },
) : CalDavGateway {

    override suspend fun discover(
        target: String,
        credentials: CalDavGateway.Credentials?,
        trust: ServerTrust,
    ): CalDavDiscovery.Outcome = withContext(io) {
        val client = credentials?.let {
            CalDavHttp.authenticated(userAgent, it.username, it.password, it.origin, trust)
        } ?: CalDavHttp.anonymous(userAgent, trust)
        val job = coroutineContext.job
        CalDavDiscovery(client, CalendarComponent.TASKS, dns { !job.isActive }, allowCleartext = trust.allowCleartext)
            .discover(target)
    }

    override suspend fun startLoginFlow(server: HttpUrl, trust: ServerTrust): NextcloudLoginFlow.Flow? =
        withContext(io) {
            NextcloudLoginFlow(CalDavHttp.anonymous(userAgent, trust), userAgent)
                .start(server, now())
                .getOrNull()
        }

    /**
     * ⚠️ The budget lives on the request. `execute()` parks on a socket read
     * that no cancellation can break, and the shared client's ceiling is sized
     * for a multiget, not for a two-second poll loop.
     */
    override suspend fun pollLoginFlow(
        flow: NextcloudLoginFlow.Flow,
        trust: ServerTrust,
    ): NextcloudLoginFlow.PollResult =
        withContext(io) {
            val client = CalDavHttp.anonymous(userAgent, trust).newBuilder()
                .callTimeout(POLL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build()
            NextcloudLoginFlow(client, userAgent).poll(flow, now())
        }

    override suspend fun revokeAppPassword(
        credentials: CalDavGateway.Credentials,
        trust: ServerTrust,
    ): Boolean = withContext(io) {
        AppPassword.revoke(client(credentials, trust), credentials.origin)
    }

    override suspend fun revokeIssuedAppPassword(
        credentials: CalDavGateway.Credentials,
        trust: ServerTrust,
    ): Boolean = withContext(io) {
        AppPassword.revokeAt(client(credentials, trust), credentials.origin)
    }

    override fun collection(url: HttpUrl, credentials: CalDavGateway.Credentials, trust: ServerTrust): RemoteCalendar =
        CalendarCollection(client(credentials, trust), url, CalendarComponent.TASKS)

    private fun client(credentials: CalDavGateway.Credentials, trust: ServerTrust) =
        CalDavHttp.authenticated(userAgent, credentials.username, credentials.password, credentials.origin, trust)

    private fun now() = System.currentTimeMillis() / 1000

    private companion object {
        /** One poll of a 2s loop. Long enough for a homelab, short enough to cancel. */
        const val POLL_TIMEOUT_SECONDS = 15L
    }
}
