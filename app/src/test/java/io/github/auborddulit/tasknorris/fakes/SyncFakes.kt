package io.github.auborddulit.tasknorris.fakes

import io.github.auborddulit.tasknorris.data.sync.SecretCipher
import io.github.auborddulit.tasknorris.data.sync.SyncScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Base64

/**
 * Chiffrement de test : réversible, et dont le résultat ne contient pas le mot
 * de passe en clair. Le vrai (Keystore Android) n'existe pas hors d'un téléphone.
 */
class FakeSecretCipher : SecretCipher {
    /** Faux quand le « Keystore » refuse de chiffrer. */
    var working = true

    override fun encrypt(plain: String): String? =
        if (working) PREFIX + Base64.getEncoder().encodeToString(plain.reversed().toByteArray()) else null

    override fun decrypt(stored: String?): SecretCipher.Secret = when {
        stored == null -> SecretCipher.Secret.Absent
        !working || !stored.startsWith(PREFIX) -> SecretCipher.Secret.Unrecoverable("clé de test indisponible")
        else -> SecretCipher.Secret.Present(String(Base64.getDecoder().decode(stored.removePrefix(PREFIX))).reversed())
    }

    private companion object {
        const val PREFIX = "test1:"
    }
}

/** Planification de test : note ce qui a été demandé, ne lance rien. */
class FakeSyncScheduler : SyncScheduler {
    var syncNowCount = 0
    var pushSoonCount = 0
    var periodicMinutes: Int? = null
    var cancelled = false

    override val running = MutableStateFlow(false)

    override fun syncNow() {
        syncNowCount++
    }

    override fun pushSoon() {
        pushSoonCount++
    }

    override fun setPeriodic(minutes: Int, intervalChanged: Boolean) {
        periodicMinutes = minutes
    }

    override fun cancelAll() {
        cancelled = true
    }
}
