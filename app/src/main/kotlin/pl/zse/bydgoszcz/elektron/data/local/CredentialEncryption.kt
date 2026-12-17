package pl.zse.bydgoszcz.elektron.data.local

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.util.Base64
import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface CredentialCipher {
    fun encrypt(value: String, purpose: String): String
    fun decrypt(value: String, purpose: String): String
}

/** A new random IV for every value; the preference name is authenticated as AAD. */
class KeystoreCredentialCipher : CredentialCipher {
    private fun generateKey(): SecretKey {
        return KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore"
        ).apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).build())
        }.generateKey()
    }

    // KeyStore.getInstance().load() is expensive; vulcanAccount decrypts ~10 fields per emission.
    @Volatile
    private var cachedKey: SecretKey? = null

    private fun key(): SecretKey = cachedKey ?: synchronized(keyLock) {
        cachedKey ?: loadKey().also { cachedKey = it }
    }

    private fun loadKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        // A transient Keystore failure must never destroy the existing encryption key.
        // Only a confirmed permanent invalidation permits automatic replacement.
        return loadCredentialKey(
            read = { store.getKey(ALIAS, null) as? SecretKey },
            create = ::generateKey,
            delete = { store.deleteEntry(ALIAS) }
        )
    }

    private val cipher = AesGcmCredentialCipher(::key)
    override fun encrypt(value: String, purpose: String): String = retryAfterKeyLoss { cipher.encrypt(value, purpose) }
    override fun decrypt(value: String, purpose: String): String = retryAfterKeyLoss { cipher.decrypt(value, purpose) }

    /** A process that outlived a Keystore reset must reload the key instead of failing every read. */
    private inline fun <T> retryAfterKeyLoss(block: () -> T): T = try {
        block()
    } catch (e: java.security.GeneralSecurityException) {
        synchronized(keyLock) { cachedKey = null }
        block()
    }

    private companion object {
        const val ALIAS = "elektron.calendar.credentials.v1"
        val keyLock = Any()
    }
}

internal fun loadCredentialKey(read: () -> SecretKey?, create: () -> SecretKey, delete: () -> Unit): SecretKey {
    val existing = try {
        read()
    } catch (e: android.security.keystore.KeyPermanentlyInvalidatedException) {
        delete()
        return create()
    }
    return existing ?: create()
}

class AesGcmCredentialCipher(private val keyProvider: () -> SecretKey) : CredentialCipher {
    override fun encrypt(value: String, purpose: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider())
        cipher.updateAAD(purpose.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8)))
    }

    override fun decrypt(value: String, purpose: String): String {
        val bytes = Base64.getDecoder().decode(value)
        require(bytes.size >= 28) { "Nieprawidłowe zaszyfrowane poświadczenia" }
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, keyProvider(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
            cipher.updateAAD(purpose.toByteArray(Charsets.UTF_8))
            cipher.doFinal(bytes.copyOfRange(12, bytes.size)).toString(Charsets.UTF_8)
        } catch (e: Exception) {
            throw java.security.GeneralSecurityException("Błąd odszyfrowania poświadczeń Keystore", e)
        }
    }
}

/** DataStore commits this migration atomically before exposing preferences to readers. */
class CredentialMigration(private val cipher: CredentialCipher) : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        names.any { currentData[stringPreferencesKey(it)] != null } ||
            currentData[stringPreferencesKey("encrypted_vulcan_saved_password")] != null

    override suspend fun migrate(currentData: Preferences): Preferences {
        val migrated = currentData.toMutablePreferences()
        val edu = currentData[booleanPreferencesKey("vulcan_is_eduvulcan")]
            ?: currentData[stringPreferencesKey("vulcan_rest_url")]?.contains("uczen.") ?: true
        for (name in names) {
            val oldKey = stringPreferencesKey(name)
            val value = migrated[oldKey] ?: continue
            if (name == "vulcan_saved_password") {
                // Hasło nie jest już trwale przechowywane - sesja opiera się na tokenach/ciasteczkach.
                migrated.remove(oldKey)
                continue
            }
            val target = if (edu) when (name) {
                "vulcan_token" -> "edu_student_key"
                "vulcan_cert_pem" -> "edu_domain"
                "vulcan_thumbprint" -> "edu_login"
                "vulcan_private_key_pkcs8" -> "edu_cookies"
                else -> name
            } else name
            val newKey = stringPreferencesKey("encrypted_$target")
            // Never delete plaintext until its encrypted replacement has been produced.
            migrated[newKey] = cipher.encrypt(value, newKey.name)
            migrated.remove(oldKey)
        }
        migrated.remove(stringPreferencesKey("encrypted_vulcan_saved_password"))
        return migrated
    }

    override suspend fun cleanUp() = Unit

    companion object {
        val names = listOf("calendar_url", "vulcan_token", "vulcan_symbol", "vulcan_pupil_name", "vulcan_school_name",
            "vulcan_rest_url", "vulcan_cert_pem", "vulcan_thumbprint", "vulcan_private_key_pkcs8",
            "vulcan_saved_password")
    }
}
