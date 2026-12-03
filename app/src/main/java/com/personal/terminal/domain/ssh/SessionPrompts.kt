package com.personal.terminal.domain.ssh

import kotlinx.coroutines.CompletableDeferred

enum class HostKeyDecision {
    TRUST,
    REJECT,
}

data class HostKeyVerificationRequest(
    val hostPortKey: String,
    val keyAlgorithm: String,
    val fingerprintSha256: String,
    val publicKeyBase64: String,
    val isMismatch: Boolean,
    val previousFingerprint: String? = null,
    val response: CompletableDeferred<HostKeyDecision> = CompletableDeferred(),
)

data class PasswordPromptRequest(
    val title: String,
    val subtitle: String,
    val response: CompletableDeferred<String?> = CompletableDeferred(),
)

sealed interface SessionStatus {
    data object Connecting : SessionStatus
    data object Connected : SessionStatus
    data class Disconnected(
        val reason: String? = null,
        val isUserCancelled: Boolean = false,
    ) : SessionStatus
}
