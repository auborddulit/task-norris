package io.github.auborddulit.tasknorris.ui.list

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import io.github.auborddulit.tasknorris.domain.aisle.AisleSection
import io.github.auborddulit.tasknorris.ui.main.ListTab
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Le nom affiché d'un rayon. */
fun Aisle.label(): Int = when (this) {
    Aisle.PRODUCE -> R.string.aisle_produce
    Aisle.BAKERY -> R.string.aisle_bakery
    Aisle.MEAT_FISH -> R.string.aisle_meat_fish
    Aisle.DELI -> R.string.aisle_deli
    Aisle.DAIRY -> R.string.aisle_dairy
    Aisle.HOUSEHOLD -> R.string.aisle_household
    Aisle.HYGIENE -> R.string.aisle_hygiene
    Aisle.PETS -> R.string.aisle_pets
    Aisle.SAVOURY -> R.string.aisle_savoury
    Aisle.SWEET -> R.string.aisle_sweet
    Aisle.DRINKS -> R.string.aisle_drinks
    Aisle.FROZEN -> R.string.aisle_frozen
    Aisle.OTHER -> R.string.aisle_other
}

/**
 * Une liste rangée par rayon : une carte par rayon, les éléments par ordre
 * alphabétique et sans poignée. La poignée de l'en-tête déplace la carte ;
 * pendant le glisser, les cartes se replient sur leur en-tête.
 */
@Composable
internal fun AislePage(
    tab: ListTab,
    sections: List<AisleSection>,
    listColor: Color,
    editingTaskId: Long?,
    callbacks: ItemCallbacks,
    modifier: Modifier,
    rowHeight: Dp,
) {
    val editable = !tab.readOnly
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()

    // Pendant un glisser, l'ordre affiché est local ; il est enregistré au lâcher.
    var localOrder by remember(tab.list.id) { mutableStateOf<List<Aisle>?>(null) }
    var dragged by remember(tab.list.id) { mutableStateOf<Aisle?>(null) }
    val saved = sections.map { it.aisle }
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val current = localOrder ?: saved
        val fromIndex = current.indexOfFirst { it.name == from.key }
        val toIndex = current.indexOfFirst { it.name == to.key }
        // « Autres » reste en dernier.
        if (fromIndex >= 0 && toIndex >= 0 && current[toIndex] != Aisle.OTHER) {
            localOrder = current.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
        }
    }
    LaunchedEffect(saved) {
        if (dragged == null) localOrder = null
    }
    val byAisle = sections.associateBy { it.aisle }
    // Si un rayon est apparu ou a disparu depuis, l'ordre local ne vaut plus.
    val shown = localOrder?.takeIf { it.toSet() == saved.toSet() }?.mapNotNull(byAisle::get) ?: sections

    fun save(order: List<Aisle>) = callbacks.onReorderAisles(tab.list.id, order)

    /** Pour TalkBack : monter ou descendre un rayon d'un cran. */
    fun moveBy(aisle: Aisle, delta: Int) {
        val order = shown.map { it.aisle }.toMutableList()
        val index = order.indexOf(aisle)
        order.add(index + delta, order.removeAt(index))
        localOrder = order
        save(order)
    }

    val movable = shown.count { it.aisle != Aisle.OTHER }
    LazyColumn(modifier, state = listState, contentPadding = PaddingValues(vertical = 4.dp)) {
        if (shown.isEmpty()) {
            item(key = "empty") { EmptyList(Modifier.fillParentMaxSize()) }
        }
        itemsIndexed(shown, key = { _, section -> section.aisle.name }) { index, section ->
            val aisle = section.aisle
            val canMove = aisle != Aisle.OTHER
            ReorderableItem(reorderState, key = aisle.name, enabled = canMove) { isDragging ->
                val elevation by animateDpAsState(if (isDragging) 6.dp else 0.dp, label = "élévation")
                Surface(
                    color = Kit.couleurs.carte,
                    contentColor = Kit.couleurs.texte,
                    shape = RoundedCornerShape(16.dp),
                    border = if (isDragging) BorderStroke(1.dp, Kit.couleurs.accent) else null,
                    shadowElevation = elevation,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Column {
                        AisleHeader(
                            section = section,
                            moveUp = if (canMove && index > 0) ({ moveBy(aisle, -1) }) else null,
                            moveDown = if (canMove && index < movable - 1) ({ moveBy(aisle, 1) }) else null,
                            handle = if (canMove) {
                                {
                                    DragHandle(
                                        Modifier.draggableHandle(
                                            onDragStarted = {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                localOrder = saved
                                                dragged = aisle
                                            },
                                            onDragStopped = {
                                                dragged = null
                                                localOrder?.let(::save)
                                            },
                                        ),
                                        label = R.string.aisle_drag_handle,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                        if (dragged == null) {
                            (section.todo + section.done).forEach { task ->
                                key(task.id) {
                                    TaskRow(
                                        task = task,
                                        listColor = listColor,
                                        editable = editable,
                                        editing = task.id == editingTaskId,
                                        height = rowHeight,
                                        callbacks = callbacks,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        footerNotes(tab)
    }
}

/** Le nom du rayon, son nombre d'éléments à faire et sa poignée. */
@Composable
private fun AisleHeader(
    section: AisleSection,
    moveUp: (() -> Unit)?,
    moveDown: (() -> Unit)?,
    handle: (@Composable () -> Unit)?,
) {
    val upLabel = stringResource(R.string.aisle_move_up)
    val downLabel = stringResource(R.string.aisle_move_down)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) {
                    heading()
                    customActions = listOfNotNull(
                        moveUp?.let { CustomAccessibilityAction(upLabel) { it(); true } },
                        moveDown?.let { CustomAccessibilityAction(downLabel) { it(); true } },
                    )
                },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(section.aisle.label()),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                "· ${section.todo.size}",
                style = MaterialTheme.typography.labelMedium,
                color = Kit.couleurs.texteSecondaire,
            )
        }
        handle?.invoke()
    }
}
