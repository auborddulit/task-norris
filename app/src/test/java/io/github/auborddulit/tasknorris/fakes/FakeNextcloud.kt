package io.github.auborddulit.tasknorris.fakes

import io.github.auborddulit.kit.code.Chiffre
import io.github.auborddulit.kit.code.Rangement
import io.github.auborddulit.kit.nextcloud.Http
import io.github.auborddulit.kit.nextcloud.Reponse
import io.github.auborddulit.kit.nextcloud.Requete
import java.util.concurrent.CopyOnWriteArrayList

/** Un faux Nextcloud, en mémoire, pour la connexion par le navigateur. Rien ne sort de la machine. */
class FakeNextcloud(private val server: String = "https://cloud.exemple.fr", private val user: String = "chuck") : Http {

    /** Vrai une fois la connexion acceptée « dans le navigateur ». */
    @Volatile var approved = false

    /** Faux : cette adresse répond, mais ce n'est pas un Nextcloud. */
    @Volatile var isNextcloud = true

    /** Toutes les requêtes reçues : « MÉTHODE adresse ». */
    val requests = CopyOnWriteArrayList<String>()

    /** Nombre de mots de passe d'application rendus au serveur. */
    val revoked get() = requests.count { it.startsWith("DELETE") && it.endsWith("/core/apppassword") }

    override fun executer(requete: Requete): Reponse {
        requests += "${requete.methode} ${requete.url}"
        return when {
            !isNextcloud -> reponse(404, "")
            requete.url.endsWith("/index.php/login/v2") -> reponse(
                200,
                """{"poll":{"token":"jeton","endpoint":"$server/index.php/login/v2/poll"},"login":"$server/index.php/login/v2/flow/abc"}""",
            )
            requete.url.endsWith("/login/v2/poll") ->
                if (approved) {
                    reponse(200, """{"server":"$server","loginName":"$user","appPassword":"$APP_PASSWORD"}""")
                } else {
                    reponse(404, "[]")
                }
            "/cloud/capabilities" in requete.url -> reponse(200, """{"ocs":{"data":{"capabilities":{}}}}""")
            else -> reponse(200, "")
        }
    }

    private fun reponse(code: Int, corps: String) = Reponse(code, emptyMap(), corps)

    companion object {
        const val APP_PASSWORD = "mot-de-passe-d-application"
    }
}

/** Le rangement du coffre, en mémoire. */
class FakeRangement : Rangement {
    val values = HashMap<String, String>()

    override fun lire(cle: String): String? = values[cle]

    override fun ecrire(cle: String, valeur: String?) {
        if (valeur == null) values.remove(cle) else values[cle] = valeur
    }
}

/** Chiffrement de test, réversible : le vrai (Keystore Android) n'existe pas hors d'un téléphone. */
object FakeChiffre : Chiffre {
    override fun chiffrer(clair: String, nom: String): String = clair.reversed()

    override fun dechiffrer(chiffre: String, nom: String): String = chiffre.reversed()
}
