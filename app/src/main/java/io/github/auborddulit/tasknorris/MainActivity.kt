package io.github.auborddulit.tasknorris

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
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
        setContent {
            TaskNorrisTheme {
                MainScreen()
            }
        }
    }
}
