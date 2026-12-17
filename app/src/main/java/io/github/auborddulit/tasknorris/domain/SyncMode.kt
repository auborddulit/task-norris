package io.github.auborddulit.tasknorris.domain

/**
 * Par où passent les listes : par Agendula (qui synchronise lui-même), ou par
 * la synchro intégrée à Task Norris.
 */
enum class SyncMode {
    /** Task Norris lit et écrit les tâches d'Agendula. Il n'utilise pas Internet. */
    Agendula,

    /** Task Norris garde les tâches sur le téléphone et parle lui-même au serveur CalDAV. */
    BuiltIn,
    ;

    /**
     * Les identifiants de liste de ce mode. Les deux modes ne se chevauchent pas :
     * les réglages par liste (mode des cochés, onglets, suggestions) de l'un ne
     * s'appliquent jamais aux listes de l'autre, et ne sont pas effacés par lui.
     */
    val listIds: LongRange
        get() = when (this) {
            Agendula -> Long.MIN_VALUE until FIRST_BUILT_IN_LIST_ID
            BuiltIn -> FIRST_BUILT_IN_LIST_ID..Long.MAX_VALUE
        }

    companion object {
        /** Premier identifiant d'une liste de la synchro intégrée. Agendula numérote à partir de 1. */
        const val FIRST_BUILT_IN_LIST_ID = 1_000_000_000L

        /** Tous les identifiants : le comportement d'avant les deux modes. */
        val ALL_LIST_IDS: LongRange = Long.MIN_VALUE..Long.MAX_VALUE
    }
}

/** Les fréquences de synchro en arrière-plan proposées, en minutes ; 0 = seulement à la main. */
object SyncIntervals {
    const val MANUAL = 0
    const val DEFAULT_MINUTES = 240
    val PRESETS: List<Int> = listOf(15, 30, 60, 120, 240, 720, 1440, MANUAL)

    /** Une valeur inconnue (version future, fichier abîmé) redevient la valeur par défaut. */
    fun sanitize(minutes: Int?): Int = minutes?.takeIf { it in PRESETS } ?: DEFAULT_MINUTES
}

/**
 * Mode d'une installation qui n'en a encore choisi aucun.
 *
 * Avant la synchro intégrée, il n'y avait qu'Agendula : quelqu'un qui met à jour
 * garde ce mode sans rien faire. Une installation neuve ne reçoit rien, et
 * l'appli pose la question au premier lancement.
 *
 * [hasStoredSettings] : des réglages existent déjà sur le téléphone ;
 * [installedBeforeThisVersion] : Android dit que l'appli a été mise à jour.
 */
fun initialSyncMode(hasStoredSettings: Boolean, installedBeforeThisVersion: Boolean): SyncMode? =
    if (hasStoredSettings || installedBeforeThisVersion) SyncMode.Agendula else null
