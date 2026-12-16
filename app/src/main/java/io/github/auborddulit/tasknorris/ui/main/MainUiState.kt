package io.github.auborddulit.tasknorris.ui.main

import io.github.auborddulit.tasknorris.domain.AgendulaBuild
import io.github.auborddulit.tasknorris.domain.ListContent
import io.github.auborddulit.tasknorris.domain.TaskList

/** État de l'écran principal. */
sealed interface MainUiState {
    data object Loading : MainUiState

    /** Agendula n'est pas utilisable : l'écran d'accueil explique quoi faire. */
    data class Welcome(val problem: WelcomeProblem) : MainUiState

    /** Une liste à afficher. */
    data class ShowList(val list: TaskList, val content: ListContent) : MainUiState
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
