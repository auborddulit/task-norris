package io.github.auborddulit.tasknorris.ui.settings

import android.content.pm.PackageManager
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.domain.AddMode
import io.github.auborddulit.tasknorris.domain.DisplayPreferences
import io.github.auborddulit.tasknorris.domain.ListChoice
import io.github.auborddulit.tasknorris.domain.RowDensity
import io.github.auborddulit.tasknorris.domain.ThemeMode
import io.github.auborddulit.tasknorris.ui.list.displayColor
import io.github.auborddulit.tasknorris.ui.main.WelcomeProblem
import io.github.auborddulit.tasknorris.ui.welcome.titleRes
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** État d'Agendula tel que le montrent les réglages. [problem] nul : connecté. */
data class AgendulaSummary(val problem: WelcomeProblem?, val accounts: List<String>)

/**
 * Réglages de l'appli : listes affichées et leur ordre, affichage, langue,
 * suggestions, état d'Agendula, licence. Tout reste sur le téléphone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsScreen(
    choices: List<ListChoice>,
    display: DisplayPreferences,
    agendula: AgendulaSummary,
    onBack: () -> Unit,
    onListShown: (listId: Long, shown: Boolean) -> Unit,
    onOrderChanged: (List<Long>) -> Unit,
    onDisplayChange: ((DisplayPreferences) -> DisplayPreferences) -> Unit,
    onAbout: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    // Pendant un glisser, l'ordre est local ; il est enregistré au lâcher.
    var localOrder by remember { mutableStateOf<List<ListChoice>?>(null) }
    var dragging by remember { mutableStateOf(false) }
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val current = localOrder ?: choices
        val fromIndex = current.indexOfFirst { listKey(it) == from.key }
        val toIndex = current.indexOfFirst { listKey(it) == to.key }
        if (fromIndex >= 0 && toIndex >= 0) {
            localOrder = current.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
        }
    }
    LaunchedEffect(choices) { if (!dragging) localOrder = null }
    val ordered = localOrder ?: choices
    val shownCount = ordered.count { it.shown }

    fun saveOrder(order: List<ListChoice>) = onOrderChanged(order.map { it.list.id })

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
                    }
                },
                title = { Text(stringResource(R.string.settings_title)) },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (ordered.isNotEmpty()) {
                item(key = "lists-title") {
                    SectionTitle(R.string.settings_lists_section)
                    Text(
                        stringResource(R.string.settings_lists_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                itemsIndexed(ordered, key = { _, choice -> listKey(choice) }) { index, choice ->
                    ReorderableItem(reorderState, key = listKey(choice)) { isDragging ->
                        val elevation by animateDpAsState(if (isDragging) 6.dp else 0.dp, label = "élévation")
                        Surface(shadowElevation = elevation, tonalElevation = elevation) {
                            ListChoiceRow(
                                choice = choice,
                                // La dernière liste cochée reste cochée : il faut au moins un onglet.
                                canToggle = !choice.shown || shownCount > 1,
                                onToggle = { onListShown(choice.list.id, !choice.shown) },
                                moveUp = if (index > 0) {
                                    { saveOrder(ordered.toMutableList().apply { add(index - 1, removeAt(index)) }) }
                                } else {
                                    null
                                },
                                moveDown = if (index < ordered.lastIndex) {
                                    { saveOrder(ordered.toMutableList().apply { add(index + 1, removeAt(index)) }) }
                                } else {
                                    null
                                },
                                handle = {
                                    DragHandle(
                                        Modifier.draggableHandle(
                                            onDragStarted = {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                localOrder = ordered
                                                dragging = true
                                            },
                                            onDragStopped = {
                                                dragging = false
                                                localOrder?.let(::saveOrder)
                                            },
                                        ),
                                    )
                                },
                            )
                        }
                    }
                }
            }

            item(key = "display") {
                SectionTitle(R.string.settings_display_section)
                SegmentedSetting(
                    label = R.string.settings_add,
                    options = listOf(AddMode.Field to R.string.settings_add_field, AddMode.Button to R.string.settings_add_button),
                    selected = display.addMode,
                    onSelect = { mode -> onDisplayChange { it.copy(addMode = mode) } },
                )
                SegmentedSetting(
                    label = R.string.settings_rows,
                    options = listOf(
                        RowDensity.Comfortable to R.string.settings_rows_comfortable,
                        RowDensity.Compact to R.string.settings_rows_compact,
                    ),
                    selected = display.rowDensity,
                    onSelect = { density -> onDisplayChange { it.copy(rowDensity = density) } },
                )
                SegmentedSetting(
                    label = R.string.settings_theme,
                    options = listOf(
                        ThemeMode.Auto to R.string.settings_theme_auto,
                        ThemeMode.Light to R.string.settings_theme_light,
                        ThemeMode.Dark to R.string.settings_theme_dark,
                    ),
                    selected = display.theme,
                    onSelect = { theme -> onDisplayChange { it.copy(theme = theme) } },
                )
                LanguageSetting()
                SettingRow(
                    label = R.string.settings_suggestions,
                    modifier = Modifier.toggleable(
                        value = display.suggestionsEnabled,
                        role = Role.Switch,
                        onValueChange = { enabled -> onDisplayChange { it.copy(suggestionsEnabled = enabled) } },
                    ),
                ) {
                    Switch(checked = display.suggestionsEnabled, onCheckedChange = null)
                }
            }

            item(key = "sync") {
                SectionTitle(R.string.settings_sync_section)
                AgendulaRow(agendula)
                HorizontalDivider(Modifier.padding(top = 8.dp))
                Footer(onAbout)
            }
        }
    }
}

private fun listKey(choice: ListChoice) = "list-${choice.list.id}"

@Composable
private fun SectionTitle(@StringRes text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun ListChoiceRow(
    choice: ListChoice,
    canToggle: Boolean,
    onToggle: () -> Unit,
    moveUp: (() -> Unit)?,
    moveDown: (() -> Unit)?,
    handle: @Composable () -> Unit,
) {
    val upLabel = stringResource(R.string.item_move_up)
    val downLabel = stringResource(R.string.item_move_down)
    val list = choice.list
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = choice.shown, enabled = canToggle, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics {
                customActions = listOfNotNull(
                    moveUp?.let { CustomAccessibilityAction(upLabel) { it(); true } },
                    moveDown?.let { CustomAccessibilityAction(downLabel) { it(); true } },
                )
            }
            .padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = choice.shown,
            onCheckedChange = null,
            enabled = canToggle,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Box(
            Modifier
                .size(10.dp)
                .background(displayColor(list), CircleShape),
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                list.name,
                style = MaterialTheme.typography.bodyLarge,
                color = if (choice.shown) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (list.accountName.isNotBlank()) {
                Text(
                    list.accountName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        handle()
        Spacer(Modifier.width(4.dp))
    }
}

@Composable
private fun DragHandle(modifier: Modifier) {
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Icon(
            painterResource(R.drawable.ic_drag_handle),
            contentDescription = stringResource(R.string.item_drag_handle),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Une ligne de réglage : le libellé à gauche, la commande à droite. */
@Composable
private fun SettingRow(@StringRes label: Int, modifier: Modifier = Modifier, control: @Composable () -> Unit) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Le libellé garde sa place sur une ligne ; la commande prend le reste.
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            modifier = Modifier.padding(end = 16.dp),
        )
        Box(Modifier.weight(1f, fill = false)) { control() }
    }
}

@Composable
private fun <T> SegmentedSetting(
    @StringRes label: Int,
    options: List<Pair<T, Int>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    SettingRow(label) {
        SingleChoiceSegmentedButtonRow {
            options.forEachIndexed { index, (value, text) ->
                SegmentedButton(
                    selected = value == selected,
                    onClick = { onSelect(value) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                ) { Text(stringResource(text), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

/**
 * Langue de l'appli, par l'API de langue par appli : Android la garde lui-même
 * (AppCompat s'en charge sur Android 10 à 12) et redémarre l'écran.
 */
@Composable
private fun LanguageSetting() {
    val options = listOf(
        "" to stringResource(R.string.settings_language_system),
        "fr" to stringResource(R.string.language_french),
        "en" to stringResource(R.string.language_english),
    )
    val current = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-').substringBefore(',')
    var expanded by remember { mutableStateOf(false) }
    SettingRow(R.string.settings_language) {
        Box {
            TextButton(onClick = { expanded = true }) {
                Text(options.firstOrNull { it.first == current }?.second ?: options.first().second)
                Spacer(Modifier.width(4.dp))
                Icon(painterResource(R.drawable.ic_expand_more), contentDescription = null)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { (tag, name) ->
                    DropdownMenuItem(
                        text = { Text(name) },
                        onClick = {
                            expanded = false
                            if (tag != current) {
                                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AgendulaRow(agendula: AgendulaSummary) {
    val connected = agendula.problem == null
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(if (connected) R.drawable.ic_check else R.drawable.ic_warning),
            contentDescription = null,
            tint = if (connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.width(16.dp))
        Column {
            Text(
                stringResource(if (connected) R.string.settings_agendula_connected else R.string.settings_agendula_not_connected),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                if (agendula.problem == null) {
                    stringResource(R.string.settings_agendula_connected_body)
                } else {
                    stringResource(agendula.problem.titleRes())
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (connected && agendula.accounts.isNotEmpty()) {
                Text(
                    stringResource(R.string.settings_agendula_accounts, agendula.accounts.joinToString(", ")),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** L'icône de l'appli, sa version et sa licence. Toucher ouvre « À propos ». */
@Composable
private fun Footer(onAbout: () -> Unit) {
    val context = LocalContext.current
    val version = remember(context) {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }.orEmpty()
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onAbout)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier
                .size(36.dp)
                .background(colorResource(R.color.ic_launcher_background), RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.width(16.dp))
        Text(
            stringResource(R.string.settings_footer, version),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

