package io.github.auborddulit.tasknorris.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitIcones
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.kit.base.R as KitR

/**
 * Menu ⋮ de l'en-tête, placé avant la ⚙. Il ne contient que les actions sur la
 * liste ouverte (guide de style § 6) : Réglages et À propos passent par la ⚙.
 */
@Composable
fun MainMenu(
    selected: ListTab,
    onShare: () -> Unit,
    onClearChecked: () -> Unit,
    onListSettings: () -> Unit,
    /** « Synchroniser maintenant », en synchro intégrée seulement ; nul en mode Agendula. */
    onSyncNow: (() -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    fun choose(action: () -> Unit) {
        expanded = false
        action()
    }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                KitIcones.PlusDOptions,
                contentDescription = stringResource(KitR.string.kit_plus_d_options),
                tint = Kit.couleurs.texte,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_share)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_share), contentDescription = null) },
                enabled = selected.view.todo.isNotEmpty(),
                onClick = { choose(onShare) },
            )
            val doneCount = selected.view.doneCount
            DropdownMenuItem(
                text = {
                    Text(
                        if (doneCount > 0) {
                            stringResource(R.string.menu_clear_checked_count, doneCount)
                        } else {
                            stringResource(R.string.menu_clear_checked)
                        },
                    )
                },
                leadingIcon = { Icon(painterResource(R.drawable.ic_clear_all), contentDescription = null) },
                enabled = doneCount > 0 && !selected.readOnly,
                onClick = { choose(onClearChecked) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_list_settings)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_tune), contentDescription = null) },
                onClick = { choose(onListSettings) },
            )
            if (onSyncNow != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_sync_now)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_sync), contentDescription = null) },
                    onClick = { choose(onSyncNow) },
                )
            }
        }
    }
}
