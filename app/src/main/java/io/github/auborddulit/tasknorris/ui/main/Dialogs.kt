package io.github.auborddulit.tasknorris.ui.main

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.auborddulit.tasknorris.R

/** Page du code source, ouverte dans le navigateur depuis « À propos ». */
const val SOURCE_URL = "https://github.com/auborddulit/task-norris"

/** Texte de la licence, ouvert dans le navigateur depuis « À propos ». */
const val LICENSE_URL = "$SOURCE_URL/blob/main/LICENSE"

/**
 * Question avant une écriture qui ne se défait pas d'un geste : déplacer une
 * tâche avec ses sous-tâches. Le bouton reprend le verbe (guide de style § 9).
 */
@Composable
fun ConfirmationDialog(confirmation: Confirmation, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    when (confirmation) {
        is Confirmation.MoveWithSubtasks -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.confirm_move_title, confirmation.task.title, confirmation.target.name)) },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.confirm_move_subtasks,
                        confirmation.subtaskCount,
                        confirmation.subtaskCount,
                    ),
                )
            },
            confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.confirm_move_button)) } },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
