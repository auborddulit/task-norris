package io.github.auborddulit.tasknorris.ui.main

import io.github.auborddulit.tasknorris.domain.AgendulaBuild
import io.github.auborddulit.tasknorris.domain.ListContent
import io.github.auborddulit.tasknorris.domain.TaskList

/** État de l'écran principal. */
sealed interface MainUiState {
    data object Loading : MainUiState

    /** Agendula n'est pas utilisable : l'écran d'accueil explique quoi faire. */
    data class Welcome(val problem: WelcomeProblem) : MainUiState

    /** Les listes en onglets, et celle qui est ouverte. */
    data class Lists(val tabs: List<ListTab>, val selectedListId: Long) : MainUiState {
        val selectedIndex: Int get() = tabs.indexOfFirst { it.list.id == selectedListId }.coerceAtLeast(0)
    }
}

/** Un onglet : la liste, ce qu'elle contient, et si le serveur refuse les modifications. */
data class ListTab(val list: TaskList, val content: ListContent, val readOnly: Boolean)

/** Message bref affiché en bas de l'écran après une écriture refusée. */
enum class UserMessage {
    /** Le serveur a rendu la liste en lecture seule. */
    ReadOnlyList,

    /** Agendula refuse d'écrire : il démarre encore ou fonctionne par-dessus un autre fournisseur. */
    ExternalStorage,

    /** La permission d'écrire a été retirée. */
    WritePermissionLost,

    /** Toute autre erreur. */
    WriteFailed,
}

/** Les raisons pour lesquelles Task Norris ne peut pas afficher de liste. */
sealed interface WelcomeProblem {
    data object NotInstalled : WelcomeProblem

    data class TooOld(val installedVersion: String) : WelcomeProblem

    /** [permanentlyDenied] : Android ne montre plus la demande, il faut passer par ses réglages. */
    data class PermissionMissing(val build: AgendulaBuild, val permanentlyDenied: Boolean) : WelcomeProblem

    /** Aucune liste : pas de compte dans Agendula, ou Agendula fonctionne par-dessus un autre fournisseur. */
    data class NoLists(val build: AgendulaBuild) : WelcomeProblem

    /** Le fournisseur a répondu de façon inattendue. */
    data class ProviderError(val build: AgendulaBuild) : WelcomeProblem
}
