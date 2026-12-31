package io.github.auborddulit.tasknorris.ui.about

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.auborddulit.kit.Bibliotheque
import io.github.auborddulit.kit.Credit
import io.github.auborddulit.kit.EcranAPropos
import io.github.auborddulit.kit.EcranQuoiDeNeuf
import io.github.auborddulit.kit.EnvoiInternet
import io.github.auborddulit.kit.FicheAPropos
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.tasknorris.BuildConfig
import io.github.auborddulit.tasknorris.R

private const val SOURCE_URL = "https://github.com/auborddulit/task-norris"

/** Les bibliothèques de l'appli ; le kit ajoute les siennes (Compose, AndroidX, Kotlin, Outfit). */
private val LIBRARIES = listOf(
    Bibliotheque("Reorderable (Calvin Liang)", "Apache 2.0", "https://github.com/Calvin-LL/Reorderable"),
    Bibliotheque("Agendula (Jean-Luc Makiola)", "MIT", "https://codeberg.org/jlmakiola/agendula"),
    Bibliotheque("floret-core (Jean-Luc Makiola)", "Apache 2.0", "https://codeberg.org/jlmakiola/floret-core"),
    Bibliotheque("dav4jvm (bitfire web engineering)", "MPL 2.0", "https://github.com/bitfireAT/dav4jvm"),
    Bibliotheque("OkHttp, Okio (Square)", "Apache 2.0", "https://square.github.io/okhttp/"),
    Bibliotheque("dnsjava", "BSD 3-Clause", "https://github.com/dnsjava/dnsjava"),
    Bibliotheque("SLF4J API (QOS.ch)", "MIT", "https://www.slf4j.org/"),
    Bibliotheque("kotlinx.serialization", "Apache 2.0", "https://github.com/Kotlin/kotlinx.serialization"),
)

/** « À propos » : l'écran du kit, avec les textes de Task Norris. */
@Composable
fun AboutScreen(onBack: () -> Unit, onChangelog: () -> Unit) {
    FullScreen {
        EcranAPropos(
            icone = painterResource(R.drawable.ic_trait),
            debutNom = stringResource(R.string.app_name_start),
            finNom = stringResource(R.string.app_name_end),
            signature = stringResource(R.string.signature),
            fiche = FicheAPropos(
                version = BuildConfig.VERSION_NAME,
                licence = "AGPL-3.0",
                codeSource = SOURCE_URL,
                envois = listOf(
                    EnvoiInternet(
                        stringResource(R.string.about_internet_builtin_title),
                        stringResource(R.string.about_internet_builtin_detail),
                    ),
                ),
                bibliotheques = LIBRARIES,
                credits = listOf(
                    Credit("Agendula, floret-core", stringResource(R.string.about_credits_sync)),
                    Credit("Shopping List, Harry Popote", stringResource(R.string.about_credits_aisles)),
                ),
                signaler = "$SOURCE_URL/issues",
            ),
            onRetour = onBack,
            onQuoiDeNeuf = onChangelog,
        )
    }
}

/** « Quoi de neuf » : le journal livré avec l'appli (rien n'est téléchargé). */
@Composable
fun ChangelogScreen(onBack: () -> Unit) {
    FullScreen { EcranQuoiDeNeuf(onRetour = onBack) }
}

/** Le fond de l'appli, et la place des barres du téléphone. */
@Composable
private fun FullScreen(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Kit.couleurs.fond)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) { content() }
}
