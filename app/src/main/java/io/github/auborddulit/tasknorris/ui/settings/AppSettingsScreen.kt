package io.github.auborddulit.tasknorris.ui.settings

import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.LigneInterrupteur
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.ModeTheme
import io.github.auborddulit.kit.PiedDeVersion
import io.github.auborddulit.kit.SectionApparence
import io.github.auborddulit.kit.Selecteur
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.domain.SyncMode
import io.github.auborddulit.tasknorris.ui.sync.BuiltInSyncSettings
import io.github.auborddulit.tasknorris.ui.sync.SyncModeSetting
import io.github.auborddulit.tasknorris.ui.sync.SyncSettingsViewModel
import io.github.auborddulit.tasknorris.domain.AddMode
import io.github.auborddulit.tasknorris.domain.DisplayPreferences
import io.github.auborddulit.tasknorris.domain.ListChoice
import io.github.auborddulit.tasknorris.domain.RowDensity
import io.github.auborddulit.tasknorris.ui.about.appVersion
import io.github.auborddulit.tasknorris.ui.list.displayColor
import io.github.auborddulit.tasknorris.ui.main.WelcomeProblem
import io.github.auborddulit.tasknorris.ui.welcome.titleRes
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import io.github.auborddulit.kit.base.R as KitR

/** État d'Agendula tel que le montrent les réglages. [problem] nul : connecté. */
data class AgendulaSummary(val problem: WelcomeProblem?, val accounts: List<String>)

/**
 * Réglages de l'appli, dans l'ordre du guide de style (§ 7) : ce qui est propre à
 * Task Norris (listes affichées, affichage, synchronisation), puis Apparence, Langue,
 * L'appli (À propos), et la version tout en bas. Un changement s'applique tout de suite.
 */
@Composable
fun AppSettingsScreen(
    choices: List<ListChoice>,
    display: DisplayPreferences,
    agendula: AgendulaSummary,
    syncMode: SyncMode?,
    syncSettings: SyncSettingsViewModel,
    onSyncMode: (SyncMode) -> Unit,
    onAccount: (Long) -> Unit,
    onAddAccount: () -> Unit,
    onBack: () -> Unit,
    onListShown: (listId: Long, shown: Boolean) -> Unit,
    onOrderChanged: (List<Long>) -> Unit,
    onDisplayChange: ((DisplayPreferences) -> DisplayPreferences) -> Unit,
    onThemeChange: (ModeTheme) -> Unit,
    onAccentChange: (Accent) -> Unit,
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

    Column(
        Modifier
            .fillMaxSize()
            .background(Kit.couleurs.fond)
            .statusBarsPadding(),
    ) {
        EnTeteSecondaire(titre = stringResource(KitR.string.kit_reglages), onRetour = onBack)
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 8.dp),
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            // 1. Réglages propres à Task Norris.
            if (ordered.isNotEmpty()) {
                item(key = "lists-title") { TitreSection(stringResource(R.string.settings_lists_section)) }
                itemsIndexed(ordered, key = { _, choice -> listKey(choice) }) { index, choice ->
                    ReorderableItem(reorderState, key = listKey(choice)) { isDragging ->
                        val elevation by animateDpAsState(if (isDragging) 6.dp else 0.dp, label = "élévation")
                        Surface(
                            shadowElevation = elevation,
                            color = Kit.couleurs.carte,
                            shape = cardRowShape(first = index == 0, last = index == ordered.lastIndex),
                        ) {
                            Column {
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
                                if (index < ordered.lastIndex && !isDragging) Separateur()
                            }
                        }
                    }
                }
                item(key = "lists-hint") {
                    Aide(
                        stringResource(R.string.settings_lists_hint),
                        Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp),
                    )
                }
            }

            item(key = "display") {
                TitreSection(stringResource(R.string.settings_display_section))
                Carte {
                    ChoiceSetting(
                        title = R.string.settings_add,
                        options = listOf(AddMode.Field to R.string.settings_add_field, AddMode.Button to R.string.settings_add_button),
                        selected = display.addMode,
                        onSelect = { mode -> onDisplayChange { it.copy(addMode = mode) } },
                        help = R.string.settings_add_help,
                    )
                    ChoiceSetting(
                        title = R.string.settings_rows,
                        options = listOf(
                            RowDensity.Comfortable to R.string.settings_rows_comfortable,
                            RowDensity.Compact to R.string.settings_rows_compact,
                        ),
                        selected = display.rowDensity,
                        onSelect = { density -> onDisplayChange { it.copy(rowDensity = density) } },
                        help = R.string.settings_rows_help,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Carte(Modifier.padding(top = 12.dp), interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    LigneInterrupteur(
                        titre = stringResource(R.string.settings_suggestions),
                        sousTitre = stringResource(R.string.settings_suggestions_help),
                        coche = display.suggestionsEnabled,
                        onChange = { enabled -> onDisplayChange { it.copy(suggestionsEnabled = enabled) } },
                    )
                }
            }

            // Synchronisation : le mode, puis les comptes de la synchro intégrée ou l'état d'Agendula.
            item(key = "sync") {
                TitreSection(stringResource(R.string.settings_sync_section))
                SyncModeSetting(syncMode, onSyncMode)
                if (syncMode == SyncMode.BuiltIn) {
                    BuiltInSyncSettings(syncSettings, onAccount = onAccount, onAddAccount = onAddAccount)
                } else {
                    Carte(Modifier.padding(top = 12.dp), interieur = PaddingValues(0.dp), espacement = 0.dp) {
                        AgendulaRow(agendula)
                    }
                }
            }

            // 2. Apparence : thème, puis couleur d'accent.
            item(key = "appearance") {
                SectionApparence(
                    mode = ModeTheme.depuisCle(display.theme),
                    onMode = onThemeChange,
                    accent = Accent.depuisCle(display.accent),
                    onAccent = onAccentChange,
                )
            }

            // 3. Langue.
            item(key = "language") {
                TitreSection(stringResource(KitR.string.kit_section_langue))
                Carte { LanguageSetting() }
            }

            // 4. L'appli.
            item(key = "app") {
                TitreSection(stringResource(KitR.string.kit_section_l_appli))
                Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    LigneReglage(titre = stringResource(KitR.string.kit_a_propos), onClick = onAbout)
                }
            }

            // 5. Version et licence, tout en bas.
            item(key = "version") {
                val version = appVersion(LocalContext.current)
                PiedDeVersion(stringResource(R.string.settings_footer, version))
            }
        }
    }
}

private fun listKey(choice: ListChoice) = "list-${choice.list.id}"

/**
 * Forme d'une ligne de la carte « Listes affichées ». La carte du kit est un seul bloc ;
 * ici chaque ligne doit pouvoir se glisser, donc chacune porte son morceau de carte.
 */
private fun cardRowShape(first: Boolean, last: Boolean) = RoundedCornerShape(
    topStart = if (first) 16.dp else 0.dp,
    topEnd = if (first) 16.dp else 0.dp,
    bottomStart = if (last) 16.dp else 0.dp,
    bottomEnd = if (last) 16.dp else 0.dp,
)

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
    val colors = Kit.couleurs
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
            colors = CheckboxDefaults.colors(checkedColor = colors.accent, checkmarkColor = colors.surAccent),
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(displayColor(list)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                list.name,
                style = MaterialTheme.typography.bodyLarge,
                color = if (choice.shown) colors.texte else colors.texteSecondaire,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (list.accountName.isNotBlank()) {
                Text(
                    list.accountName,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.texteSecondaire,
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
            tint = Kit.couleurs.texteSecondaire,
        )
    }
}

/** Un réglage à 2 ou 3 choix : son nom, le sélecteur à cases du kit, et une phrase d'aide. */
@Composable
private fun <T> ChoiceSetting(
    @StringRes title: Int,
    options: List<Pair<T, Int>>,
    selected: T,
    onSelect: (T) -> Unit,
    @StringRes help: Int,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = Kit.couleurs.texte)
        Spacer(Modifier.size(12.dp))
        Selecteur(options.map { (value, text) -> value to stringResource(text) }, selected, onSelect)
        Spacer(Modifier.size(12.dp))
        Aide(stringResource(help))
    }
}

/**
 * Langue de l'appli, par l'API de langue par appli : Android la garde lui-même
 * (AppCompat s'en charge sur Android 10 à 12) et redémarre l'écran.
 */
@Composable
private fun LanguageSetting() {
    val options = listOf(
        "" to stringResource(KitR.string.kit_langue_systeme),
        "fr" to stringResource(R.string.language_french),
        "en" to stringResource(R.string.language_english),
    )
    val current = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-').substringBefore(',')
    val selected = options.firstOrNull { it.first == current }?.first ?: ""
    Selecteur(
        options = options,
        choisi = selected,
        onChoix = { tag ->
            if (tag != selected) AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
        },
    )
}

/** L'état d'Agendula, en mots : « connecté » ou ce qui manque, puis le compte Nextcloud. */
@Composable
private fun AgendulaRow(agendula: AgendulaSummary) {
    val connected = agendula.problem == null
    val details = buildList {
        add(
            if (agendula.problem == null) {
                stringResource(R.string.settings_agendula_connected_body)
            } else {
                stringResource(agendula.problem.titleRes())
            },
        )
        if (connected && agendula.accounts.isNotEmpty()) {
            add(stringResource(R.string.settings_agendula_accounts, agendula.accounts.joinToString(", ")))
        }
    }
    LigneReglage(
        titre = stringResource(if (connected) R.string.settings_agendula_connected else R.string.settings_agendula_not_connected),
        sousTitre = details.joinToString("\n"),
        couleurTitre = if (connected) Kit.couleurs.texte else Kit.couleurs.erreur,
    )
}
