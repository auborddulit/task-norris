package io.github.auborddulit.tasknorris.ui.main

import io.github.auborddulit.tasknorris.domain.AgendulaBuild
import io.github.auborddulit.tasknorris.domain.CheckedMode
import io.github.auborddulit.tasknorris.domain.ListView
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList

/** État de l'écran principal. */
sealed interface MainUiState {
    data object Loading : MainUiState

    /** Premier lancement : rien n'est encore choisi entre la synchro intégrée et Agendula. */
    data object ChooseMode : MainUiState

    /** Aucune liste à afficher : l'écran d'accueil explique quoi faire. */
    data class Welcome(val problem: WelcomeProblem) : MainUiState

    /**
     * Les listes en onglets, et celle qui est ouverte. [build] : l'Agendula qui
     * les fournit ; nul quand elles viennent de la synchro intégrée.
     */
    data class Lists(
        val build: AgendulaBuild?,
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

    /** Synchro intégrée : aucun compte n'est configuré. */
    data object NoAccount : WelcomeProblem

    /** Synchro intégrée : il y a un compte, mais aucune de ses listes n'est synchronisée. */
    data object NoSyncedLists : WelcomeProblem

    /** Synchro intégrée : la base gardée sur le téléphone ne se lit pas. */
    data object StorageError : WelcomeProblem

    /** Vrai pour les problèmes du mode Agendula : l'accueil propose alors la synchro intégrée. */
    val isAgendulaProblem: Boolean
        get() = this !is NoAccount && this !is NoSyncedLists && this !is StorageError
}

/** Message bref affiché en bas de l'écran. */
sealed interface UserMessage {
    /** Une écriture refusée. */
    data class Error(val kind: ErrorKind) : UserMessage

    /**
     * Un élément vient d'être coché : le bandeau propose de le décocher.
     * [serial] distingue deux fois le même élément.
     */
    data class Checked(val title: String, val taskId: Long, val listId: Long, val serial: Long) : UserMessage

    /**
     * Des éléments masqués, supprimés à la fin du bandeau « Annuler ».
     * [rootIds] : ceux qu'on supprime ; [hiddenIds] : eux et leurs sous-tâches.
     * [cleared] : « Vider les cochés » ; sinon un seul élément, nommé par [title].
     * [serial] distingue deux suppressions d'un même texte.
     */
    data class Deleted(
        val title: String,
        val rootIds: Set<Long>,
        val hiddenIds: Set<Long>,
        val uncheckOnUndo: Boolean,
        val serial: Long,
        val cleared: Boolean = false,
    ) : UserMessage {
        /** Sous-tâches supprimées avec les éléments. */
        val subtaskCount: Int get() = (hiddenIds - rootIds).size
    }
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

/**
 * Une action qui demande confirmation avant d'écrire. Ce qui se défait (cocher,
 * supprimer, vider les cochés) n'en demande pas : un bandeau propose « Annuler ».
 */
sealed interface Confirmation {
    data class MoveWithSubtasks(val task: Task, val target: TaskList, val subtaskCount: Int) : Confirmation
}
