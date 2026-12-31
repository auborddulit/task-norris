package io.github.auborddulit.tasknorris.ui.list

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Surface
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.unit.Dp
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.domain.CheckedMode
import io.github.auborddulit.tasknorris.domain.ListView
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import io.github.auborddulit.tasknorris.ui.main.ListTab
import androidx.compose.ui.graphics.toArgb
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.KitTheme
import io.github.auborddulit.kit.couleurAccent
import io.github.auborddulit.kit.base.R as KitR
import kotlin.random.Random

/** Ce qu'on peut faire sur un élément depuis la liste. */
class ItemCallbacks(
    val onSetDone: (Task, Boolean) -> Unit,
    val onLongPress: (Task) -> Unit,
    val onRename: (Task, String) -> Unit,
    val onStopEditing: () -> Unit,
    /** Glisser-déposer terminé : les éléments à faire dans le nouvel ordre, et celui qu'on a déplacé. */
    val onReorder: (listId: Long, orderedIds: List<Long>, movedId: Long) -> Unit,
    /** Carte de rayon déplacée : les rayons affichés, dans leur nouvel ordre. */
    val onReorderAisles: (listId: Long, shown: List<Aisle>) -> Unit,
)

/**
 * Contenu d'un onglet : éléments à faire (avec poignée pour les réordonner),
 * section « Cochés · N », tâches récurrentes mises de côté.
 */
@Composable
fun ListPage(
    tab: ListTab,
    listColor: Color,
    editingTaskId: Long?,
    callbacks: ItemCallbacks,
    modifier: Modifier = Modifier,
    rowHeight: Dp = RowHeight.Comfortable,
) {
    if (tab.aisles != null) {
        AislePage(tab, tab.aisles, listColor, editingTaskId, callbacks, modifier, rowHeight)
        return
    }
    val view = tab.view
    // En lecture seule : ni case à cocher, ni appui long, ni poignée.
    val editable = !tab.readOnly
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()

    // Pendant un glisser, l'ordre affiché est local ; il est enregistré au lâcher.
    var localOrder by remember(tab.list.id) { mutableStateOf<List<Task>?>(null) }
    var draggedId by remember(tab.list.id) { mutableStateOf<Long?>(null) }
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val current = localOrder ?: view.todo
        val fromIndex = current.indexOfFirst { it.id == from.key }
        val toIndex = current.indexOfFirst { it.id == to.key }
        if (fromIndex >= 0 && toIndex >= 0) {
            localOrder = current.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
        }
    }
    // Une nouvelle version de la liste arrive de la base : elle remplace l'ordre local, sauf pendant un glisser.
    LaunchedEffect(view.todo) {
        if (draggedId == null) localOrder = null
    }
    val todo = localOrder ?: view.todo

    fun finishDrag() {
        val moved = draggedId ?: return
        draggedId = null
        callbacks.onReorder(tab.list.id, todo.map(Task::id), moved)
    }

    /** Pour TalkBack : monter ou descendre d'un cran, sans glisser. */
    fun moveBy(task: Task, delta: Int) {
        val index = todo.indexOfFirst { it.id == task.id }
        val target = index + delta
        if (index < 0 || target !in todo.indices) return
        val reordered = todo.toMutableList().apply { add(target, removeAt(index)) }
        localOrder = reordered
        callbacks.onReorder(tab.list.id, reordered.map(Task::id), task.id)
    }

    LazyColumn(modifier, state = listState) {
        if (view.isEmpty) {
            item(key = "empty") { EmptyList(Modifier.fillParentMaxSize()) }
        }
        itemsIndexed(todo, key = { _, task -> task.id }) { index, task ->
            ReorderableItem(reorderState, key = task.id, enabled = editable) { isDragging ->
                val elevation by animateDpAsState(if (isDragging) 6.dp else 0.dp, label = "élévation")
                Surface(shadowElevation = elevation, tonalElevation = elevation) {
                    TaskRow(
                        task = task,
                        listColor = listColor,
                        editable = editable,
                        editing = task.id == editingTaskId,
                        height = rowHeight,
                        callbacks = callbacks,
                        moveUp = if (editable && index > 0) ({ moveBy(task, -1) }) else null,
                        moveDown = if (editable && index < todo.lastIndex) ({ moveBy(task, 1) }) else null,
                        handle = if (editable) {
                            {
                                DragHandle(
                                    Modifier.draggableHandle(
                                        onDragStarted = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            localOrder = view.todo
                                            draggedId = task.id
                                        },
                                        onDragStopped = { finishDrag() },
                                    ),
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }
        if (view.shownDone.isNotEmpty()) {
            item(key = "done-header") {
                Text(
                    text = stringResource(R.string.list_done_section, view.shownDone.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                )
            }
            items(view.shownDone, key = { it.id }) { task ->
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
        footerNotes(tab)
    }
}

/** Sous la liste : les tâches récurrentes mises de côté, et la lecture seule. */
internal fun LazyListScope.footerNotes(tab: ListTab) {
    val recurring = tab.view.recurringCount
    if (recurring > 0) {
        item(key = "recurring") {
            // Les tâches récurrentes sont gardées et renvoyées telles quelles, sans être montrées.
            FooterNote(pluralStringResource(R.plurals.list_recurring_note, recurring, recurring))
        }
    }
    if (tab.readOnly) {
        item(key = "read-only") { FooterNote(stringResource(R.string.list_read_only_note)) }
    }
}

/** Hauteurs de ligne : confort et compacte (48 dp, la taille minimale d'une zone de toucher). */
object RowHeight {
    val Comfortable = 56.dp
    val Compact = 48.dp
}

@Composable
internal fun DragHandle(modifier: Modifier, label: Int = R.string.item_drag_handle) {
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Icon(
            painter = painterResource(R.drawable.ic_drag_handle),
            contentDescription = stringResource(label),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FooterNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(16.dp),
    )
}

/** Écran vide : l'icône Arcticons en gris et une phrase tirée au hasard à chaque affichage. */
@Composable
internal fun EmptyList(modifier: Modifier = Modifier) {
    val titles = stringArrayResource(R.array.empty_titles)
    val subtitles = stringArrayResource(R.array.empty_subtitles)
    val index = rememberSaveable { Random.nextInt(titles.size) }
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_trait),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(96.dp),
        )
        Spacer(Modifier.height(24.dp))
        Text(
            text = titles[index],
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        subtitles.getOrNull(index)?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(8.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Une ligne. Toucher la ligne coche ou décoche ; un appui long ouvre les
 * actions. [editable] faux : liste en lecture seule. [handle] : la poignée ≡
 * des éléments à faire ; [moveUp] et [moveDown] la remplacent pour TalkBack.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TaskRow(
    task: Task,
    listColor: Color,
    editable: Boolean,
    editing: Boolean,
    height: Dp,
    callbacks: ItemCallbacks,
    moveUp: (() -> Unit)? = null,
    moveDown: (() -> Unit)? = null,
    handle: (@Composable () -> Unit)? = null,
) {
    if (editing) {
        EditRow(task, callbacks)
        return
    }
    val toggleLabel = stringResource(if (task.isDone) R.string.item_uncheck else R.string.item_check)
    val actionsLabel = stringResource(KitR.string.kit_plus_d_options)
    val upLabel = stringResource(R.string.item_move_up)
    val downLabel = stringResource(R.string.item_move_down)
    val rowModifier = Modifier
        .fillMaxWidth()
        .height(height)
        .let { base ->
            if (!editable) {
                base
            } else {
                base
                    .combinedClickable(
                        role = Role.Checkbox,
                        onClick = { callbacks.onSetDone(task, !task.isDone) },
                        onLongClick = { callbacks.onLongPress(task) },
                    )
                    .semantics {
                        onClick(toggleLabel) { callbacks.onSetDone(task, !task.isDone); true }
                        onLongClick(actionsLabel) { callbacks.onLongPress(task); true }
                        // Le panneau des choix s'ouvre aussi sans appui long, par le menu d'actions du lecteur d'écran.
                        customActions = listOfNotNull(
                            CustomAccessibilityAction(actionsLabel) { callbacks.onLongPress(task); true },
                            moveUp?.let { CustomAccessibilityAction(upLabel) { it(); true } },
                            moveDown?.let { CustomAccessibilityAction(downLabel) { it(); true } },
                        )
                    }
            }
        }
        .padding(start = 4.dp)
    Row(rowModifier, verticalAlignment = Alignment.CenterVertically) {
        if (editable) {
            Checkbox(
                checked = task.isDone,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(checkedColor = listColor),
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        } else {
            Spacer(Modifier.width(16.dp))
        }
        Text(
            text = task.title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (task.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            textDecoration = if (task.isDone) TextDecoration.LineThrough else null,
            maxLines = if (height < RowHeight.Comfortable) 1 else 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = if (handle == null) 16.dp else 0.dp),
        )
        if (handle != null) {
            handle()
            Spacer(Modifier.width(4.dp))
        }
    }
}

/** Modification du texte sur place. Valider ou quitter le champ enregistre ; Retour annule. */
@Composable
private fun EditRow(task: Task, callbacks: ItemCallbacks) {
    var value by remember(task.id) {
        mutableStateOf(TextFieldValue(task.title, selection = TextRange(task.title.length)))
    }
    var hadFocus by remember(task.id) { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val save = {
        callbacks.onRename(task, value.text)
        callbacks.onStopEditing()
    }
    BackHandler { callbacks.onStopEditing() }
    LaunchedEffect(task.id) { focusRequester.requestFocus() }
    OutlinedTextField(
        value = value,
        onValueChange = { value = it },
        label = { Text(stringResource(R.string.item_edit_field)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { save() }),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .focusRequester(focusRequester)
            .onFocusChanged { state ->
                if (state.isFocused) {
                    hadFocus = true
                } else if (hadFocus) {
                    save()
                }
            },
    )
}

@Preview(showBackground = true)
@Composable
private fun ListPagePreview() {
    // Couleur fictive de la liste (dans l'appli, elle vient de Nextcloud).
    val list = TaskList(1, "Courses perso", couleurAccent(Accent.GENTIANE, sombre = false).toArgb(), visible = true, accountName = "")
    fun task(id: Long, title: String, done: Boolean = false) =
        Task(id, 1, title, done, sorting = id, parentId = null, isRecurring = false)
    KitTheme(accent = Accent.TORRENT) {
        ListPage(
            tab = ListTab(
                list = list,
                view = ListView(
                    todo = listOf(task(1, "Lait"), task(2, "Pain complet"), task(3, "Œufs")),
                    shownDone = listOf(task(4, "Beurre", done = true)),
                    doneCount = 1,
                    recurringCount = 1,
                ),
                readOnly = false,
                checkedMode = CheckedMode.StrikeAtBottom,
            ),
            listColor = Color(list.color),
            editingTaskId = null,
            callbacks = ItemCallbacks({ _, _ -> }, {}, { _, _ -> }, {}, { _, _, _ -> }, { _, _ -> }),
            modifier = Modifier.fillMaxSize(),
        )
    }
}
