package com.personal.terminal.domain.ssh

import com.personal.terminal.domain.input.PasteEncoder
import com.personal.terminal.domain.input.TerminalMouseState
import com.personal.terminal.domain.input.TerminalMouseTracker
import com.personal.terminal.domain.input.TerminalTouchRouter
import com.personal.terminal.domain.model.DecryptedCredential
import com.personal.terminal.domain.model.HostAuth
import com.personal.terminal.domain.model.HostProfile
import com.personal.terminal.domain.model.TerminalCell
import com.personal.terminal.domain.model.TerminalSize
import com.personal.terminal.domain.port.CredentialProvider
import com.personal.terminal.domain.port.SshShellConnection
import com.personal.terminal.domain.port.SshTransport
import com.personal.terminal.domain.port.TerminalSink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

private data class OutboundWrite(
    val bytes: ByteArray,
    val delayAfterMs: Long = 0L,
)

/**
 * 단일 SSH 세션의 연결·재연결·PTY 리사이즈·tmux 자동 연결·입출력 스트림을 제어한다.
 */
class SshSessionController(
    val id: String = UUID.randomUUID().toString(),
    val host: HostProfile,
    val isSavedHost: Boolean,
    val sink: TerminalSink,
    private val transport: SshTransport,
    private val credentialProvider: CredentialProvider,
    private val knownHostVerifier: KnownHostVerifier,
    private val keepAliveIntervalSec: Int,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val _status = MutableStateFlow<SessionStatus>(SessionStatus.Connecting)
    val status: StateFlow<SessionStatus> = _status.asStateFlow()

    private val _hostKeyRequest = MutableStateFlow<HostKeyVerificationRequest?>(null)
    val hostKeyRequest: StateFlow<HostKeyVerificationRequest?> = _hostKeyRequest.asStateFlow()

    private val _passwordPrompt = MutableStateFlow<PasswordPromptRequest?>(null)
    val passwordPrompt: StateFlow<PasswordPromptRequest?> = _passwordPrompt.asStateFlow()

    private val mouseTracker = TerminalMouseTracker()
    private val _mouseState = MutableStateFlow(TerminalMouseState())
    val mouseState: StateFlow<TerminalMouseState> = _mouseState.asStateFlow()

    @Volatile private var activeConnection: SshShellConnection? = null
    private var connectionJob: Job? = null
    private var resizeJob: Job? = null
    private var outboundChannel = Channel<OutboundWrite>(Channel.UNLIMITED)

    init {
        sink.setOnKeyboardInput { bytes -> sendBytes(bytes) }
        sink.setOnResize { size -> schedulePtyResize(size) }
    }

    fun applyTheme(themeId: String) {
        sink.applyTheme(themeId)
    }

    fun sendBytes(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        outboundChannel.trySend(OutboundWrite(bytes))
    }

    fun sendChunks(chunks: List<ByteArray>, interChunkDelayMs: Long = 15L) {
        chunks.forEachIndexed { idx, chunk ->
            if (chunk.isNotEmpty()) {
                val delayAfter = if (idx < chunks.lastIndex) interChunkDelayMs else 0L
                outboundChannel.trySend(OutboundWrite(chunk, delayAfter))
            }
        }
    }

    fun handleTerminalTap(tapped: TerminalCell, touchCursorEnabled: Boolean) {
        if (!touchCursorEnabled) return
        val chunks = TerminalTouchRouter.encodeTap(
            tapped = tapped,
            cursor = sink.cursorPosition,
            mouseState = _mouseState.value,
        )
        if (chunks.isNotEmpty()) {
            sendChunks(chunks, interChunkDelayMs = 0L)
        }
    }

    fun handleMouseWheel(cell: TerminalCell, scrollUp: Boolean, touchCursorEnabled: Boolean) {
        if (!touchCursorEnabled) return
        val bytes = TerminalTouchRouter.encodeMouseWheel(
            cell = cell,
            scrollUp = scrollUp,
            mouseState = _mouseState.value,
        ) ?: return
        sendBytes(bytes)
    }

    fun pasteText(rawText: String, bracketedPasteSetting: Boolean) {
        val bytes = PasteEncoder.encode(
            rawText = rawText,
            bracketedPasteSetting = bracketedPasteSetting,
            terminalBracketedMode = _mouseState.value.bracketedPasteEnabled,
        )
        if (bytes.isNotEmpty()) {
            sendBytes(bytes)
        }
    }

    fun connect() {
        connectionJob?.cancel()
        connectionJob = scope.launch {
            runConnectionLoop()
        }
    }

    fun reconnect() {
        writeLocalNotice("\r\n\u001B[36m[Reconnecting to ${host.username.value}@${host.hostPortKey}...]\u001B[0m\r\n")
        disconnectTransport()
        outboundChannel = Channel(Channel.UNLIMITED)
        connect()
    }

    fun close() {
        disconnectTransport()
        outboundChannel.close()
        scope.cancel()
        sink.close()
    }

    private fun schedulePtyResize(size: TerminalSize) {
        if (size.columns <= 0 || size.rows <= 0) return
        // 핀치 줌이나 화면 회전 중 PTY 크기 변경 패킷이 연속 전송되지 않도록 PTY_RESIZE_DEBOUNCE_MS만큼 디바운스한다.
        resizeJob?.cancel()
        resizeJob = scope.launch {
            delay(PTY_RESIZE_DEBOUNCE_MS)
            val conn = activeConnection ?: return@launch
            if (!conn.isClosed) {
                runCatching { conn.resizePty(size) }
            }
        }
    }

    private suspend fun CoroutineScope.runConnectionLoop() {
        _status.value = SessionStatus.Connecting
        mouseTracker.reset()
        _mouseState.value = mouseTracker.state
        writeLocalNotice("\u001B[90mConnecting to ${host.username.value}@${host.hostPortKey}...\u001B[0m\r\n")

        try {
            val credential = resolveInitialCredential() ?: run {
                _status.value = SessionStatus.Disconnected(
                    reason = "Cancelled by user",
                    isUserCancelled = true,
                )
                writeLocalNotice("\u001B[33m[Connection cancelled]\u001B[0m\r\n")
                return
            }

            val connection = transport.openShell(
                host = host,
                credential = credential,
                initialSize = sink.currentSize.clampedForPty(),
                keepAliveIntervalSec = keepAliveIntervalSec,
                verifyHostKey = { presented ->
                    knownHostVerifier.verify(presented) { req ->
                        _hostKeyRequest.value = req
                        try {
                            req.response.await()
                        } finally {
                            _hostKeyRequest.value = null
                        }
                    }
                },
                requestInteractivePassword = { subtitle ->
                    promptPassword(title = "Authentication Required", subtitle = subtitle)
                },
            )
            activeConnection = connection
            _status.value = SessionStatus.Connected

            if (isSavedHost) {
                credentialProvider.touchHostConnected(host.id)
            }

            val writerJob = launch {
                for (item in outboundChannel) {
                    runCatching { connection.write(item.bytes) }.onFailure { return@launch }
                    if (item.delayAfterMs > 0L) {
                        delay(item.delayAfterMs)
                    }
                }
            }

            // 원격 셸 프롬프트 초기화를 STARTUP_COMMAND_DELAY_MS만큼 기다린 뒤 tmux 자동 연결 또는 시작 명령을 전송한다.
            val startupCmd = host.tmuxStartup.toShellCommand()
            if (startupCmd != null) {
                launch {
                    delay(STARTUP_COMMAND_DELAY_MS)
                    sendBytes("$startupCmd\r".toByteArray(Charsets.UTF_8))
                }
            }

            val buffer = ByteArray(READ_BUFFER_SIZE)
            while (isActive && !connection.isClosed) {
                val read = connection.read(buffer)
                if (read == -1) break
                if (read > 0) {
                    val updatedMouse = mouseTracker.feed(buffer, 0, read)
                    if (updatedMouse != _mouseState.value) {
                        _mouseState.value = updatedMouse
                    }
                    sink.writeOutput(buffer, 0, read)
                }
            }

            writerJob.cancel()
            val reason = if (connection.exitStatus != -1) {
                "Session closed (exit ${connection.exitStatus})"
            } else {
                "Connection closed"
            }
            _status.value = SessionStatus.Disconnected(reason)
            writeLocalNotice("\r\n\u001B[33m[$reason]\u001B[0m\r\n")
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (!scope.isActive) return
            val msg = t.message ?: t::class.java.simpleName
            _status.value = SessionStatus.Disconnected(msg)
            writeLocalNotice("\r\n\u001B[31m[Disconnected: $msg]\u001B[0m\r\n")
        } finally {
            disconnectTransport()
        }
    }

    private suspend fun resolveInitialCredential(): DecryptedCredential? = when (val auth = host.auth) {
        is HostAuth.SavedIdentity -> credentialProvider.resolveCredential(auth.identityId)
        HostAuth.AskOnConnect -> {
            val entered = promptPassword(
                title = "Password for ${host.label}",
                subtitle = "${host.username.value}@${host.hostPortKey}",
            )
            entered?.let { DecryptedCredential.Password(host.label, it) }
        }
    }

    private suspend fun promptPassword(title: String, subtitle: String): String? {
        val req = PasswordPromptRequest(title = title, subtitle = subtitle)
        _passwordPrompt.value = req
        return try {
            req.response.await()
        } finally {
            _passwordPrompt.value = null
        }
    }

    private fun disconnectTransport() {
        runCatching { activeConnection?.disconnect() }
        activeConnection = null
    }

    private fun writeLocalNotice(text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        sink.writeOutput(bytes, 0, bytes.size)
    }

    companion object {
        const val PTY_RESIZE_DEBOUNCE_MS = 80L
        const val STARTUP_COMMAND_DELAY_MS = 300L
        private const val READ_BUFFER_SIZE = 8192
    }
}
