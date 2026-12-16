package io.github.auborddulit.tasknorris.data

/** Noms des tables et colonnes du fournisseur d'Agendula (contrat OpenTasks). */
internal object AgendulaContract {
    const val TASKLISTS = "tasklists"
    const val TASKS = "tasks"

    object TaskLists {
        const val ID = "_id"
        const val NAME = "list_name"
        const val COLOR = "list_color"
        const val VISIBLE = "visible"
        const val ACCOUNT_NAME = "account_name"
    }

    object Tasks {
        const val ID = "_id"
        const val LIST_ID = "list_id"
        const val TITLE = "title"
        const val STATUS = "status"
        const val IS_CLOSED = "is_closed"
        const val SORTING = "sorting"
        const val PARENT_ID = "parent_id"
        const val RRULE = "rrule"
        const val ORIGINAL_INSTANCE_ID = "original_instance_id"
        const val DELETED = "_deleted"

        const val STATUS_NEEDS_ACTION = 0
        const val STATUS_COMPLETED = 2
        const val STATUS_CANCELLED = 3
    }
}
