package io.github.auborddulit.tasknorris.domain

/** Les fréquences de synchro en arrière-plan proposées, en minutes ; 0 = seulement à la main. */
object SyncIntervals {
    const val MANUAL = 0
    const val DEFAULT_MINUTES = 240
    val PRESETS: List<Int> = listOf(15, 30, 60, 120, 240, 720, 1440, MANUAL)

    /** Une valeur inconnue (version future, fichier abîmé) redevient la valeur par défaut. */
    fun sanitize(minutes: Int?): Int = minutes?.takeIf { it in PRESETS } ?: DEFAULT_MINUTES
}
