package com.personal.terminal.domain.ssh

import com.personal.terminal.domain.model.KnownHostRecord
import com.personal.terminal.domain.port.KnownHostStore
import com.personal.terminal.domain.port.PresentedHostKey

/**
 * Known Hosts 정책(TOFU 신뢰 및 키 불일치 시 MITM 차단)을 프레임워크와 분리해 수행한다.
 */
class KnownHostVerifier(
    private val store: KnownHostStore,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun verify(
        presented: PresentedHostKey,
        promptUser: suspend (HostKeyVerificationRequest) -> HostKeyDecision,
    ): Boolean {
        val existing = store.get(presented.hostPortKey)
        if (existing != null && existing.publicKeyBase64 == presented.publicKeyBase64) {
            return true
        }

        val request = HostKeyVerificationRequest(
            hostPortKey = presented.hostPortKey,
            keyAlgorithm = presented.keyAlgorithm,
            fingerprintSha256 = presented.fingerprintSha256,
            publicKeyBase64 = presented.publicKeyBase64,
            isMismatch = existing != null,
            previousFingerprint = existing?.fingerprintSha256,
        )
        val decision = promptUser(request)
        if (decision != HostKeyDecision.TRUST) {
            return false
        }

        store.save(
            KnownHostRecord(
                hostPortKey = presented.hostPortKey,
                keyAlgorithm = presented.keyAlgorithm,
                fingerprintSha256 = presented.fingerprintSha256,
                publicKeyBase64 = presented.publicKeyBase64,
                trustedAt = clock(),
            ),
        )
        return true
    }
}
