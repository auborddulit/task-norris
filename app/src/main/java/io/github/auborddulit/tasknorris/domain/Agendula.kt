package io.github.auborddulit.tasknorris.domain

/**
 * Une version installable d'Agendula. L'autorité et les permissions du
 * fournisseur de tâches dérivent du nom de paquet (voir
 * docs/reference/agendula-content-provider.md).
 */
data class AgendulaBuild(val packageName: String) {
    val authority: String get() = "$packageName.tasks"
    val readPermission: String get() = "$packageName.permission.READ_TASKS"
    val writePermission: String get() = "$packageName.permission.WRITE_TASKS"
    val permissions: List<String> get() = listOf(readPermission, writePermission)

    companion object {
        val RELEASE = AgendulaBuild("de.jeanlucmakiola.agendula")
        val OFFLINE = AgendulaBuild("de.jeanlucmakiola.agendula.offline")

        /** Versions reconnues, par ordre de préférence si plusieurs sont installées. */
        val KNOWN: List<AgendulaBuild> = listOf(RELEASE, OFFLINE)

        /** Première version d'Agendula qui ouvre son fournisseur de tâches aux autres applis. */
        val MIN_VERSION = Version(1, 2, 0)
    }
}

/** Ce que Task Norris sait d'Agendula sur le téléphone. */
sealed interface AgendulaStatus {
    /** Aucune version connue d'Agendula n'est installée. */
    data object NotInstalled : AgendulaStatus

    /** Agendula est installé mais antérieur à 1.2.0, ou n'expose pas son fournisseur. */
    data class TooOld(val installedVersion: String) : AgendulaStatus

    /** Agendula est prêt, mais Task Norris n'a pas encore la permission de lire et d'écrire. */
    data class PermissionMissing(val build: AgendulaBuild) : AgendulaStatus

    /** Agendula est prêt et les permissions sont accordées. */
    data class Ready(val build: AgendulaBuild) : AgendulaStatus
}

/** Trouve Agendula sur le téléphone. Implémenté par la couche data, remplaçable dans les tests. */
fun interface AgendulaLocator {
    fun status(): AgendulaStatus
}
