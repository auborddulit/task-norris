package io.github.auborddulit.tasknorris.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.domain.ListContent
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.ui.theme.TaskNorrisTheme

/**
 * Affichage d'une liste, en lecture seule pour l'instant. Les onglets, cocher et
 * ajouter arrivent à l'étape suivante.
 */
@Composable
fun ListScreen(list: TaskList, content: ListContent, modifier: Modifier = Modifier) {
    val listColor = Color(list.color)
    Column(modifier) {
        ListHeader(list, todoCount = content.todo.size, listColor = listColor)
        HorizontalDivider()
        if (content.isEmpty && content.recurringCount == 0) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.list_empty_placeholder),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(content.todo, key = { it.id }) { TaskRow(it, listColor) }
                if (content.done.isNotEmpty()) {
                    item(key = "done-header") {
                        Text(
                            text = stringResource(R.string.list_done_section, content.done.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                        )
                    }
                    items(content.done, key = { it.id }) { TaskRow(it, listColor) }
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
            }
        }
    }
}

@Composable
private fun ListHeader(list: TaskList, todoCount: Int, listColor: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(8.dp)
                .background(listColor, CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = list.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = todoCount.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TaskRow(task: Task, listColor: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Lecture seule à cette étape : cocher arrive avec les onglets.
        Checkbox(
            checked = task.isDone,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(checkedColor = listColor),
            modifier = Modifier.padding(horizontal = 12.dp),
        )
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
private fun ListScreenPreview() {
    val list = TaskList(1, "Courses perso", 0xFFC62828.toInt(), visible = true, accountName = "")
    fun task(id: Long, title: String, done: Boolean = false) =
        Task(id, 1, title, done, sorting = id, parentId = null, isRecurring = false)
    TaskNorrisTheme(dynamicColor = false) {
        ListScreen(
            list = list,
            content = ListContent(
                todo = listOf(task(1, "Lait"), task(2, "Pain complet"), task(3, "Œufs")),
                done = listOf(task(4, "Beurre", done = true)),
                recurringCount = 1,
            ),
        )
    }
}
