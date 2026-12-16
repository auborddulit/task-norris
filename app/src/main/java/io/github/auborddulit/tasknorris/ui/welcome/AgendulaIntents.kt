package io.github.auborddulit.tasknorris.ui.welcome

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.net.toUri
import io.github.auborddulit.tasknorris.domain.AgendulaBuild

/** Ouvre les autres applis. Aucune ne demande d'accès réseau à Task Norris. */
object AgendulaIntents {

    /** Page d'Agendula sur F-Droid (ouverte dans F-Droid s'il est installé, sinon dans le navigateur). */
    private const val STORE_PAGE = "https://f-droid.org/packages/de.jeanlucmakiola.agendula/"

    fun openStorePage(context: Context) {
        context.startSafely(Intent(Intent.ACTION_VIEW, STORE_PAGE.toUri()))
    }

    fun openAppSettings(context: Context) {
        context.startSafely(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()),
        )
    }

    fun openAgendula(context: Context, build: AgendulaBuild) {
        context.packageManager.getLaunchIntentForPackage(build.packageName)?.let { context.startSafely(it) }
    }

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
