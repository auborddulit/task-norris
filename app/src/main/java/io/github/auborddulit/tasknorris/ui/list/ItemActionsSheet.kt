package io.github.auborddulit.tasknorris.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import io.github.auborddulit.kit.KitIcones
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.Panneau
import io.github.auborddulit.kit.Separateur

/**
 * Feuille ouverte par un appui long : modifier le texte, changer de rayon (si la
 * liste est rangée par rayon, [aisle] étant le sien), déplacer vers une autre liste
 * (les autres listes en pastilles de couleur), supprimer.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    // Chaque action referme d'abord le panneau.
    Panneau(
        titre = task.title,
        onFermer = onDismiss,
        sousTitre = aisle?.let { stringResource(R.string.item_current_aisle, stringResource(it.label())) },
    ) { close ->
        SheetAction(R.drawable.ic_edit, R.string.item_edit, onClick = { close(onEdit) })
        if (aisle != null) {
            Separateur()
            SheetAction(
                R.drawable.ic_aisle,
                R.string.item_aisle,
                expanded = showAisles,
                onClick = { showAisles = !showAisles },
            )
            if (showAisles) {
                AisleChips(current = aisle, onAisle = { chosen, tag -> close { onAisle(chosen, tag) } })
            }
        }
        if (otherLists.isNotEmpty()) {
            Separateur()
            SheetAction(
                R.drawable.ic_arrow_forward,
                R.string.item_move,
                expanded = showTargets,
                onClick = { showTargets = !showTargets },
            )
            if (showTargets) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(start = 56.dp, end = 16.dp, bottom = 8.dp),
                ) {
                    otherLists.forEach { list ->
                        FilterChip(
                            selected = false,
                            onClick = { close { onMove(list) } },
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
        Separateur()
        SheetAction(R.drawable.ic_delete, R.string.item_delete, color = Kit.couleurs.erreur, onClick = { close(onDelete) })
    }
}

/** Tous les rayons ; celui de l'élément est coché. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AisleChips(current: Aisle, onAisle: (Aisle, String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 56.dp, end = 16.dp, bottom = 8.dp),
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
    color: Color = Kit.couleurs.texte,
    /** Pour une action qui se déplie : un chevron dit si elle l'est. */
    expanded: Boolean? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyLarge,
            color = color,
            modifier = Modifier.weight(1f),
        )
        if (expanded != null) {
            Icon(
                if (expanded) KitIcones.Haut else KitIcones.Bas,
                contentDescription = null,
                tint = Kit.couleurs.texteSecondaire,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
