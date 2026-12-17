package io.github.auborddulit.tasknorris.ui.about

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.Outfit
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.ui.main.LICENSE_URL
import io.github.auborddulit.tasknorris.ui.main.SOURCE_URL
import io.github.auborddulit.kit.base.R as KitR

/** Version installée de l'appli (« 0.1.0 », « 0.1.0-debug »), ou rien si Android ne la donne pas. */
fun appVersion(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName
} catch (_: PackageManager.NameNotFoundException) {
    null
}.orEmpty()

/**
 * « À propos », dans l'ordre du guide de style (§ 8) : icône, nom et signature ;
 * version et « Quoi de neuf » ; ce que l'appli envoie sur Internet (selon le mode) ;
 * licence, code source et auteur ; bibliothèques ; crédits.
 */
@Composable
fun AboutScreen(builtInSync: Boolean, onBack: () -> Unit, onChangelog: () -> Unit, onOpenUrl: (String) -> Unit) {
    val colors = Kit.couleurs
    val libraries = stringArrayResource(R.array.about_libraries).map { it.substringBefore('|') to it.substringAfter('|') }
    var showLibraries by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.fond)
            .statusBarsPadding(),
    ) {
        EnTeteSecondaire(titre = stringResource(KitR.string.kit_a_propos), onRetour = onBack)
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            // 1. Icône, nom et signature.
            Identity()

            // 2. Version et « Quoi de neuf ».
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                LigneReglage(
                    titre = stringResource(KitR.string.kit_version),
                    valeur = appVersion(LocalContext.current),
                )
                Separateur()
                LigneReglage(titre = stringResource(KitR.string.kit_quoi_de_neuf), onClick = onChangelog)
            }

            // 3. Ce que l'appli envoie sur Internet, selon le mode : rien en passant par
            // Agendula ; en synchro intégrée, seulement les tâches vers le serveur configuré.
            TitreSection(stringResource(KitR.string.kit_envoi_internet))
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                if (builtInSync) {
                    LigneReglage(
                        titre = stringResource(R.string.about_internet_builtin_title),
                        sousTitre = stringResource(R.string.about_internet_builtin_detail),
                    )
                } else {
                    LigneReglage(
                        titre = stringResource(R.string.about_internet_agendula_title),
                        sousTitre = stringResource(R.string.about_internet_detail),
                    )
                }
            }

            // 4 et 5. Licence, code source, auteur, puis bibliothèques (à repli).
            Spacer(Modifier.height(20.dp))
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                LigneReglage(
                    titre = stringResource(KitR.string.kit_licence),
                    valeur = stringResource(R.string.about_license_value),
                    onClick = { onOpenUrl(LICENSE_URL) },
                )
                Separateur()
                LigneReglage(
                    titre = stringResource(KitR.string.kit_code_source),
                    valeur = stringResource(R.string.about_source_value),
                    onClick = { onOpenUrl(SOURCE_URL) },
                )
                Separateur()
                LigneReglage(
                    titre = stringResource(KitR.string.kit_auteur),
                    valeur = stringResource(R.string.about_author_value),
                )
                Separateur()
                val state = stringResource(if (showLibraries) R.string.about_libraries_open else R.string.about_libraries_closed)
                LigneReglage(
                    titre = stringResource(KitR.string.kit_bibliotheques),
                    valeur = libraries.size.toString(),
                    onClick = { showLibraries = !showLibraries },
                    modifier = Modifier.semantics { stateDescription = state },
                )
                if (showLibraries) {
                    libraries.forEach { (name, license) ->
                        Separateur()
                        LigneReglage(titre = name, valeur = license)
                    }
                }
            }

            // 6. Crédits.
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOfNotNull(
                    // En synchro intégrée, les listes ne viennent pas d'Agendula : seul son code est repris.
                    R.string.about_credits_agendula.takeIf { !builtInSync },
                    R.string.about_credits_sync,
                    R.string.about_credits_outfit,
                ).forEach { credit ->
                    Text(
                        stringResource(credit),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.texteSecondaire,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** L'icône au trait, le nom en Outfit (comme l'en-tête de l'accueil) et la signature. */
@Composable
private fun Identity() {
    val colors = Kit.couleurs
    val start = stringResource(R.string.app_name_start)
    val end = stringResource(R.string.app_name_end)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painterResource(R.drawable.ic_trait),
            contentDescription = null,
            tint = colors.texte,
            modifier = Modifier.size(72.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontFamily = Outfit, fontWeight = FontWeight.Light, color = colors.texteSecondaire)) { append(start) }
                withStyle(SpanStyle(fontFamily = Outfit, fontWeight = FontWeight.Bold, color = colors.accent)) { append(end) }
            },
            fontSize = 30.sp,
            modifier = Modifier.semantics {
                contentDescription = start + end
                heading()
            },
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.signature),
            style = MaterialTheme.typography.bodyMedium,
            fontStyle = FontStyle.Italic,
            color = colors.texteSecondaire,
            textAlign = TextAlign.Center,
        )
    }
}
