package com.personal.terminal.adapter.crypto

import com.personal.terminal.domain.model.KeyAlgorithm
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.security.Security

class BouncyCastleSshKeyServiceTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun setupProvider() {
            if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
                Security.addProvider(BouncyCastleProvider())
            }
        }
    }

    @Test
    fun generateAndInspectEd25519OpenSshKey() {
        val generated = BouncyCastleSshKeyService.generateKey(KeyAlgorithm.ED25519, comment = "test@android")
        assertTrue(generated.publicKeyOpenSsh.startsWith("ssh-ed25519 "))
        assertTrue(generated.privateKeyPem.toString(Charsets.US_ASCII).contains("BEGIN OPENSSH PRIVATE KEY"))
        assertTrue(generated.fingerprint.isNotBlank())

        val inspected = BouncyCastleSshKeyService.inspectPrivateKey(generated.privateKeyPem).getOrThrow()
        assertEquals("ED25519", inspected.algorithmName)
        assertFalse(inspected.wasEncrypted)
        assertTrue(inspected.publicKeyOpenSsh.startsWith("ssh-ed25519 "))
    }

    @Test
    fun generateAndInspectPassphraseProtectedEcdsaKey() {
        val generated = BouncyCastleSshKeyService.generateKey(
            algorithm = KeyAlgorithm.ECDSA_256,
            comment = "secure@android",
            passphrase = "my-secret-passphrase",
        )

        // 암호구문이 없거나 틀리면 복호화에 실패해야 한다.
        assertTrue(BouncyCastleSshKeyService.inspectPrivateKey(generated.privateKeyPem, passphrase = null).isFailure)
        assertTrue(BouncyCastleSshKeyService.inspectPrivateKey(generated.privateKeyPem, passphrase = "wrong").isFailure)

        // 올바른 암호구문으로는 키를 복호화해 알고리즘과 공개키를 읽어야 한다.
        val inspected = BouncyCastleSshKeyService.inspectPrivateKey(
            generated.privateKeyPem,
            passphrase = "my-secret-passphrase",
        ).getOrThrow()
        assertEquals("ECDSA", inspected.algorithmName)
        assertTrue(inspected.wasEncrypted)
        assertTrue(inspected.publicKeyOpenSsh.startsWith("ecdsa-sha2-nistp256 "))
    }
}
