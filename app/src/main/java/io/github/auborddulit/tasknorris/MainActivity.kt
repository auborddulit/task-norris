package io.github.auborddulit.tasknorris

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitTheme
import io.github.auborddulit.kit.ModeTheme
import io.github.auborddulit.tasknorris.domain.DisplayPreferences
import io.github.auborddulit.tasknorris.ui.main.MainScreen

/**
 * Seule activité de l'appli. Elle hérite d'AppCompatActivity pour la langue
 * par appli sur Android 10 à 12. Son nom complet sert au composant Arcticons.
 */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val settings = (application as TaskNorrisApplication).settings
        setContent {
            // Rien n'est dessiné avant la lecture des réglages : pas d'éclair du mauvais thème.
            val display: DisplayPreferences? by settings.display.collectAsStateWithLifecycle(initialValue = null)
            val prefs = display ?: return@setContent
            // Thème commun de toutes les apps (kit graphisme). « Système » pour l'accent prend
            // la couleur du fond d'écran, ou Sarcelle sur Android 10 et 11.
            KitTheme(mode = ModeTheme.depuisCle(prefs.theme), accent = Accent.depuisCle(prefs.accent)) {
                val dark = Kit.couleurs.sombre
                // Barres du téléphone transparentes ; leurs icônes suivent le thème choisi.
                DisposableEffect(dark) {
                    val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                    onDispose {}
                }
                MainScreen()
            }
        }
    }
}
