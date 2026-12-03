package com.personal.terminal.adapter.ssh

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import com.personal.terminal.domain.ssh.SshSessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Wi-Fi ↔ 모바일 데이터(5G/LTE) 전환이나 네트워크 복구 시 끊어진 SSH 세션을 자동으로 재연결한다.
 */
class NetworkReconnectObserver(
    context: Context,
    private val sessionManager: SshSessionManager,
    private val isAutoReconnectEnabled: suspend () -> Boolean,
    private val scope: CoroutineScope,
) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    @Volatile private var activeNetworkHandle: Long? = null
    @Volatile private var hadNetworkLoss = false
    @Volatile private var started = false
    private var reconnectJob: Job? = null

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val handle = network.networkHandle
            val previous = activeNetworkHandle
            activeNetworkHandle = handle

            // 앱 시작 직후 최초 등록 콜백은 무시하고, 실제 네트워크 전환·복구일 때만 재연결을 시도한다.
            val switchedOrRecovered = (previous != null && previous != handle) || hadNetworkLoss
            hadNetworkLoss = false
            if (switchedOrRecovered) {
                scheduleReconnectChecks()
            }
        }

        override fun onLost(network: Network) {
            if (activeNetworkHandle == network.networkHandle) {
                hadNetworkLoss = true
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        runCatching {
            connectivityManager.registerDefaultNetworkCallback(callback)
        }
    }

    private fun scheduleReconnectChecks() {
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            if (!isAutoReconnectEnabled()) return@launch
            // 인터페이스 전환 직후 라우팅 테이블이 안정되도록 INITIAL_SETTLE_DELAY_MS만큼 기다린다.
            delay(INITIAL_SETTLE_DELAY_MS)
            sessionManager.reconnectDisconnectedSessions()

            // 기존 TCP 소켓이 ECONNRESET을 감지하기까지 지연될 수 있으므로 FOLLOW_UP_DELAY_MS 뒤에 한 번 더 확인한다.
            delay(FOLLOW_UP_DELAY_MS)
            if (isAutoReconnectEnabled()) {
                sessionManager.reconnectDisconnectedSessions()
            }
        }
    }

    companion object {
        private const val INITIAL_SETTLE_DELAY_MS = 600L
        private const val FOLLOW_UP_DELAY_MS = 2_000L
    }
}
