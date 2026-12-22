package io.github.auborddulit.tasknorris.domain

import kotlinx.coroutines.flow.Flow

/** Ce que l'écran principal attend de la synchro intégrée. Derrière une interface, pour les tests. */
interface BuiltInLists {
    /** Les listes gardées sur le téléphone. */
    val repository: TasksRepository

    val status: Flow<BuiltInStatus>

    /** Synchronise dès qu'il y a du réseau. */
    fun syncNow()

    /** Met en route la synchro régulière en arrière-plan, à la fréquence choisie. */
    suspend fun start()

    /** Arrête toute synchro : on passe par Agendula. Les comptes restent sur le téléphone. */
    fun stop()

    /** Le mode vient d'être enregistré : les applis qui lisent les listes partagées sont prévenues. */
    fun modeChanged() = Unit
}

/** [hasAccounts] : au moins un compte est configuré. [alert] : ce qui demande l'attention de l'utilisateur. */
data class BuiltInStatus(val hasAccounts: Boolean, val alert: SyncAlert? = null)

/** Ce que la synchro ne peut pas régler seule. Une simple panne de réseau n'en fait pas partie. */
enum class SyncAlert {
    /** Le serveur refuse le mot de passe : il faut se reconnecter. */
    SignInNeeded,

    /** Des modifications ont été abandonnées ou des tâches mises de côté : à lire dans les réglages. */
    Notices,
}

/** L'alerte à montrer pour un ensemble de comptes : la reconnexion passe avant le reste. */
fun syncAlertFor(needsSignIn: Boolean, noticeCount: Int): SyncAlert? = when {
    needsSignIn -> SyncAlert.SignInNeeded
    noticeCount > 0 -> SyncAlert.Notices
    else -> null
}
