package io.github.auborddulit.tasknorris.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import io.github.auborddulit.kit.KitIcones
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.domain.aisle.Aisle

/**
 * Feuille ouverte par un appui long : modifier le texte, changer de rayon (si la
 * liste est rangée par rayon, [aisle] étant le sien), déplacer vers une autre liste
 * (les autres listes en pastilles de couleur), supprimer.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ItemActionsSheet(
    task: Task,
    otherLists: List<TaskList>,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onMove: (TaskList) -> Unit,
    onDelete: () -> Unit,
    aisle: Aisle? = null,
    onAisle: (Aisle, tag: String) -> Unit = { _, _ -> },
) {
    var showAisles by rememberSaveable(task.id) { mutableStateOf(false) }
    var showTargets by rememberSaveable(task.id) { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            if (aisle != null) {
                Text(
                    text = stringResource(R.string.item_current_aisle, stringResource(aisle.label())),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SheetAction(R.drawable.ic_edit, R.string.item_edit, onClick = onEdit)
            if (aisle != null) {
                SheetAction(
                    R.drawable.ic_aisle,
                    R.string.item_aisle,
                    expanded = showAisles,
                    onClick = { showAisles = !showAisles },
                )
                if (showAisles) {
                    AisleChips(current = aisle, onAisle = onAisle)
                }
            }
            if (otherLists.isNotEmpty()) {
                SheetAction(R.drawable.ic_arrow_forward, R.string.item_move, onClick = { showTargets = !showTargets })
                if (showTargets) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = 72.dp, end = 16.dp, bottom = 8.dp),
                    ) {
                        otherLists.forEach { list ->
                            FilterChip(
                                selected = false,
                                onClick = { onMove(list) },
                                label = { Text(list.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = {
                                    Box(
                                        Modifier
                                            .size(10.dp)
                                            .background(displayColor(list), CircleShape),
                                    )
                                },
                            )
                        }
                    }
                }
            }
            SheetAction(
                R.drawable.ic_delete,
                R.string.item_delete,
                color = MaterialTheme.colorScheme.error,
                onClick = onDelete,
            )
        }
    }
}

/** Tous les rayons ; celui de l'élément est coché. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AisleChips(current: Aisle, onAisle: (Aisle, String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 72.dp, end = 16.dp, bottom = 8.dp),
    ) {
        Aisle.entries.forEach { aisle ->
            // Le nom écrit dans Nextcloud est celui qu'on voit, dans la langue de l'appli.
            val label = stringResource(aisle.label())
            FilterChip(
                selected = aisle == current,
                onClick = { onAisle(aisle, label) },
                label = { Text(label) },
                leadingIcon = if (aisle == current) {
                    { Icon(KitIcones.Fait, contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun SheetAction(
    icon: Int,
    label: Int,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    /** Pour une action qui se déplie : un chevron dit si elle l'est. */
    expanded: Boolean? = null,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(stringResource(label)) },
        leadingContent = { Icon(painterResource(icon), contentDescription = null) },
        trailingContent = expanded?.let { open ->
            { Icon(KitIcones.Chevron, contentDescription = null, modifier = Modifier.rotate(if (open) -90f else 90f)) }
        },
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            headlineColor = color,
            leadingIconColor = color,
        ),
        modifier = Modifier.clickable(onClick = onClick),
    )
}
