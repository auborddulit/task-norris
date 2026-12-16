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

/** Thème de l'appli : celui du système, clair ou sombre. */
enum class ThemeMode { Auto, Light, Dark }

/** Réglages d'affichage, valables pour toute l'appli. */
data class DisplayPreferences(
    val addMode: AddMode = AddMode.Field,
    val rowDensity: RowDensity = RowDensity.Comfortable,
    val theme: ThemeMode = ThemeMode.Auto,
    val suggestionsEnabled: Boolean = true,
)
