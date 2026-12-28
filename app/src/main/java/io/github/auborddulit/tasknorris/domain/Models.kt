package io.github.auborddulit.tasknorris.domain

import io.github.auborddulit.tasknorris.domain.aisle.Aisle

/** Une liste de tâches : une collection du serveur, gardée sur le téléphone. */
data class TaskList(
    val id: Long,
    val name: String,
    /** Couleur de la liste, en ARGB. */
    val color: Int,
    /** Liste montrée par défaut. */
    val visible: Boolean,
    val accountName: String,
    /** Liste que le serveur dit en lecture seule (connu d'avance). */
    val readOnly: Boolean = false,
)

/** Une tâche, réduite à ce qu'affiche Task Norris. */
data class Task(
    val id: Long,
    val listId: Long,
    val title: String,
    /** Terminée ou annulée (`is_closed`) : affichée parmi les éléments cochés. */
    val isDone: Boolean,
    /** Ordre local, gardé sur le téléphone, absent pour les tâches arrivées de Nextcloud. */
    val sorting: Long?,
    val parentId: Long?,
    /** Tâche récurrente, ou occurrence modifiée d'une série : non modifiable ici. */
    val isRecurring: Boolean,
    /** Rayon écrit sur la tâche (`CATEGORIES`), s'il y en a un. */
    val aisle: Aisle? = null,
)
