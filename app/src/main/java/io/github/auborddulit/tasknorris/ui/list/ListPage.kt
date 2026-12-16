package io.github.auborddulit.tasknorris.ui.list

import androidx.activity.compose.BackHandler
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
import io.github.auborddulit.tasknorris.ui.main.ListTab
import io.github.auborddulit.tasknorris.ui.theme.TaskNorrisTheme
import kotlin.random.Random

/** Ce qu'on peut faire sur un élément depuis la liste. */
class ItemCallbacks(
    val onSetDone: (Task, Boolean) -> Unit,
    val onLongPress: (Task) -> Unit,
    val onRename: (Task, String) -> Unit,
    val onStopEditing: () -> Unit,
)

/** Contenu d'un onglet : éléments à faire, section « Cochés · N », tâches récurrentes mises de côté. */
@Composable
fun ListPage(
    tab: ListTab,
    listColor: Color,
    editingTaskId: Long?,
    callbacks: ItemCallbacks,
    modifier: Modifier = Modifier,
) {
    val view = tab.view
    // En lecture seule : ni case à cocher, ni appui long.
    val editable = !tab.readOnly
    LazyColumn(modifier) {
        if (view.isEmpty) {
            item(key = "empty") { EmptyList(Modifier.fillParentMaxSize()) }
        }
        items(view.todo, key = { it.id }) { task ->
            TaskRow(task, listColor, editable, editing = task.id == editingTaskId, callbacks)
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
                TaskRow(task, listColor, editable, editing = task.id == editingTaskId, callbacks)
            }
        }
        if (view.recurringCount > 0) {
            item(key = "recurring") {
                FooterNote(pluralStringResource(R.plurals.list_recurring_note, view.recurringCount, view.recurringCount))
            }
        }
        if (tab.readOnly) {
            item(key = "read-only") { FooterNote(stringResource(R.string.list_read_only_note)) }
        }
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
private fun EmptyList(modifier: Modifier = Modifier) {
    val titles = stringArrayResource(R.array.empty_titles)
    val subtitles = stringArrayResource(R.array.empty_subtitles)
    val index = rememberSaveable { Random.nextInt(titles.size) }
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_empty_list),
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
 * Une ligne de 56 dp. Toucher la ligne coche ou décoche ; un appui long ouvre
 * les actions. [editable] faux : liste en lecture seule.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TaskRow(task: Task, listColor: Color, editable: Boolean, editing: Boolean, callbacks: ItemCallbacks) {
    if (editing) {
        EditRow(task, callbacks)
        return
    }
    val toggleLabel = stringResource(if (task.isDone) R.string.item_uncheck else R.string.item_check)
    val actionsLabel = stringResource(R.string.item_actions)
    val rowModifier = Modifier
        .fillMaxWidth()
        .height(56.dp)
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
                    }
            }
        }
        .padding(horizontal = 4.dp)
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
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 16.dp),
        )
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
    val list = TaskList(1, "Courses perso", 0xFFC62828.toInt(), visible = true, accountName = "")
    fun task(id: Long, title: String, done: Boolean = false) =
        Task(id, 1, title, done, sorting = id, parentId = null, isRecurring = false)
    TaskNorrisTheme(dynamicColor = false) {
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
            callbacks = ItemCallbacks({ _, _ -> }, {}, { _, _ -> }, {}),
            modifier = Modifier.fillMaxSize(),
        )
    }
}
