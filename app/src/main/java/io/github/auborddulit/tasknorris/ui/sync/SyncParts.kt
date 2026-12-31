package io.github.auborddulit.tasknorris.ui.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.caldav.CollectionInfo
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.Pastille
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.data.sync.SyncAccounts
import okhttp3.HttpUrl

/**
 * Cadre d'un écran secondaire de la synchro : en-tête du kit sur une ligne, puis
 * un contenu qui défile et reste au-dessus du clavier.
 */
@Composable
internal fun SyncScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Kit.couleurs.fond)
            .statusBarsPadding(),
    ) {
        EnTeteSecondaire(titre = title, onRetour = onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            content = content,
        )
    }
}

/** Le titre d'une étape, en grand. */
@Composable
internal fun StepTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.headlineSmall,
        color = Kit.couleurs.texte,
        modifier = Modifier
            .padding(start = 4.dp, top = 8.dp, end = 4.dp)
            .semantics { heading() },
    )
}

/** L'explication sous le titre d'une étape. */
@Composable
internal fun StepBody(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = Kit.couleurs.texteSecondaire,
        modifier = modifier.padding(start = 4.dp, top = 8.dp, end = 4.dp),
    )
}

/** Un message d'erreur ou de mise en garde ; lu tout de suite par le lecteur d'écran. */
@Composable
internal fun ErrorText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = Kit.couleurs.erreur,
        modifier = modifier
            .padding(start = 4.dp, top = 12.dp, end = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Les listes de tâches du serveur, à cocher. Une liste en lecture seule est signalée. */
@Composable
internal fun CollectionChoices(
    collections: List<CollectionInfo>,
    selected: Set<HttpUrl>,
    onToggle: (HttpUrl) -> Unit,
) {
    val colors = Kit.couleurs
    collections.forEachIndexed { index, collection ->
        val checked = collection.url in selected
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle(collection.url) })
                .padding(start = 4.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(checkedColor = colors.accent, checkmarkColor = colors.surAccent),
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Color(collection.color ?: SyncAccounts.DEFAULT_LIST_COLOR)),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                SyncAccounts.displayNameOf(collection),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.texte,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (collection.readOnly) {
                Spacer(Modifier.width(8.dp))
                Pastille(stringResource(R.string.add_account_lists_read_only))
            }
        }
        if (index < collections.lastIndex) Separateur()
    }
}
