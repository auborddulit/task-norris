package io.github.auborddulit.tasknorris.domain

/** Une liste de tâches : une liste d'Agendula (table `tasklists`) ou une collection de la synchro intégrée. */
data class TaskList(
    val id: Long,
    val name: String,
    /** Couleur de la liste, en ARGB. */
    val color: Int,
    /** Liste visible dans Agendula (colonne `visible`). */
    val visible: Boolean,
    val accountName: String,
    /** Liste que le serveur dit en lecture seule (connu d'avance avec la synchro intégrée). */
    val readOnly: Boolean = false,
)

/** Une tâche, réduite à ce qu'affiche Task Norris. */
data class Task(
    val id: Long,
    val listId: Long,
    val title: String,
    /** Terminée ou annulée (`is_closed`) : affichée parmi les éléments cochés. */
    val isDone: Boolean,
    /** Ordre local gardé par Agendula, absent pour les tâches arrivées de Nextcloud. */
    val sorting: Long?,
    val parentId: Long?,
    /** Tâche récurrente, ou occurrence modifiée d'une série : gérée dans Agendula. */
    val isRecurring: Boolean,
)
