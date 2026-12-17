package io.github.auborddulit.tasknorris.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ChangelogTest {

    @Test
    fun readsVersionsSectionsAndItems() {
        val markdown = """
            # Journal des changements

            Texte d'introduction.

            ## [Non publié]

            ## [0.1.0] - 2026-12-01

            ### Ajouté

            - Onglets, un par liste.
              Suite de la ligne.
              - Sous-point avec `code` et **gras**.
            - Lien vers [Agendula](https://example.org).

            [0.1.0]: https://example.org/v0.1.0
        """.trimIndent()

        assertEquals(
            listOf(
                ChangelogLine.Version("0.1.0 - 2026-12-01"),
                ChangelogLine.Section("Ajouté"),
                ChangelogLine.Item("Onglets, un par liste. Suite de la ligne.", 0),
                ChangelogLine.Item("Sous-point avec code et gras.", 1),
                ChangelogLine.Item("Lien vers Agendula.", 0),
            ),
            parseChangelog(markdown),
        )
    }

    @Test
    fun emptyTextGivesNothing() {
        assertEquals(emptyList<ChangelogLine>(), parseChangelog(""))
    }
}
