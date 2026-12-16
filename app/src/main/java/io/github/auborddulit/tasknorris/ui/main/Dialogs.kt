package io.github.auborddulit.tasknorris.ui.main

import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.auborddulit.tasknorris.R

/** Page du code source, ouverte dans le navigateur depuis « À propos ». */
const val SOURCE_URL = "https://github.com/auborddulit/task-norris"

/** Demande de confirmation avant une écriture qui touche plusieurs éléments. */
@Composable
fun ConfirmationDialog(confirmation: Confirmation, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val title: String
    val body: String
    val button: String
    when (confirmation) {
        is Confirmation.DeleteWithSubtasks -> {
            title = stringResource(R.string.confirm_delete_title, confirmation.task.title)
            body = pluralStringResource(
                R.plurals.confirm_delete_subtasks,
                confirmation.subtaskCount,
                confirmation.subtaskCount,
            )
            button = stringResource(R.string.confirm_delete_button)
        }
        is Confirmation.MoveWithSubtasks -> {
            title = stringResource(R.string.confirm_move_title, confirmation.task.title, confirmation.target.name)
            body = pluralStringResource(
                R.plurals.confirm_move_subtasks,
                confirmation.subtaskCount,
                confirmation.subtaskCount,
            )
            button = stringResource(R.string.confirm_move_button)
        }
        is Confirmation.ClearChecked -> {
            val count = confirmation.taskIds.size
            title = pluralStringResource(R.plurals.confirm_clear_title, count, count)
            val main = stringResource(R.string.confirm_clear_body, confirmation.list.name)
            body = if (confirmation.removesSubtasks) {
                main + "\n\n" + stringResource(R.string.confirm_clear_subtasks)
            } else {
                main
            }
            button = stringResource(R.string.confirm_clear_button)
        }
    }
    val destructive = confirmation !is Confirmation.MoveWithSubtasks
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = if (destructive) {
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.textButtonColors()
                },
            ) { Text(button) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** « À propos » : version, licence, lien vers le code source. */
@Composable
fun AboutDialog(onOpenSource: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val version = remember(context) {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.about_title)) },
        text = {
            Column {
                if (version != null) {
                    Text(
                        stringResource(R.string.about_version, version),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(Modifier.height(12.dp))
                }
                Text(stringResource(R.string.about_body))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        dismissButton = { TextButton(onClick = onOpenSource) { Text(stringResource(R.string.about_source)) } },
    )
}
