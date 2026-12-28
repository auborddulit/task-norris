package io.github.auborddulit.tasknorris.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.LigneInterrupteur
import io.github.auborddulit.kit.Selecteur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.domain.CheckedMode
import io.github.auborddulit.tasknorris.ui.main.ListTab

/**
 * Réglages d'une liste : le mode des éléments cochés. La couleur et le nom se
 * changent sur le serveur. En-tête sur une ligne : flèche et nom de la liste.
 */
@Composable
fun ListSettingsScreen(
    tab: ListTab,
    onBack: () -> Unit,
    onModeSelected: (CheckedMode) -> Unit,
    onAisleSorting: (Boolean) -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Kit.couleurs.fond)
            .statusBarsPadding(),
    ) {
        EnTeteSecondaire(titre = tab.list.name, onRetour = onBack)
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            TitreSection(stringResource(R.string.list_settings_sorting_section))
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                LigneInterrupteur(
                    titre = stringResource(R.string.aisle_sorting),
                    coche = tab.aisles != null,
                    onChange = onAisleSorting,
                )
                Aide(
                    stringResource(R.string.aisle_sorting_help),
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                )
            }

            TitreSection(stringResource(R.string.list_settings_checked_section))
            Carte {
                Selecteur(
                    options = CheckedMode.entries.map { it to stringResource(it.shortLabel()) },
                    choisi = tab.checkedMode,
                    onChoix = onModeSelected,
                )
                Aide(stringResource(tab.checkedMode.description(byAisle = tab.aisles != null)))
            }

            TitreSection(stringResource(R.string.list_settings_color_section))
            Carte {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(20.dp)
                            .background(displayColor(tab.list), CircleShape),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        tab.list.name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Kit.couleurs.texte,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Aide(stringResource(R.string.list_settings_color_note))
            }
        }
    }
}

/** Nom court du mode, pour le sélecteur à cases. */
private fun CheckedMode.shortLabel(): Int = when (this) {
    CheckedMode.Hide -> R.string.checked_mode_hide
    CheckedMode.StrikeAtBottom -> R.string.checked_mode_strike
    CheckedMode.Delete -> R.string.checked_mode_delete
}

/** Ce que fait le mode, en gris sous le sélecteur. */
private fun CheckedMode.description(byAisle: Boolean): Int = when (this) {
    CheckedMode.Hide -> R.string.checked_mode_hide_description
    CheckedMode.StrikeAtBottom ->
        if (byAisle) R.string.checked_mode_strike_description_aisle else R.string.checked_mode_strike_description
    CheckedMode.Delete -> R.string.checked_mode_delete_description
}
