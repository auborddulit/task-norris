package io.github.auborddulit.tasknorris.domain

/**
 * Texte envoyé par « Partager la liste » : le nom de la liste, puis une ligne
 * `- élément` par élément à faire, dans l'ordre affiché.
 */
fun shareText(listName: String, todo: List<Task>): String = buildString {
    append(listName.trim())
    todo.forEach { task ->
        append('\n')
        append("- ")
        append(task.title.lineSequence().map(String::trim).filter(String::isNotEmpty).joinToString(" "))
    }
}
