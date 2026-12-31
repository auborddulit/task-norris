package io.github.auborddulit.tasknorris.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent

/** Ouvre les autres applis. Aucune ne demande d'accès réseau à Task Norris. */
object Intents {

    /** Envoie un texte à une autre appli, par le sélecteur d'Android. */
    fun shareText(context: Context, text: String, chooserTitle: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        context.startSafely(Intent.createChooser(send, chooserTitle))
    }

    private fun Context.startSafely(intent: Intent) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            // Aucune appli pour recevoir ce texte.
        }
    }
}
