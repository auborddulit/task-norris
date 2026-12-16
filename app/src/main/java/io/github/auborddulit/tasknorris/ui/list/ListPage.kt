package io.github.auborddulit.tasknorris.ui.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.domain.ListContent
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.ui.main.ListTab
import io.github.auborddulit.tasknorris.ui.theme.TaskNorrisTheme

/** Contenu d'un onglet : éléments à faire, section « Cochés · N », tâches récurrentes mises de côté. */
@Composable
fun ListPage(
    tab: ListTab,
    listColor: Color,
    onSetDone: (Task, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = tab.content
    if (content.isEmpty && content.recurringCount == 0) {
        Box(modifier.padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.list_empty_placeholder),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val toggle = if (tab.readOnly) null else onSetDone
    LazyColumn(modifier) {
        items(content.todo, key = { it.id }) { TaskRow(it, listColor, toggle) }
        if (content.done.isNotEmpty()) {
            item(key = "done-header") {
                Text(
                    text = stringResource(R.string.list_done_section, content.done.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                )
            }
            items(content.done, key = { it.id }) { TaskRow(it, listColor, toggle) }
        }
        if (content.recurringCount > 0) {
            item(key = "recurring") {
                Text(
                    text = pluralStringResource(
                        R.plurals.list_recurring_note,
                        content.recurringCount,
                        content.recurringCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        if (tab.readOnly) {
            item(key = "read-only") {
                Text(
                    text = stringResource(R.string.list_read_only_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

/**
 * Une ligne de 56 dp. Toute la ligne coche ou décoche, pour une grande zone de toucher.
 * [onSetDone] nul : liste en lecture seule, sans case à cocher.
 */
@Composable
private fun TaskRow(task: Task, listColor: Color, onSetDone: ((Task, Boolean) -> Unit)?) {
    val rowModifier = Modifier
        .fillMaxWidth()
        .height(56.dp)
        .let { base ->
            if (onSetDone == null) {
                base
            } else {
                base.toggleable(value = task.isDone, role = Role.Checkbox) { onSetDone(task, it) }
            }
        }
        .padding(horizontal = 4.dp)
    Row(rowModifier, verticalAlignment = Alignment.CenterVertically) {
        if (onSetDone != null) {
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
                content = ListContent(
                    todo = listOf(task(1, "Lait"), task(2, "Pain complet"), task(3, "Œufs")),
                    done = listOf(task(4, "Beurre", done = true)),
                    recurringCount = 1,
                ),
                readOnly = false,
            ),
            listColor = Color(list.color),
            onSetDone = { _, _ -> },
        )
    }
}
