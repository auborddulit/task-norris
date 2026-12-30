package io.github.auborddulit.tasknorris.ui.list

import androidx.activity.compose.BackHandler
import androidx.compose.ui.focus.FocusRequester
import io.github.auborddulit.tasknorris.domain.AddMode
import io.github.auborddulit.tasknorris.domain.DisplayPreferences
import io.github.auborddulit.tasknorris.domain.RowDensity
import io.github.auborddulit.tasknorris.domain.Suggestion
import io.github.auborddulit.tasknorris.domain.suggestionsFor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import io.github.auborddulit.kit.BoutonFlottant
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.domain.ListColors
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.domain.aisle.Aisle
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
    onSuggestion: (listId: Long, Suggestion) -> Unit,
    onReorderAisles: (listId: Long, shown: List<Aisle>) -> Unit,
    onChangeAisle: (Task, Aisle, tag: String) -> Unit,
    modifier: Modifier = Modifier,
    display: DisplayPreferences = DisplayPreferences(),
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
        onReorderAisles = onReorderAisles,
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
    val canAdd = currentTab != null && !currentTab.readOnly

    // Champ d'ajout : texte saisi, et, en mode « bouton + », s'il est ouvert.
    var addText by rememberSaveable { mutableStateOf("") }
    var addOpen by rememberSaveable { mutableStateOf(false) }
    var addFocused by remember { mutableStateOf(false) }
    val addFocus = remember { FocusRequester() }
    val suggestions = remember(addText, currentTab?.tasks, currentTab?.history, display.suggestionsEnabled) {
        if (currentTab == null || !display.suggestionsEnabled) {
            emptyList()
        } else {
            suggestionsFor(addText, currentTab.history, currentTab.tasks)
        }
    }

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
                    rowHeight = if (display.rowDensity == RowDensity.Compact) RowHeight.Compact else RowHeight.Comfortable,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            val showFab = canAdd && display.addMode == AddMode.Button && !addOpen
            SnackbarHost(
                snackbarHostState,
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (showFab) 88.dp else 0.dp),
            )
            if (showFab) {
                // L'action principale du kit : une icône et un verbe (guide de style § 6).
                BoutonFlottant(
                    texte = stringResource(R.string.add_button),
                    onClick = {
                        addFocused = false
                        addOpen = true
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp),
                )
            }
        }

        if (currentTab != null && canAdd && (display.addMode == AddMode.Field || addOpen)) {
            Column(Modifier.imePadding()) {
                if (addFocused && suggestions.isNotEmpty()) {
                    SuggestionsPanel(
                        suggestions = suggestions,
                        onClick = { suggestion ->
                            onSuggestion(currentTab.list.id, suggestion)
                            addText = ""
                        },
                    )
                }
                AddBar(
                    listName = currentTab.list.name,
                    text = addText,
                    onTextChange = { addText = it },
                    onSubmit = { if (onAdd(currentTab.list.id, addText)) addText = "" },
                    onFocusChanged = { focused ->
                        // Mode « bouton + » : le champ se referme quand on le quitte vide. En arrivant
                        // à l'écran il s'annonce d'abord sans le focus : ce n'est pas le quitter.
                        if (addFocused && !focused && addText.isBlank()) addOpen = false
                        addFocused = focused
                    },
                    focusRequester = addFocus,
                )
            }
            if (display.addMode == AddMode.Button && addOpen) {
                LaunchedEffect(Unit) { addFocus.requestFocus() }
                BackHandler { addOpen = false }
            }
        }
    }

    if (sheetTask != null) {
        // Le rayon où l'élément est rangé, si sa liste est rangée par rayon.
        val sheetAisle = tabs.firstOrNull { it.list.id == sheetTask.listId }?.aisles
            ?.firstOrNull { section -> (section.todo + section.done).any { it.id == sheetTask.id } }
            ?.aisle
        ItemActionsSheet(
            task = sheetTask,
            aisle = sheetAisle,
            onAisle = { aisle, tag ->
                sheetTaskId = null
                onChangeAisle(sheetTask, aisle, tag)
            },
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
