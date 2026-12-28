package io.github.auborddulit.tasknorris.fakes

import okhttp3.HttpUrl
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Un petit serveur CalDAV qui tourne sur la machine de test (adresse
 * `localhost`) : rien ne sort sur Internet.
 *
 * Il sait ce qu'un Nextcloud ou un Radicale sait pour des tâches : trouver le
 * compte et ses listes (PROPFIND), lister et lire les tâches (REPORT), les
 * écrire et les supprimer avec les conditions `If-Match` / `If-None-Match`, et
 * refuser un mauvais mot de passe. Il ne propose pas `sync-collection` : chaque
 * synchro compare la liste entière, le cas le plus simple et le plus répandu.
 */
class FakeCalDavServer(
    private val username: String = "chuck",
    var password: String = "s3cret-app-password",
) {
    class Resource(var body: String, var eTag: String)

    class Collection(val path: String, var name: String, val readOnly: Boolean = false) {
        val resources = LinkedHashMap<String, Resource>()
    }

    private var web = MockWebServer()
    private var port = 0
    private var eTagCounter = 0

    val collections = LinkedHashMap<String, Collection>()

    /** Toutes les requêtes reçues : « MÉTHODE chemin ». */
    val requests = CopyOnWriteArrayList<String>()

    /** Les en-têtes « User-Agent » reçus. */
    val userAgents = CopyOnWriteArrayList<String>()

    /** Exécuté une fois, au moment où l'appli télécharge des tâches : « pendant la synchro ». */
    var duringDownload: (() -> Unit)? = null

    val url: HttpUrl get() = web.url("/")

    fun start() {
        web.dispatcher = dispatcher
        web.start()
        port = web.port
    }

    fun shutdown() = runCatching { web.shutdown() }

    /** Coupe le serveur, comme un téléphone en mode avion : les requêtes échouent. */
    fun goOffline() {
        web.shutdown()
    }

    /** Le réseau revient : même adresse, même contenu. */
    fun comeBack() {
        web = MockWebServer()
        web.dispatcher = dispatcher
        web.start(port)
    }

    fun addCollection(slug: String, name: String, readOnly: Boolean = false): Collection =
        Collection("/calendars/$username/$slug/", name, readOnly).also { collections[it.path] = it }

    /** Dépose une tâche sur le serveur, comme le ferait un autre appareil. Renvoie son chemin. */
    fun put(collection: Collection, fileName: String, body: String): String {
        collection.resources[fileName] = Resource(body.replace("\n", "\r\n"), nextETag())
        return collection.path + fileName
    }

    fun remove(collection: Collection, fileName: String) {
        collection.resources.remove(fileName)
    }

    /** Le contenu d'une liste côté serveur : tous les corps iCalendar. */
    fun bodies(collection: Collection): List<String> = collection.resources.values.map { it.body }

    fun count(method: String): Int = requests.count { it.startsWith("$method ") }

    private fun nextETag() = "\"etag-${++eTagCounter}\""

    private val dispatcher = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse = synchronized(this@FakeCalDavServer) {
            val path = request.requestUrl?.encodedPath.orEmpty()
            requests += "${request.method} $path"
            request.getHeader("User-Agent")?.let { userAgents += it }

            if (request.method == "OPTIONS") {
                return MockResponse().setResponseCode(200).setHeader("DAV", "1, 3, calendar-access")
            }
            // Ce serveur n'est pas un Nextcloud : pas de connexion par navigateur.
            if (path.startsWith("/index.php") || path.startsWith("/ocs/")) return MockResponse().setResponseCode(404)
            if (!authorized(request)) {
                return MockResponse().setResponseCode(401).setHeader("WWW-Authenticate", "Basic realm=\"faux serveur\"")
            }
            val collection = collections.values.firstOrNull { path.startsWith(it.path) }
            val fileName = collection?.let { path.removePrefix(it.path) }.orEmpty()
            when (request.method) {
                "PROPFIND" -> propfind(path, collection, request.getHeader("Depth") ?: "0")
                "REPORT" -> if (collection == null) notFound() else report(collection, request.body.readUtf8())
                "PUT" -> if (collection == null) notFound() else put(collection, fileName, request)
                "DELETE" -> if (collection == null) notFound() else delete(collection, fileName, request)
                // Une réponse à HEAD n'a jamais de corps.
                "HEAD" -> collection?.resources?.get(fileName)?.let {
                    MockResponse().setResponseCode(200).setHeader("ETag", it.eTag)
                } ?: notFound()
                "GET" -> collection?.resources?.get(fileName)?.let {
                    MockResponse().setResponseCode(200).setHeader("ETag", it.eTag).setBody(it.body)
                } ?: notFound()
                else -> MockResponse().setResponseCode(405)
            }
        }
    }

    private fun authorized(request: RecordedRequest): Boolean {
        val expected = "Basic " + Base64.getEncoder().encodeToString("$username:$password".toByteArray())
        return request.getHeader("Authorization") == expected
    }

    private fun notFound() = MockResponse().setResponseCode(404)

    private fun multistatus(responses: String) = MockResponse()
        .setResponseCode(207)
        .setHeader("Content-Type", "application/xml; charset=utf-8")
        .setBody(
            """<?xml version="1.0" encoding="utf-8"?>
<multistatus xmlns="DAV:" xmlns:CAL="urn:ietf:params:xml:ns:caldav" xmlns:CS="http://calendarserver.org/ns/">
$responses
</multistatus>""",
        )

    private fun propfind(path: String, collection: Collection?, depth: String): MockResponse {
        val principal = "/principals/$username/"
        val home = "/calendars/$username/"
        return when {
            collection != null && path == collection.path -> multistatus(collectionResponse(collection))
            collection != null -> notFound()
            path == home -> multistatus(
                response(home, "<resourcetype><collection/></resourcetype>") +
                    if (depth == "0") "" else collections.values.joinToString("\n", transform = ::collectionResponse),
            )
            path == principal -> multistatus(
                response(
                    principal,
                    """<resourcetype><principal/></resourcetype>
                    <current-user-principal><href>$principal</href></current-user-principal>
                    <CAL:calendar-home-set><href>$home</href></CAL:calendar-home-set>""",
                ),
            )
            // La racine, « .well-known/caldav » et le reste : on indique où est le compte.
            else -> multistatus(
                response(path, "<current-user-principal><href>$principal</href></current-user-principal>"),
            )
        }
    }

    private fun response(href: String, props: String) = """
  <response>
    <href>$href</href>
    <propstat><prop>$props</prop><status>HTTP/1.1 200 OK</status></propstat>
  </response>"""

    private fun collectionResponse(collection: Collection): String {
        val privileges = if (collection.readOnly) {
            "<privilege><read/></privilege>"
        } else {
            "<privilege><read/></privilege><privilege><write/></privilege>" +
                "<privilege><write-content/></privilege><privilege><bind/></privilege><privilege><unbind/></privilege>"
        }
        return response(
            collection.path,
            """<resourcetype><collection/><CAL:calendar/></resourcetype>
            <displayname>${collection.name}</displayname>
            <CAL:supported-calendar-component-set><CAL:comp name="VTODO"/></CAL:supported-calendar-component-set>
            <current-user-privilege-set>$privileges</current-user-privilege-set>
            <CS:getctag>ctag-$eTagCounter</CS:getctag>""",
        )
    }

    private fun report(collection: Collection, body: String): MockResponse = when {
        "calendar-multiget" in body -> {
            duringDownload?.also { duringDownload = null }?.invoke()
            val asked = Regex("<(?:[A-Za-z]+:)?href[^>]*>([^<]+)</").findAll(body).map { it.groupValues[1].trim() }
            multistatus(
                asked.joinToString("\n") { href ->
                    val askedPath = href.substringAfter("://").let { if (it == href) href else "/" + it.substringAfter('/') }
                    val resource = collection.resources[askedPath.removePrefix(collection.path)]
                    if (resource == null) {
                        "<response><href>$askedPath</href><status>HTTP/1.1 404 Not Found</status></response>"
                    } else {
                        response(
                            askedPath,
                            "<getetag>${escape(resource.eTag)}</getetag>" +
                                "<CAL:calendar-data>${escape(resource.body)}</CAL:calendar-data>",
                        )
                    }
                },
            )
        }
        "calendar-query" in body -> multistatus(
            collection.resources.entries.joinToString("\n") { (name, resource) ->
                response(collection.path + name, "<getetag>${escape(resource.eTag)}</getetag>")
            },
        )
        // « sync-collection » et le reste : ce serveur ne les connaît pas.
        else -> MockResponse().setResponseCode(501)
    }

    private fun put(collection: Collection, fileName: String, request: RecordedRequest): MockResponse {
        if (collection.readOnly) return MockResponse().setResponseCode(403)
        val existing = collection.resources[fileName]
        val ifMatch = request.getHeader("If-Match")
        return when {
            request.getHeader("If-None-Match") == "*" && existing != null -> MockResponse().setResponseCode(412)
            ifMatch != null && existing?.eTag != ifMatch -> MockResponse().setResponseCode(412)
            else -> {
                val eTag = nextETag()
                collection.resources[fileName] = Resource(request.body.readUtf8(), eTag)
                MockResponse().setResponseCode(if (existing == null) 201 else 204).setHeader("ETag", eTag)
            }
        }
    }

    private fun delete(collection: Collection, fileName: String, request: RecordedRequest): MockResponse {
        if (collection.readOnly) return MockResponse().setResponseCode(403)
        val existing = collection.resources[fileName] ?: return notFound()
        val ifMatch = request.getHeader("If-Match")
        if (ifMatch != null && existing.eTag != ifMatch) return MockResponse().setResponseCode(412)
        collection.resources.remove(fileName)
        return MockResponse().setResponseCode(204)
    }

    private fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    companion object {
        /** Une tâche telle qu'un autre client l'aurait écrite, avec des propriétés que Task Norris ne gère pas. */
        fun todo(
            uid: String,
            summary: String,
            done: Boolean = false,
            parentUid: String? = null,
            extra: String = "",
        ): String = buildString {
            append("BEGIN:VCALENDAR\nVERSION:2.0\nPRODID:-//Autre client//FR\nBEGIN:VTODO\n")
            append("UID:$uid\nDTSTAMP:20261201T100000Z\nSUMMARY:$summary\n")
            if (done) append("STATUS:COMPLETED\nPERCENT-COMPLETE:100\nCOMPLETED:20261202T080000Z\n")
            if (parentUid != null) append("RELATED-TO:$parentUid\n")
            if (extra.isNotEmpty()) append(extra.trimEnd('\n')).append('\n')
            append("END:VTODO\nEND:VCALENDAR\n")
        }
    }
}
