package io.github.auborddulit.tasknorris.domain

/** Une liste de tâches d'Agendula (table `tasklists`). */
data class TaskList(
    val id: Long,
    val name: String,
    /** Couleur de la liste, en ARGB. */
    val color: Int,
    /** Liste visible dans Agendula (colonne `visible`). */
    val visible: Boolean,
    val accountName: String,
)

/** Une tâche d'Agendula (table `tasks`), réduite à ce qu'affiche Task Norris. */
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
