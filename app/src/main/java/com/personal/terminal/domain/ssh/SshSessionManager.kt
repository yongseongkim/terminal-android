package com.personal.terminal.domain.ssh

import com.personal.terminal.domain.model.HostProfile
import com.personal.terminal.domain.model.TerminalSettings
import com.personal.terminal.domain.port.CredentialProvider
import com.personal.terminal.domain.port.SshTransport
import com.personal.terminal.domain.port.TerminalSinkFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 멀티 탭 SSH 세션 목록과 현재 활성 탭을 단일 소유자로 관리한다.
 */
class SshSessionManager(
    private val transport: SshTransport,
    private val sinkFactory: TerminalSinkFactory,
    private val credentialProvider: CredentialProvider,
    private val knownHostVerifier: KnownHostVerifier,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val _sessions = MutableStateFlow<List<SshSessionController>>(emptyList())
    val sessions: StateFlow<List<SshSessionController>> = _sessions.asStateFlow()

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    var onSessionCountChanged: ((Int) -> Unit)? = null

    fun openOrFocusHost(
        host: HostProfile,
        isSavedHost: Boolean,
        settings: TerminalSettings,
        forceNewTab: Boolean = false,
    ): SshSessionController {
        if (!forceNewTab && isSavedHost) {
            val existing = _sessions.value.firstOrNull { it.host.id == host.id }
            if (existing != null) {
                _activeSessionId.value = existing.id
                if (existing.status.value is SessionStatus.Disconnected) {
                    existing.reconnect()
                }
                return existing
            }
        }

        val effectiveThemeId = host.themeId ?: settings.themeId
        val sink = sinkFactory.create(effectiveThemeId)
        val controller = SshSessionController(
            host = host,
            isSavedHost = isSavedHost,
            sink = sink,
            transport = transport,
            credentialProvider = credentialProvider,
            knownHostVerifier = knownHostVerifier,
            keepAliveIntervalSec = settings.keepAliveIntervalSec,
            ioDispatcher = ioDispatcher,
        )
        _sessions.update { it + controller }
        _activeSessionId.value = controller.id
        onSessionCountChanged?.invoke(_sessions.value.size)
        controller.connect()
        return controller
    }

    fun selectSession(sessionId: String) {
        if (_sessions.value.any { it.id == sessionId }) {
            _activeSessionId.value = sessionId
        }
    }

    fun cycleSession(delta: Int) {
        val list = _sessions.value
        if (list.size <= 1) return
        val currentIdx = list.indexOfFirst { it.id == _activeSessionId.value }.coerceAtLeast(0)
        val nextIdx = (currentIdx + delta).mod(list.size)
        _activeSessionId.value = list[nextIdx].id
    }

    fun closeSession(sessionId: String) {
        val list = _sessions.value
        val target = list.firstOrNull { it.id == sessionId } ?: return
        target.close()
        val remaining = list.filterNot { it.id == sessionId }
        _sessions.value = remaining
        if (_activeSessionId.value == sessionId) {
            _activeSessionId.value = remaining.lastOrNull()?.id
        }
        onSessionCountChanged?.invoke(remaining.size)
    }

    fun closeAllSessions() {
        val hadSessions = _sessions.value.isNotEmpty()
        _sessions.value.forEach { it.close() }
        _sessions.value = emptyList()
        _activeSessionId.value = null
        if (hadSessions) {
            onSessionCountChanged?.invoke(0)
        }
    }

    fun applyGlobalTheme(themeId: String) {
        _sessions.value.forEach { session ->
            val effective = session.host.themeId ?: themeId
            session.applyTheme(effective)
        }
    }

    /**
     * 네트워크 복구·전환 시 사용자가 명시적으로 취소한 세션을 제외한 끊어진 세션을 자동 재연결한다.
     */
    fun reconnectDisconnectedSessions(): Int {
        var reconnected = 0
        _sessions.value.forEach { session ->
            val st = session.status.value
            if (st is SessionStatus.Disconnected && !st.isUserCancelled) {
                session.reconnect()
                reconnected++
            }
        }
        return reconnected
    }
}
