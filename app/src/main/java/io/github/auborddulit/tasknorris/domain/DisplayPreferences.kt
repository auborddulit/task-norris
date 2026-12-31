package io.github.auborddulit.tasknorris.domain

/** Comment on ajoute un élément, pour toutes les listes. */
enum class AddMode {
    /** Un champ fixe en bas de la liste (par défaut). */
    Field,

    /** Un bouton + flottant qui ouvre le champ. */
    Button,
}

/** Hauteur des lignes : confort (56 dp) ou compacte (48 dp). */
enum class RowDensity { Comfortable, Compact }

/**
 * Valeur « Système » du thème comme de l'accent. Le thème et l'accent sont gardés
 * sous les clés du kit graphisme (`ModeTheme.cle`, `Accent.cle`) : « systeme »,
 * « clair », « sombre » ; « systeme », « torrent », « gentiane »…
 * Une clé de l'ancienne palette (« prune »…) est relue par `Accent.depuisCle`, qui donne l'accent qui la remplace.
 */
const val APPEARANCE_SYSTEM = "systeme"

/** Réglages d'affichage, valables pour toute l'appli. */
data class DisplayPreferences(
    val addMode: AddMode = AddMode.Field,
    val rowDensity: RowDensity = RowDensity.Comfortable,
    /** Clé du thème (`ModeTheme.cle` du kit). */
    val theme: String = APPEARANCE_SYSTEM,
    /** Clé de la couleur d'accent (`Accent.cle` du kit). */
    val accent: String = APPEARANCE_SYSTEM,
    val suggestionsEnabled: Boolean = true,
)

/**
 * Thème enregistré par Task Norris 0.1 (« Auto », « Light », « Dark ») → clé du kit
 * graphisme. Une clé du kit passe telle quelle ; une valeur absente donne « Système ».
 */
fun migrateThemeKey(stored: String?): String = when (stored) {
    null, "", "Auto" -> APPEARANCE_SYSTEM
    "Light" -> "clair"
    "Dark" -> "sombre"
    else -> stored
}

/** Vrai pour une valeur de thème enregistrée par Task Norris 0.1, à convertir. */
fun isLegacyThemeKey(stored: String?): Boolean = stored == "Auto" || stored == "Light" || stored == "Dark"
