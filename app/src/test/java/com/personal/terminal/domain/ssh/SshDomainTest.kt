package com.personal.terminal.domain.ssh

import com.personal.terminal.domain.model.DecryptedCredential
import com.personal.terminal.domain.model.HostAddress
import com.personal.terminal.domain.model.HostAuth
import com.personal.terminal.domain.model.HostProfile
import com.personal.terminal.domain.model.KnownHostRecord
import com.personal.terminal.domain.model.Port
import com.personal.terminal.domain.model.TerminalCell
import com.personal.terminal.domain.model.TerminalSettings
import com.personal.terminal.domain.model.TerminalSize
import com.personal.terminal.domain.model.TmuxSessionName
import com.personal.terminal.domain.model.TmuxStartup
import com.personal.terminal.domain.model.Username
import com.personal.terminal.domain.port.CredentialProvider
import com.personal.terminal.domain.port.KnownHostStore
import com.personal.terminal.domain.port.PresentedHostKey
import com.personal.terminal.domain.port.SshShellConnection
import com.personal.terminal.domain.port.SshTransport
import com.personal.terminal.domain.port.TerminalSink
import com.personal.terminal.domain.port.TerminalSinkFactory
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class SshDomainTest {

    @Test
    fun knownHostVerifierHandlesTofuSilentTrustAndMitmMismatch() = runTest {
        val store = InMemoryKnownHostStore()
        val verifier = KnownHostVerifier(store) { 1000L }
        val keyV1 = PresentedHostKey("dev.local:22", "ssh-ed25519", "SHA256:aaa", "BASE64_V1")
        val keyV2 = PresentedHostKey("dev.local:22", "ssh-ed25519", "SHA256:bbb", "BASE64_V2")

        // 1. 최초 접속(TOFU) 거부 시 저장하지 않고 실패해야 한다.
        var promptCount = 0
        val rejected = verifier.verify(keyV1) { req ->
            promptCount++
            assertFalse(req.isMismatch)
            assertNull(req.previousFingerprint)
            HostKeyDecision.REJECT
        }
        assertFalse(rejected)
        assertNull(store.get("dev.local:22"))

        // 2. 최초 접속 신뢰 시 저장하고 성공해야 한다.
        val trusted = verifier.verify(keyV1) { req ->
            promptCount++
            assertFalse(req.isMismatch)
            HostKeyDecision.TRUST
        }
        assertTrue(trusted)
        assertEquals("SHA256:aaa", store.get("dev.local:22")?.fingerprintSha256)

        // 3. 동일 키 재접속은 프롬프트 없이 통과해야 한다.
        val silent = verifier.verify(keyV1) { error("일치하는 키에서 프롬프트가 뜨면 안 된다") }
        assertTrue(silent)
        assertEquals(2, promptCount)

        // 4. 키 불일치(MITM) 거부 시 기존 키를 보존하고 차단해야 한다.
        val mitmRejected = verifier.verify(keyV2) { req ->
            assertTrue(req.isMismatch)
            assertEquals("SHA256:aaa", req.previousFingerprint)
            assertEquals("SHA256:bbb", req.fingerprintSha256)
            HostKeyDecision.REJECT
        }
        assertFalse(mitmRejected)
        assertEquals("SHA256:aaa", store.get("dev.local:22")?.fingerprintSha256)

        // 5. 키 불일치 명시 교체 시 새 키로 갱신해야 한다.
        val mitmReplaced = verifier.verify(keyV2) { HostKeyDecision.TRUST }
        assertTrue(mitmReplaced)
        assertEquals("SHA256:bbb", store.get("dev.local:22")?.fingerprintSha256)
    }

    @Test
    fun sessionControllerConnectsRunsTmuxAutoAttachAndDebouncesPtyResize() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fakeConn = FakeSshShellConnection()
        val fakeTransport = FakeSshTransport(fakeConn)
        val fakeSink = FakeTerminalSink()
        val creds = FakeCredentialProvider(
            mapOf("id1" to DecryptedCredential.Password("dev", "secret")),
        )
        val host = sampleHost(
            id = "h1",
            auth = HostAuth.SavedIdentity("id1"),
            tmux = TmuxStartup.AutoAttach(TmuxSessionName.fromRaw("work")),
        )

        val controller = SshSessionController(
            host = host,
            isSavedHost = true,
            sink = fakeSink,
            transport = fakeTransport,
            credentialProvider = creds,
            knownHostVerifier = KnownHostVerifier(InMemoryKnownHostStore()),
            keepAliveIntervalSec = 30,
            ioDispatcher = dispatcher,
        )

        controller.connect()
        runCurrent()
        assertEquals(SessionStatus.Connected, controller.status.value)
        assertTrue("h1" in creds.touchedHostIds)

        // 300ms 후 tmux 자동 연결 명령이 전송되어야 한다.
        advanceTimeBy(310L)
        runCurrent()
        assertTrue(fakeConn.writtenText().contains("tmux new-session -A -s work\r"))

        // 짧은 간격의 연속 리사이즈는 80ms 디바운스로 마지막 1건만 전송되어야 한다.
        fakeSink.triggerResize(TerminalSize(50, 20))
        advanceTimeBy(30L)
        fakeSink.triggerResize(TerminalSize(60, 24))
        advanceTimeBy(30L)
        fakeSink.triggerResize(TerminalSize(72, 28))
        advanceTimeBy(100L)
        runCurrent()
        assertEquals(listOf(TerminalSize(72, 28)), fakeConn.resizedTo)

        // 원격 서버 출력이 터미널 싱크로 전달되어야 한다.
        fakeConn.emitServerOutput("hello tmux")
        advanceTimeBy(20L)
        runCurrent()
        assertTrue(fakeSink.capturedOutput().contains("hello tmux"))

        // 마우스 모드가 꺼진 상태에서는 같은 줄 탭 시 좌우 방향키로 커서를 이동한다.
        fakeSink.cursorPosition = TerminalCell(col = 12, row = 4)
        controller.handleTerminalTap(TerminalCell(col = 9, row = 4), touchCursorEnabled = true)
        advanceTimeBy(20L)
        runCurrent()
        assertTrue(fakeConn.writtenText().contains("\u001B[D\u001B[D\u001B[D"))

        // 원격 앱이 SGR 마우스 모드(?1049;1000;1006h)를 켜면 탭이 SGR 클릭 시퀀스로 전송된다.
        fakeConn.emitServerOutput("\u001B[?1049;1000;1006h")
        advanceTimeBy(20L)
        runCurrent()
        assertTrue(controller.mouseState.value.mouseTrackingEnabled)
        assertTrue(controller.mouseState.value.sgrEncoding)
        controller.handleTerminalTap(TerminalCell(col = 5, row = 2), touchCursorEnabled = true)
        advanceTimeBy(20L)
        runCurrent()
        assertTrue(fakeConn.writtenText().contains("\u001B[<0;6;3M\u001B[<0;6;3m"))

        // 원격 앱이 브래킷 붙여넣기(?2004h)를 켜면 붙여넣기가 \u001B[200~...\u001B[201~로 감싸져 전송된다.
        fakeConn.emitServerOutput("\u001B[?2004h")
        advanceTimeBy(20L)
        runCurrent()
        assertTrue(controller.mouseState.value.bracketedPasteEnabled)
        controller.pasteText("line1\nline2", bracketedPasteSetting = true)
        advanceTimeBy(20L)
        runCurrent()
        assertTrue(fakeConn.writtenText().contains("\u001B[200~line1\rline2\u001B[201~"))

        controller.close()
    }

    @Test
    fun sessionManagerReconnectsDroppedSessionsOnNetworkRecoveryButSkipsUserCancelled() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val firstConn = FakeSshShellConnection()
        val secondConn = FakeSshShellConnection()
        val transport = SequentialFakeSshTransport(listOf(firstConn, secondConn))
        val manager = SshSessionManager(
            transport = transport,
            sinkFactory = TerminalSinkFactory { FakeTerminalSink() },
            credentialProvider = FakeCredentialProvider(
                mapOf("id1" to DecryptedCredential.Password("dev", "pw")),
            ),
            knownHostVerifier = KnownHostVerifier(InMemoryKnownHostStore()),
            ioDispatcher = dispatcher,
        )

        val droppedHost = sampleHost("h1", HostAuth.SavedIdentity("id1"), TmuxStartup.None)
        val cancelledHost = sampleHost("h2", HostAuth.AskOnConnect, TmuxStartup.None)
        val settings = TerminalSettings()

        val s1 = manager.openOrFocusHost(droppedHost, isSavedHost = true, settings = settings)
        val s2 = manager.openOrFocusHost(cancelledHost, isSavedHost = false, settings = settings)
        runCurrent()

        // s2는 사용자가 비밀번호 프롬프트를 취소해 종료된 상태다.
        s2.passwordPrompt.value!!.response.complete(null)
        runCurrent()
        assertTrue((s2.status.value as SessionStatus.Disconnected).isUserCancelled)

        // s1의 소켓이 네트워크 전환으로 끊어진 상황을 시뮬레이션한다.
        firstConn.disconnect()
        runCurrent()
        assertTrue(s1.status.value is SessionStatus.Disconnected)
        assertFalse((s1.status.value as SessionStatus.Disconnected).isUserCancelled)

        // 네트워크 복구 시 끊어진 s1만 재연결하고 사용자가 취소한 s2는 건드리지 않는다.
        val count = manager.reconnectDisconnectedSessions()
        runCurrent()
        assertEquals(1, count)
        assertEquals(SessionStatus.Connected, s1.status.value)
        assertEquals(2, transport.openCount)
        assertTrue((s2.status.value as SessionStatus.Disconnected).isUserCancelled)

        manager.closeAllSessions()
    }

    @Test
    fun sessionControllerCancelsCleanlyWhenPasswordPromptDismissed() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fakeTransport = FakeSshTransport(FakeSshShellConnection())
        val fakeSink = FakeTerminalSink()
        val host = sampleHost(id = "h2", auth = HostAuth.AskOnConnect, tmux = TmuxStartup.None)

        val controller = SshSessionController(
            host = host,
            isSavedHost = false,
            sink = fakeSink,
            transport = fakeTransport,
            credentialProvider = FakeCredentialProvider(emptyMap()),
            knownHostVerifier = KnownHostVerifier(InMemoryKnownHostStore()),
            keepAliveIntervalSec = 30,
            ioDispatcher = dispatcher,
        )

        controller.connect()
        runCurrent()

        val prompt = controller.passwordPrompt.value
        assertTrue(prompt != null)
        prompt!!.response.complete(null)
        runCurrent()

        assertTrue(controller.status.value is SessionStatus.Disconnected)
        assertEquals(0, fakeTransport.openCount)
        controller.close()
    }

    @Test
    fun sessionManagerDeduplicatesSavedHostsCyclesTabsAndTracksCounts() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val counts = mutableListOf<Int>()
        val manager = SshSessionManager(
            transport = FakeSshTransport(FakeSshShellConnection()),
            sinkFactory = TerminalSinkFactory { FakeTerminalSink() },
            credentialProvider = FakeCredentialProvider(
                mapOf("id1" to DecryptedCredential.Password("dev", "pw")),
            ),
            knownHostVerifier = KnownHostVerifier(InMemoryKnownHostStore()),
            ioDispatcher = dispatcher,
        ).apply {
            onSessionCountChanged = { counts += it }
        }

        val h1 = sampleHost("h1", HostAuth.SavedIdentity("id1"), TmuxStartup.None)
        val h2 = sampleHost("h2", HostAuth.SavedIdentity("id1"), TmuxStartup.None)
        val settings = TerminalSettings()

        val s1 = manager.openOrFocusHost(h1, isSavedHost = true, settings = settings)
        val s1Again = manager.openOrFocusHost(h1, isSavedHost = true, settings = settings)
        assertEquals(s1.id, s1Again.id)
        assertEquals(1, manager.sessions.value.size)

        val s2 = manager.openOrFocusHost(h2, isSavedHost = true, settings = settings)
        assertEquals(2, manager.sessions.value.size)
        assertEquals(s2.id, manager.activeSessionId.value)

        manager.cycleSession(delta = 1)
        assertEquals(s1.id, manager.activeSessionId.value)

        manager.closeSession(s1.id)
        assertEquals(1, manager.sessions.value.size)
        assertEquals(s2.id, manager.activeSessionId.value)

        manager.closeAllSessions()
        assertEquals(0, manager.sessions.value.size)
        assertNull(manager.activeSessionId.value)
        assertEquals(listOf(1, 2, 1, 0), counts)
    }

    private fun sampleHost(
        id: String,
        auth: HostAuth,
        tmux: TmuxStartup,
    ) = HostProfile(
        id = id,
        label = "Dev-$id",
        address = HostAddress("10.0.0.1"),
        port = Port.DEFAULT,
        username = Username("dev"),
        auth = auth,
        tmuxStartup = tmux,
    )
}

private class InMemoryKnownHostStore : KnownHostStore {
    private val map = LinkedHashMap<String, KnownHostRecord>()
    override suspend fun get(hostPortKey: String): KnownHostRecord? = map[hostPortKey]
    override suspend fun save(record: KnownHostRecord) {
        map[record.hostPortKey] = record
    }
}

private class FakeCredentialProvider(
    private val map: Map<String, DecryptedCredential>,
) : CredentialProvider {
    val touchedHostIds = mutableListOf<String>()
    override suspend fun resolveCredential(identityId: String): DecryptedCredential? = map[identityId]
    override suspend fun touchHostConnected(hostId: String) {
        touchedHostIds += hostId
    }
}

private class FakeTerminalSink : TerminalSink {
    override var currentSize: TerminalSize = TerminalSize.DEFAULT
    override var cursorPosition: TerminalCell? = null
    private val out = ByteArrayOutputStream()
    private var resizeListener: ((TerminalSize) -> Unit)? = null
    private var keyboardListener: ((ByteArray) -> Unit)? = null

    override fun writeOutput(bytes: ByteArray, offset: Int, length: Int) {
        out.write(bytes, offset, length)
    }

    override fun setOnKeyboardInput(listener: (ByteArray) -> Unit) {
        keyboardListener = listener
    }

    override fun setOnResize(listener: (TerminalSize) -> Unit) {
        resizeListener = listener
    }

    override fun applyTheme(themeId: String) = Unit

    fun triggerResize(size: TerminalSize) {
        currentSize = size
        resizeListener?.invoke(size)
    }

    fun capturedOutput(): String = out.toString(Charsets.UTF_8.name())
}

private class FakeSshShellConnection : SshShellConnection {
    private val incoming = Channel<ByteArray>(Channel.UNLIMITED)
    private val written = ByteArrayOutputStream()
    val resizedTo = mutableListOf<TerminalSize>()

    @Volatile override var isClosed: Boolean = false
    override val exitStatus: Int = -1

    fun emitServerOutput(text: String) {
        incoming.trySend(text.toByteArray(Charsets.UTF_8))
    }

    fun writtenText(): String = written.toString(Charsets.UTF_8.name())

    override suspend fun read(buffer: ByteArray): Int {
        val next = incoming.receiveCatching().getOrNull() ?: return -1
        val count = minOf(next.size, buffer.size)
        next.copyInto(buffer, 0, 0, count)
        return count
    }

    override suspend fun write(bytes: ByteArray) {
        written.write(bytes)
    }

    override suspend fun resizePty(size: TerminalSize) {
        resizedTo += size
    }

    override fun disconnect() {
        isClosed = true
        incoming.close()
    }
}

private class FakeSshTransport(
    private val connection: SshShellConnection,
) : SshTransport {
    var openCount = 0
    override suspend fun openShell(
        host: HostProfile,
        credential: DecryptedCredential?,
        initialSize: TerminalSize,
        keepAliveIntervalSec: Int,
        verifyHostKey: suspend (PresentedHostKey) -> Boolean,
        requestInteractivePassword: suspend (String) -> String?,
    ): SshShellConnection {
        openCount++
        return connection
    }
}

private class SequentialFakeSshTransport(
    private val connections: List<SshShellConnection>,
) : SshTransport {
    var openCount = 0
    override suspend fun openShell(
        host: HostProfile,
        credential: DecryptedCredential?,
        initialSize: TerminalSize,
        keepAliveIntervalSec: Int,
        verifyHostKey: suspend (PresentedHostKey) -> Boolean,
        requestInteractivePassword: suspend (String) -> String?,
    ): SshShellConnection {
        val conn = connections[openCount.coerceAtMost(connections.lastIndex)]
        openCount++
        return conn
    }
}
