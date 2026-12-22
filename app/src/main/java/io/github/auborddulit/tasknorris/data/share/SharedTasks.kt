package io.github.auborddulit.tasknorris.data.share

import android.content.Context
import android.net.Uri

/**
 * Ce que Task Norris montre aux autres applis (par exemple un widget d'agenda), en
 * lecture seule : les listes de la synchro intégrée et leurs éléments. En mode
 * « Passer par Agendula », il ne montre rien : ces listes se lisent déjà chez Agendula.
 *
 * Le contrat complet est décrit dans `docs/reference/fournisseur-task-norris.md`.
 */
object SharedTasks {
    const val TABLE_LISTS = "tasklists"
    const val TABLE_TASKS = "tasks"

    /** Paramètre d'adresse, répétable, pour ne lire que certaines listes : `tasks?list_id=1&list_id=2`. */
    const val PARAM_LIST_ID = "list_id"

    /** Colonnes de `tasklists`. */
    val LIST_COLUMNS = arrayOf("_id", "list_name", "list_color", "account_name", "read_only")

    /** Colonnes de `tasks`. `is_closed` vaut 1 pour un élément coché. */
    val TASK_COLUMNS = arrayOf(
        "_id", "list_id", "list_color", "title", "is_closed", "parent_id", "sorting", "is_recurring",
    )

    /** `<paquet>.tasks` : la version de test (….debug) a son propre fournisseur. */
    fun authority(context: Context) = "${context.packageName}.tasks"

    /** `<paquet>.permission.READ_TASKS`, à demander à l'utilisateur comme celle d'Agendula. */
    fun permission(context: Context) = "${context.packageName}.permission.READ_TASKS"

    fun contentUri(context: Context): Uri = Uri.parse("content://${authority(context)}")

    /** Prévient les applis qui observent le fournisseur : une liste ou un élément a changé. */
    fun notifyChange(context: Context) {
        context.contentResolver.notifyChange(contentUri(context), null)
    }
}
