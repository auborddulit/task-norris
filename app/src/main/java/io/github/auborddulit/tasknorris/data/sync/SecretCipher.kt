/*
 * Adapté d'Agendula (https://codeberg.org/jlmakiola/agendula), fichier
 * app/src/full/java/de/jeanlucmakiola/agendula/data/sync/CredentialStore.kt.
 * Copyright (c) 2026 Jean-Luc Makiola. Licence MIT : texte dans NOTICE.md,
 * à la racine du dépôt.
 * SPDX-License-Identifier: MIT
 *
 * Changements pour Task Norris : le chiffrement est séparé du rangement (le
 * texte chiffré est gardé dans la base de la synchro, à côté du compte), derrière
 * une interface remplaçable dans les tests ; la clé a son propre nom.
 */
package io.github.auborddulit.tasknorris.data.sync

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Chiffre et déchiffre les mots de passe gardés sur le téléphone. */
interface SecretCipher {

    /** Ce qui a été retrouvé pour un compte. */
    sealed interface Secret {
        data class Present(val value: String) : Secret

        data object Absent : Secret

        /**
         * The ciphertext exists but can no longer be decrypted, so the only
         * recovery is to sign in again: a restored backup (Keystore keys are
         * non-exportable), a key invalidated by the system, or corruption.
         */
        data class Unrecoverable(val reason: String) : Secret
    }

    /** Le texte chiffré, ou `null` si le Keystore est inutilisable. Jamais d'exception. */
    fun encrypt(plain: String): String?

    /** Jamais d'exception : un échec veut dire « reconnecte-toi ». */
    fun decrypt(stored: String?): Secret
}

/**
 * App passwords, encrypted with a hardware-backed Keystore key:
 * `AES/GCM/NoPadding` directly (`androidx.security:security-crypto` is
 * deprecated and terminal).
 *
 * Three deliberate non-choices:
 * - `setUserAuthenticationRequired` is left at its default of `false`. Requiring
 *   a device unlock per decryption makes background sync impossible.
 * - `setUnlockedDeviceRequired` is **not** set, for the same reason.
 * - A failure to decrypt is *never* a crash. It means re-authenticate.
 *
 * Le mot de passe en clair ne quitte jamais la mémoire : il n'est ni écrit sur
 * le téléphone, ni mis dans un journal.
 */
class KeystoreSecretCipher : SecretCipher {

    override fun encrypt(plain: String): String? = try {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        // The IV travels with the ciphertext. GCM requires a unique IV per
        // encryption under the same key; letting the provider generate it is the
        // only way to be sure of that.
        val payload = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        Base64.getEncoder().encodeToString(payload)
    } catch (e: GeneralSecurityException) {
        null
    } catch (e: ProviderException) {
        // A wedged or degraded keystore: a RuntimeException that would otherwise
        // take down the account-add flow.
        null
    } catch (e: IOException) {
        null
    }

    override fun decrypt(stored: String?): SecretCipher.Secret {
        if (stored.isNullOrEmpty()) return SecretCipher.Secret.Absent
        return try {
            val payload = Base64.getDecoder().decode(stored)
            val cipher = Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, payload, 0, IV_BYTES))
            }
            SecretCipher.Secret.Present(
                String(cipher.doFinal(payload, IV_BYTES, payload.size - IV_BYTES), Charsets.UTF_8),
            )
        } catch (e: KeyPermanentlyInvalidatedException) {
            SecretCipher.Secret.Unrecoverable("the encryption key was invalidated")
        } catch (e: AEADBadTagException) {
            // Wrong key or tampered ciphertext — the restored-backup case.
            SecretCipher.Secret.Unrecoverable("the stored credential could not be decrypted")
        } catch (e: GeneralSecurityException) {
            SecretCipher.Secret.Unrecoverable("the stored credential could not be read")
        } catch (e: IllegalArgumentException) {
            // Not valid Base64 at all — a truncated or hand-edited blob.
            SecretCipher.Secret.Unrecoverable("the stored credential is malformed")
        } catch (e: ProviderException) {
            // ⚠️ AndroidKeyStore signals keystore-level failure with this — a
            // RuntimeException, so none of the catches above match it.
            SecretCipher.Secret.Unrecoverable("the device keystore is unavailable")
        } catch (e: IOException) {
            // KeyStore.load declares it.
            SecretCipher.Secret.Unrecoverable("the device keystore could not be opened")
        }
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    // Not calling setUserAuthenticationRequired /
                    // setUnlockedDeviceRequired is the point — see the class doc.
                    .build(),
            )
        }.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "tasknorris.caldav.credentials"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
