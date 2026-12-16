package io.github.auborddulit.tasknorris.ui.main

import io.github.auborddulit.tasknorris.domain.AgendulaBuild
import io.github.auborddulit.tasknorris.domain.CheckedMode
import io.github.auborddulit.tasknorris.domain.ListView
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList

/** État de l'écran principal. */
sealed interface MainUiState {
    data object Loading : MainUiState

    /** Agendula n'est pas utilisable : l'écran d'accueil explique quoi faire. */
    data class Welcome(val problem: WelcomeProblem) : MainUiState

    /** Les listes en onglets, et celle qui est ouverte. [build] : l'Agendula qui les fournit. */
    data class Lists(
        val build: AgendulaBuild,
        val tabs: List<ListTab>,
        val selectedListId: Long,
    ) : MainUiState {
        val selectedIndex: Int get() = tabs.indexOfFirst { it.list.id == selectedListId }.coerceAtLeast(0)

        fun tab(listId: Long): ListTab? = tabs.firstOrNull { it.list.id == listId }
    }
}

/**
 * Un onglet : la liste, ce qu'elle affiche, son mode pour les cochés, et si le
 * serveur refuse les modifications. [tasks] et [history] servent aux suggestions.
 */
data class ListTab(
    val list: TaskList,
    val view: ListView,
    val readOnly: Boolean,
    val checkedMode: CheckedMode,
    val tasks: List<Task> = emptyList(),
    val history: List<String> = emptyList(),
)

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

/** Message bref affiché en bas de l'écran. */
sealed interface UserMessage {
    /** Une écriture refusée. */
    data class Error(val kind: ErrorKind) : UserMessage

    /**
     * Un élément masqué, supprimé à la fin de la barre « Annuler ».
     * [serial] distingue deux suppressions d'un même texte.
     */
    data class Deleted(
        val title: String,
        val rootIds: Set<Long>,
        val hiddenIds: Set<Long>,
        val uncheckOnUndo: Boolean,
        val serial: Long,
    ) : UserMessage
}

enum class ErrorKind {
    /** Le serveur a rendu la liste en lecture seule. */
    ReadOnlyList,

    /** Agendula refuse d'écrire : il démarre encore ou fonctionne par-dessus un autre fournisseur. */
    ExternalStorage,

    /** La permission d'écrire a été retirée. */
    WritePermissionLost,

    /** Toute autre erreur. */
    WriteFailed,
}

/** Une action qui demande confirmation avant d'écrire. */
sealed interface Confirmation {
    data class DeleteWithSubtasks(val task: Task, val subtaskCount: Int) : Confirmation

    data class MoveWithSubtasks(val task: Task, val target: TaskList, val subtaskCount: Int) : Confirmation

    data class ClearChecked(val list: TaskList, val taskIds: Set<Long>, val removesSubtasks: Boolean) : Confirmation
}
