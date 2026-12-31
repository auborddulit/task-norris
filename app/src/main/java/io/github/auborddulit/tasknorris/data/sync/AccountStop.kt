package io.github.auborddulit.tasknorris.data.sync

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Pourquoi un compte ajouté avant la connexion du kit ne peut plus se synchroniser.
 * Rien n'est effacé : ses listes et ce qui attend d'être envoyé restent sur le téléphone.
 */
enum class AccountStop {
    /** Un service ou un serveur CalDAV qui n'est pas un Nextcloud : plus de connexion possible. */
    NOT_NEXTCLOUD,

    /** Une adresse en http:// : possible de nouveau si le serveur répond aussi en https://. */
    NOT_HTTPS,
    ;

    companion object {
        /** Tout Nextcloud range ses agendas sous « remote.php » ; nul : rien n'arrête ce compte. */
        fun of(account: AccountRecord): AccountStop? {
            val principal = account.principalUrl.toHttpUrlOrNull() ?: return null
            return when {
                "remote.php" !in principal.pathSegments -> NOT_NEXTCLOUD
                !principal.isHttps -> NOT_HTTPS
                else -> null
            }
        }
    }
}
