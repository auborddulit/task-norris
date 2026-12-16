package io.github.auborddulit.tasknorris.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import io.github.auborddulit.tasknorris.R

/**
 * Menu ⋮ de la barre du haut. Les actions de liste portent sur l'onglet ouvert ;
 * sans liste (écran d'accueil), restent « Réglages » et « À propos ».
 */
@Composable
fun MainMenu(
    selected: ListTab?,
    onShare: () -> Unit,
    onClearChecked: () -> Unit,
    onListSettings: () -> Unit,
    onSettings: () -> Unit,
    onAbout: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    fun choose(action: () -> Unit) {
        expanded = false
        action()
    }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.menu_more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (selected != null) {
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
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_settings)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_settings), contentDescription = null) },
                onClick = { choose(onSettings) },
            )
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_about)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_info), contentDescription = null) },
                onClick = { choose(onAbout) },
            )
        }
    }
}
