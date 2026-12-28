package io.github.auborddulit.tasknorris.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/** Ouvre les autres applis. Aucune ne demande d'accès réseau à Task Norris. */
object Intents {

    /** Ouvre une page web dans le navigateur ; Task Norris ne la charge pas lui-même. */
    fun openUrl(context: Context, url: String) {
        context.startSafely(Intent(Intent.ACTION_VIEW, url.toUri()))
    }

    /** Envoie un texte à une autre appli, par le sélecteur d'Android. */
    fun shareText(context: Context, text: String, chooserTitle: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        context.startSafely(Intent.createChooser(send, chooserTitle))
    }

    private fun Context.startSafely(intent: Intent) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            // Rien pour ouvrir ce lien : le texte de l'écran reste la seule aide.
        }
    }
}
