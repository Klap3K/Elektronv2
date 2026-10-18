package pl.zse.bydgoszcz.elektron.data.local

import org.junit.Assert.*
import org.junit.Test
import java.security.KeyStoreException
import javax.crypto.spec.SecretKeySpec

class CredentialKeyRecoveryTest {
    @Test fun temporaryReadFailurePreservesKeyAndExistingCiphertext() {
        val original = SecretKeySpec(ByteArray(16) { 7 }, "AES")
        var unavailable = false
        var deleted = false
        var created = false
        val cipher = AesGcmCredentialCipher {
            loadCredentialKey(
                read = { if (unavailable) throw KeyStoreException("temporarily locked") else original },
                create = { created = true; SecretKeySpec(ByteArray(16) { 8 }, "AES") },
                delete = { deleted = true }
            )
        }
        val encrypted = cipher.encrypt("secret", "purpose")
        unavailable = true
        assertThrows(java.security.GeneralSecurityException::class.java) { cipher.decrypt(encrypted, "purpose") }
        assertFalse(deleted)
        assertFalse(created)
        unavailable = false
        assertEquals("secret", cipher.decrypt(encrypted, "purpose"))
    }
}
