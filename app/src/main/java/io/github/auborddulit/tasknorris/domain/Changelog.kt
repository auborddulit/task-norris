package io.github.auborddulit.tasknorris.domain

/** Une ligne du journal des changements, prête à afficher dans « Quoi de neuf ». */
sealed interface ChangelogLine {
    /** « 0.1.0 - 2026-12-16 », ou « Non publié ». */
    data class Version(val title: String) : ChangelogLine

    /** « Ajouté », « Modifié »… */
    data class Section(val title: String) : ChangelogLine

    /** Une puce. [level] 0 pour une puce, 1 pour une sous-puce. */
    data class Item(val text: String, val level: Int) : ChangelogLine
}

/**
 * Lit `CHANGELOG.md` (format Keep a Changelog) pour l'écran « Quoi de neuf ».
 *
 * - le texte avant la première version est ignoré ;
 * - une version sans aucun élément (« Non publié » vide) est ignorée ;
 * - une ligne en retrait qui n'est pas une puce continue la puce précédente ;
 * - les liens de fin de fichier (`[0.1.0]: https://…`) sont ignorés ;
 * - les marques Markdown courantes (`code`, **gras**, [lien](…)) sont retirées.
 */
fun parseChangelog(markdown: String): List<ChangelogLine> {
    val versions = mutableListOf<MutableList<ChangelogLine>>()
    var started = false
    for (raw in markdown.lines()) {
        val line = raw.trimEnd()
        when {
            LINK_REFERENCE.matches(line) -> continue
            line.startsWith("## ") -> {
                started = true
                versions += mutableListOf<ChangelogLine>(ChangelogLine.Version(plain(line.removePrefix("## ")).trim()))
            }
            !started || line.isBlank() -> continue
            line.startsWith("### ") -> versions.last() += ChangelogLine.Section(plain(line.removePrefix("### ")).trim())
            BULLET.matches(line) -> {
                val match = BULLET.find(line)!!
                val level = if (match.groupValues[1].length >= 2) 1 else 0
                versions.last() += ChangelogLine.Item(plain(match.groupValues[2]).trim(), level)
            }
            raw.startsWith(" ") -> {
                val current = versions.last()
                val last = current.lastOrNull()
                if (last is ChangelogLine.Item) {
                    current[current.lastIndex] = last.copy(text = last.text + " " + plain(line.trim()))
                }
            }
        }
    }
    return versions.filter { lines -> lines.any { it is ChangelogLine.Item } }.flatten()
}

private val BULLET = Regex("""^( *)[-*] +(.*)$""")
private val LINK_REFERENCE = Regex("""^\[[^]]+]: +\S+$""")
private val INLINE_LINK = Regex("""\[([^]]+)]\([^)]*\)""")

/** Retire les marques Markdown d'un texte. */
private fun plain(text: String): String = text
    .replace(INLINE_LINK) { it.groupValues[1] }
    .replace(Regex("""^\[([^]]+)]""")) { it.groupValues[1] }
    .replace("**", "")
    .replace("`", "")
