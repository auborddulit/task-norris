package io.github.auborddulit.tasknorris

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.auborddulit.tasknorris.domain.DisplayPreferences
import io.github.auborddulit.tasknorris.domain.ThemeMode
import io.github.auborddulit.tasknorris.ui.main.MainScreen
import io.github.auborddulit.tasknorris.ui.theme.TaskNorrisTheme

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
            val dark = when (prefs.theme) {
                ThemeMode.Auto -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            // Les icônes des barres système suivent le thème choisi, pas seulement celui du système.
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            TaskNorrisTheme(darkTheme = dark) {
                MainScreen()
            }
        }
    }
}
