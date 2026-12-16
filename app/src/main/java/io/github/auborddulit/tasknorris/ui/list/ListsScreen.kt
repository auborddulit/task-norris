package io.github.auborddulit.tasknorris.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.domain.ListColors
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.ui.main.ListTab
import io.github.auborddulit.tasknorris.ui.main.MainUiState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Les listes en onglets : on touche un onglet ou on balaie l'écran pour changer
 * de liste. Le champ d'ajout reste en bas, au-dessus du clavier.
 */
@Composable
fun ListsScreen(
    state: MainUiState.Lists,
    snackbarHostState: SnackbarHostState,
    onSelectList: (Long) -> Unit,
    onSetDone: (Task, Boolean) -> Unit,
    onAdd: (listId: Long, text: String) -> Boolean,
    onRename: (Task, String) -> Unit,
    onDelete: (Task) -> Unit,
    onMove: (Task, TaskList) -> Unit,
    onReorder: (listId: Long, orderedIds: List<Long>, movedId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Élément dont le texte est en cours de modification, et élément dont la feuille d'actions est ouverte.
    var editingTaskId by rememberSaveable { mutableStateOf<Long?>(null) }
    var sheetTaskId by rememberSaveable { mutableStateOf<Long?>(null) }
    val allTasks = state.tabs.flatMap { it.view.todo + it.view.shownDone }
    val sheetTask = sheetTaskId?.let { id -> allTasks.firstOrNull { it.id == id } }
    val callbacks = ItemCallbacks(
        onSetDone = onSetDone,
        onLongPress = { task ->
            editingTaskId = null
            sheetTaskId = task.id
        },
        onRename = onRename,
        onStopEditing = { editingTaskId = null },
        onReorder = onReorder,
    )

    val tabs = state.tabs
    val pagerState = rememberPagerState(initialPage = state.selectedIndex) { tabs.size }
    val scope = rememberCoroutineScope()
    val currentTabs by rememberUpdatedState(tabs)
    val currentOnSelect by rememberUpdatedState(onSelectList)

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page -> currentTabs.getOrNull(page)?.let { currentOnSelect(it.list.id) } }
    }

    val currentPage = pagerState.currentPage.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
    val currentTab = tabs.getOrNull(currentPage)

    Column(modifier) {
        PrimaryScrollableTabRow(
            selectedTabIndex = currentPage,
            edgePadding = 0.dp,
            indicator = {
                TabRowDefaults.PrimaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(currentPage, matchContentSize = true),
                    width = Dp.Unspecified,
                    color = currentTab?.let { displayColor(it.list) } ?: MaterialTheme.colorScheme.primary,
                )
            },
        ) {
            tabs.forEachIndexed { index, tab ->
                Tab(
                    selected = index == currentPage,
                    onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                    selectedContentColor = MaterialTheme.colorScheme.onSurface,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    text = { TabLabel(tab, selected = index == currentPage) },
                )
            }
        }

        Box(Modifier.weight(1f)) {
            HorizontalPager(
                state = pagerState,
                key = { page -> tabs[page].list.id },
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val tab = tabs[page]
                ListPage(
                    tab = tab,
                    listColor = displayColor(tab.list),
                    editingTaskId = editingTaskId,
                    callbacks = callbacks,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
        }

        if (currentTab != null && !currentTab.readOnly) {
            AddBar(
                listName = currentTab.list.name,
                onAdd = { text -> onAdd(currentTab.list.id, text) },
                modifier = Modifier.imePadding(),
            )
        }
    }

    if (sheetTask != null) {
        ItemActionsSheet(
            task = sheetTask,
            otherLists = tabs.filter { it.list.id != sheetTask.listId && !it.readOnly }.map(ListTab::list),
            onDismiss = { sheetTaskId = null },
            onEdit = {
                sheetTaskId = null
                editingTaskId = sheetTask.id
            },
            onMove = { target ->
                sheetTaskId = null
                onMove(sheetTask, target)
            },
            onDelete = {
                sheetTaskId = null
                onDelete(sheetTask)
            },
        )
    }
}

/** Couleur d'une liste, ajustée pour rester lisible sur le fond du thème courant. */
@Composable
internal fun displayColor(list: TaskList): Color {
    val background = MaterialTheme.colorScheme.surface.toArgb()
    return remember(list.color, background) { Color(ListColors.ensureContrast(list.color, background)) }
}

@Composable
private fun TabLabel(tab: ListTab, selected: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(8.dp)
                .background(displayColor(tab.list), CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = tab.list.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = tab.view.todo.size.toString(),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

/** Champ fixe en bas de la liste. Il reste ouvert après un ajout pour enchaîner. */
@Composable
private fun AddBar(listName: String, onAdd: (String) -> Boolean, modifier: Modifier = Modifier) {
    var text by rememberSaveable { mutableStateOf("") }
    val submit = { if (onAdd(text)) text = "" }
    val pill: Shape = CircleShape

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text(stringResource(R.string.add_placeholder, listName), maxLines = 1) },
            singleLine = true,
            shape = pill,
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
            ),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        FloatingActionButton(
            onClick = submit,
            shape = CircleShape,
            elevation = FloatingActionButtonDefaults.bottomAppBarFabElevation(),
            modifier = Modifier.size(48.dp),
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.add_button))
        }
    }
}
