/*
 * Adapté d'Agendula (https://codeberg.org/jlmakiola/agendula), fichier
 * app/src/full/java/de/jeanlucmakiola/agendula/data/sync/CalDavGateway.kt.
 * Copyright (c) 2026 Jean-Luc Makiola. Licence MIT : texte dans NOTICE.md,
 * à la racine du dépôt.
 * SPDX-License-Identifier: MIT
 *
 * Changements pour Task Norris : le nom du paquet ; pas d'injection de
 * dépendances ; le « User-Agent » et la résolution DNS sont donnés à la
 * construction (les tests n'interrogent aucun DNS) ; ouverture d'une collection ;
 * la connexion par le navigateur est celle du kit graphisme (`kit-nextcloud`).
 */
package io.github.auborddulit.tasknorris.data.sync

import de.jeanlucmakiola.caldav.AppPassword
import de.jeanlucmakiola.caldav.CalDavDiscovery
import de.jeanlucmakiola.caldav.CalDavHttp
import de.jeanlucmakiola.caldav.CalendarCollection
import de.jeanlucmakiola.caldav.CalendarComponent
import de.jeanlucmakiola.caldav.DnsResolver
import de.jeanlucmakiola.caldav.RemoteCalendar
import de.jeanlucmakiola.caldav.ServerTrust
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import kotlin.coroutines.coroutineContext

/**
 * The network side of the built-in sync, behind one interface.
 *
 * It exists so the account set-up and the engine can be tested without a real server.
 */
interface CalDavGateway {

    /** Discovery against [target], optionally carrying credentials. */
    suspend fun discover(
        target: String,
        credentials: Credentials? = null,
    ): CalDavDiscovery.Outcome

    /**
     * Hands an app password back to the server, best effort. Without it,
     * removing the account never revokes anything — the credential we minted
     * outlives the app in the user's device list.
     */
    suspend fun revokeAppPassword(credentials: Credentials): Boolean

    /** Une collection de tâches, prête à être synchronisée avec ces identifiants. */
    fun collection(url: HttpUrl, credentials: Credentials): RemoteCalendar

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
    /**
     * https et les certificats que le téléphone reconnaît, y compris ceux installés à la main dans
     * ses réglages (kit graphisme, guide § 10). Remplacé seulement dans les essais (serveur local).
     */
    private val trust: ServerTrust = ServerTrust.DEFAULT,
    private val dns: (isCancelled: () -> Boolean) -> DnsResolver = { SystemDnsResolver(it) },
) : CalDavGateway {

    override suspend fun discover(
        target: String,
        credentials: CalDavGateway.Credentials?,
    ): CalDavDiscovery.Outcome = withContext(io) {
        val client = credentials?.let {
            CalDavHttp.authenticated(userAgent, it.username, it.password, it.origin, trust)
        } ?: CalDavHttp.anonymous(userAgent, trust)
        val job = coroutineContext.job
        CalDavDiscovery(client, CalendarComponent.TASKS, dns { !job.isActive }, allowCleartext = trust.allowCleartext)
            .discover(target)
    }

    override suspend fun revokeAppPassword(credentials: CalDavGateway.Credentials): Boolean = withContext(io) {
        AppPassword.revoke(client(credentials), credentials.origin)
    }

    override fun collection(url: HttpUrl, credentials: CalDavGateway.Credentials): RemoteCalendar =
        CalendarCollection(client(credentials), url, CalendarComponent.TASKS)

    private fun client(credentials: CalDavGateway.Credentials) =
        CalDavHttp.authenticated(userAgent, credentials.username, credentials.password, credentials.origin, trust)
}
