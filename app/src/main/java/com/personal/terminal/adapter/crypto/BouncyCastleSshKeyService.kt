package com.personal.terminal.adapter.crypto

import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import com.personal.terminal.domain.model.KeyAlgorithm
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.util.OpenSSHPrivateKeyUtil
import org.bouncycastle.crypto.util.OpenSSHPublicKeyUtil
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.Base64

data class GeneratedKeyMaterial(
    val algorithm: KeyAlgorithm,
    val privateKeyPem: ByteArray,
    val publicKeyOpenSsh: String,
    val fingerprint: String,
)

data class ImportedKeyInfo(
    val algorithmName: String,
    val publicKeyOpenSsh: String,
    val fingerprint: String,
    val wasEncrypted: Boolean,
)

/**
 * SSH 키 생성과 가져온 개인키 검증을 담당한다.
 * Ed25519 생성은 BouncyCastle로 OpenSSH 형식을 만들고,
 * RSA·ECDSA 생성과 모든 형식의 키 로드·인증은 mwiede/jsch를 사용한다.
 */
object BouncyCastleSshKeyService {

    fun generateKey(
        algorithm: KeyAlgorithm,
        comment: String = "terminal@android",
        passphrase: String? = null,
    ): GeneratedKeyMaterial {
        if (algorithm == KeyAlgorithm.ED25519) {
            return generateEd25519OpenSsh(comment)
        }

        val (jschType, keySize) = when (algorithm) {
            KeyAlgorithm.ECDSA_256 -> KeyPair.ECDSA to 256
            KeyAlgorithm.RSA_4096 -> KeyPair.RSA to 4096
            KeyAlgorithm.ED25519 -> error("unreachable")
        }

        val jsch = JSch()
        val keyPair = KeyPair.genKeyPair(jsch, jschType, keySize)
        return try {
            val privOut = ByteArrayOutputStream()
            val passBytes = passphrase?.takeIf { it.isNotEmpty() }?.toByteArray(Charsets.UTF_8)
            if (passBytes != null) {
                keyPair.writePrivateKey(privOut, passBytes)
            } else {
                keyPair.writePrivateKey(privOut)
            }

            val pubOut = ByteArrayOutputStream()
            keyPair.writePublicKey(pubOut, comment)
            GeneratedKeyMaterial(
                algorithm = algorithm,
                privateKeyPem = privOut.toByteArray(),
                publicKeyOpenSsh = pubOut.toString(Charsets.UTF_8.name()).trim(),
                fingerprint = keyPair.getFingerPrint() ?: "",
            )
        } finally {
            keyPair.dispose()
        }
    }

    /**
     * BouncyCastle로 OpenSSH 형식의 Ed25519 키 쌍을 생성한다.
     * mwiede/jsch는 OpenSSH Ed25519 키를 로드하고 인증할 수 있지만,
     * KeyPairEdDSA.writePrivateKey 호출 시 UnsupportedOperationException을 던지므로
     * 생성 단계만 BouncyCastle에 맡긴다.
     */
    private fun generateEd25519OpenSsh(comment: String): GeneratedKeyMaterial {
        val generator = Ed25519KeyPairGenerator()
        generator.init(Ed25519KeyGenerationParameters(SecureRandom()))
        val pair = generator.generateKeyPair()
        val priv = pair.private as Ed25519PrivateKeyParameters
        val pub = pair.public as Ed25519PublicKeyParameters

        val rawOpenSshPriv = OpenSSHPrivateKeyUtil.encodePrivateKey(priv)
        val b64Priv = Base64.getMimeEncoder(70, byteArrayOf('\n'.code.toByte()))
            .encodeToString(rawOpenSshPriv)
        val pemBytes = buildString {
            append("-----BEGIN OPENSSH PRIVATE KEY-----\n")
            append(b64Priv)
            append("\n-----END OPENSSH PRIVATE KEY-----\n")
        }.toByteArray(Charsets.US_ASCII)

        val rawOpenSshPub = OpenSSHPublicKeyUtil.encodePublicKey(pub)
        val pubString = "ssh-ed25519 ${Base64.getEncoder().encodeToString(rawOpenSshPub)} $comment".trim()

        // 생성한 키를 JSch로 다시 읽어 형식 호환성을 확인하고 지문을 추출한다.
        val inspected = inspectPrivateKey(pemBytes, passphrase = null, comment = comment).getOrThrow()

        return GeneratedKeyMaterial(
            algorithm = KeyAlgorithm.ED25519,
            privateKeyPem = pemBytes,
            publicKeyOpenSsh = pubString,
            fingerprint = inspected.fingerprint,
        )
    }

    /**
     * 가져온 개인키(OpenSSH Ed25519·RSA·ECDSA 또는 PEM 형식)의 유효성과 암호구문을 검증하고,
     * 알고리즘 이름·OpenSSH 공개키·지문을 반환한다.
     */
    fun inspectPrivateKey(
        privateKeyBytes: ByteArray,
        passphrase: String? = null,
        comment: String = "imported@android",
    ): Result<ImportedKeyInfo> = runCatching {
        val jsch = JSch()
        val keyPair = KeyPair.load(jsch, privateKeyBytes, null)
        try {
            val encrypted = keyPair.isEncrypted
            if (encrypted) {
                if (passphrase.isNullOrEmpty()) {
                    throw IllegalArgumentException("Key is encrypted — enter passphrase to unlock.")
                }
                if (!keyPair.decrypt(passphrase.toByteArray(Charsets.UTF_8))) {
                    throw IllegalArgumentException("Incorrect passphrase for private key.")
                }
            }
            val algName = when (keyPair.keyType) {
                KeyPair.ED25519 -> "ED25519"
                KeyPair.RSA -> "RSA"
                KeyPair.ECDSA -> "ECDSA"
                KeyPair.ED448 -> "ED448"
                else -> "SSH_KEY"
            }
            val pubOut = ByteArrayOutputStream()
            keyPair.writePublicKey(pubOut, comment)
            ImportedKeyInfo(
                algorithmName = algName,
                publicKeyOpenSsh = pubOut.toString(Charsets.UTF_8.name()).trim(),
                fingerprint = keyPair.getFingerPrint() ?: "",
                wasEncrypted = encrypted,
            )
        } finally {
            keyPair.dispose()
        }
    }
}
