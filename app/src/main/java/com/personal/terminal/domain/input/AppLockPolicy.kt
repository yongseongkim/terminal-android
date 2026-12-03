package com.personal.terminal.domain.input

/**
 * 생체 인증 앱 잠금의 콜드 스타트 및 백그라운드 복귀 유예 시간 정책을 결정한다.
 */
object AppLockPolicy {

    const val GRACE_PERIOD_MS = 10_000L

    fun initialLocked(biometricEnabled: Boolean): Boolean = biometricEnabled

    fun shouldLockOnResume(
        biometricEnabled: Boolean,
        currentlyLocked: Boolean,
        backgroundedAtMs: Long?,
        nowMs: Long,
        gracePeriodMs: Long = GRACE_PERIOD_MS,
    ): Boolean {
        if (!biometricEnabled) return false
        if (currentlyLocked) return true
        val bgAt = backgroundedAtMs ?: return false
        return (nowMs - bgAt) >= gracePeriodMs
    }
}
