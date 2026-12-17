package io.github.auborddulit.tasknorris.ui.about

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.domain.ChangelogLine
import io.github.auborddulit.tasknorris.domain.parseChangelog
import java.io.IOException
import io.github.auborddulit.kit.base.R as KitR

/** Nom du journal des changements dans les assets (copié depuis `CHANGELOG.md` à la fabrication). */
private const val CHANGELOG_ASSET = "CHANGELOG.md"

/** « Quoi de neuf » : le journal des changements, livré avec l'appli (rien n'est téléchargé). */
@Composable
fun ChangelogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val lines = remember(context) {
        try {
            context.assets.open(CHANGELOG_ASSET).bufferedReader().use { parseChangelog(it.readText()) }
        } catch (_: IOException) {
            emptyList()
        }
    }
    val colors = Kit.couleurs
    val missing = stringResource(R.string.changelog_missing)
    // Le journal n'existe qu'en français : la version anglaise le dit.
    val note = stringResource(R.string.changelog_language_note)
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.fond)
            .statusBarsPadding(),
    ) {
        EnTeteSecondaire(titre = stringResource(KitR.string.kit_quoi_de_neuf), onRetour = onBack)
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            modifier = Modifier.navigationBarsPadding(),
        ) {
            if (lines.isEmpty()) {
                item { Aide(missing, Modifier.padding(top = 8.dp)) }
            } else {
                if (note.isNotBlank()) item { Aide(note, Modifier.padding(bottom = 4.dp)) }
            }
            itemsIndexed(lines) { _, line ->
                when (line) {
                    is ChangelogLine.Version -> Text(
                        line.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.texte,
                        modifier = Modifier
                            .padding(top = 24.dp, bottom = 4.dp)
                            .semantics { heading() },
                    )
                    is ChangelogLine.Section -> Text(
                        line.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.texteSecondaire,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    )
                    is ChangelogLine.Item -> Row(Modifier.padding(start = (line.level * 20).dp, top = 3.dp, bottom = 3.dp)) {
                        Text(
                            if (line.level == 0) "•" else "◦",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.accent,
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .clearAndSetSemantics {},
                        )
                        Text(line.text, style = MaterialTheme.typography.bodyMedium, color = colors.texte)
                    }
                }
            }
        }
    }
}
