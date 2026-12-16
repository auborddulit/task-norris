package io.github.auborddulit.tasknorris.ui.welcome

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.net.toUri
import io.github.auborddulit.tasknorris.domain.AgendulaBuild

/** Ouvre les autres applis depuis l'écran d'accueil. Aucune ne demande d'accès réseau à Task Norris. */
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

    private fun Context.startSafely(intent: Intent) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            // Rien pour ouvrir ce lien : le texte de l'écran reste la seule aide.
        }
    }
}
