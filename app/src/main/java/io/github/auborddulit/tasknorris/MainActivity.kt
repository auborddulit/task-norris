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
import androidx.lifecycle.lifecycleScope
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitTheme
import io.github.auborddulit.kit.ModeTheme
import io.github.auborddulit.tasknorris.domain.DisplayPreferences
import io.github.auborddulit.tasknorris.ui.main.MainScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Seule activité de l'appli. Elle hérite d'AppCompatActivity pour la langue
 * par appli sur Android 10 à 12. Son nom complet sert au composant Arcticons.
 */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val settings = (application as TaskNorrisApplication).settings
        // Une autre appli (widget d'agenda) demande d'ouvrir une liste : elle devient
        // l'onglet ouvert avant le premier dessin. Après une rotation, l'onglet choisi reste.
        val listId = intent.getLongExtra(EXTRA_LIST_ID, NO_LIST).takeIf { it != NO_LIST && savedInstanceState == null }
        val ready = MutableStateFlow(listId == null)
        if (listId != null) {
            lifecycleScope.launch {
                settings.setLastListId(listId)
                ready.value = true
            }
        }
        setContent {
            val isReady by ready.collectAsStateWithLifecycle()
            if (!isReady) return@setContent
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

    companion object {
        /** Numéro de la liste à ouvrir (colonne `list_id` du fournisseur de listes). */
        const val EXTRA_LIST_ID = "io.github.auborddulit.tasknorris.extra.LIST_ID"
        private const val NO_LIST = Long.MIN_VALUE
    }
}
