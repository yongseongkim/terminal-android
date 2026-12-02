package com.personal.terminal.adapter.ssh

import android.util.Base64
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.UserInfo
import com.personal.terminal.domain.model.DecryptedCredential
import com.personal.terminal.domain.model.HostProfile
import com.personal.terminal.domain.model.TerminalSize
import com.personal.terminal.domain.port.PresentedHostKey
import com.personal.terminal.domain.port.SshShellConnection
import com.personal.terminal.domain.port.SshTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/**
 * mwiede/jsch를 도메인 SshTransport 포트에 연결하는 얇은 입출력 어댑터다.
 */
class JschSshTransport : SshTransport {

    override suspend fun openShell(
        host: HostProfile,
        credential: DecryptedCredential?,
        initialSize: TerminalSize,
        keepAliveIntervalSec: Int,
        verifyHostKey: suspend (PresentedHostKey) -> Boolean,
        requestInteractivePassword: suspend (String) -> String?,
    ): SshShellConnection = withContext(Dispatchers.IO) {
        val jsch = JSch()
        jsch.setHostKeyRepository(
            CallbackHostKeyRepository(host.hostPortKey, verifyHostKey),
        )

        var password: String? = null
        when (credential) {
            is DecryptedCredential.SshKey -> {
                val passBytes = credential.passphrase?.toByteArray(Charsets.UTF_8)
                jsch.addIdentity(credential.label, credential.privateKeyBytes, null, passBytes)
            }
            is DecryptedCredential.Password -> password = credential.password
            null -> Unit
        }

        val session = jsch.getSession(host.username.value, host.address.value, host.port.value)
        if (password != null) {
            session.setPassword(password.toByteArray(Charsets.UTF_8))
        }
        session.setConfig("StrictHostKeyChecking", "yes")
        session.setConfig("PreferredAuthentications", "publickey,keyboard-interactive,password")
        session.userInfo = InteractiveUserInfo(
            cachedPassword = password,
            fallbackSubtitle = "${host.username.value}@${host.hostPortKey}",
            requestPassword = requestInteractivePassword,
        )

        if (keepAliveIntervalSec > 0) {
            session.serverAliveInterval = keepAliveIntervalSec * 1000
            session.serverAliveCountMax = 3
        }

        try {
            session.connect(CONNECT_TIMEOUT_MS)
            val channel = session.openChannel("shell") as ChannelShell
            channel.setPty(true)
            channel.setPtyType("xterm-256color")
            channel.setPtySize(initialSize.columns, initialSize.rows, 0, 0)
            val input = channel.inputStream
            val output = channel.outputStream
            channel.connect(CHANNEL_TIMEOUT_MS)
            JschShellConnection(session, channel, input, output)
        } catch (t: Throwable) {
            runCatching { session.disconnect() }
            throw t
        }
    }

    private class JschShellConnection(
        private val session: Session,
        private val channel: ChannelShell,
        private val input: InputStream,
        private val output: OutputStream,
    ) : SshShellConnection {
        override val isClosed: Boolean get() = channel.isClosed
        override val exitStatus: Int get() = channel.exitStatus

        override suspend fun read(buffer: ByteArray): Int = withContext(Dispatchers.IO) {
            input.read(buffer)
        }

        override suspend fun write(bytes: ByteArray) = withContext(Dispatchers.IO) {
            output.write(bytes)
            output.flush()
        }

        override suspend fun resizePty(size: TerminalSize) = withContext(Dispatchers.IO) {
            if (channel.isConnected) {
                channel.setPtySize(size.columns, size.rows, 0, 0)
            }
        }

        override fun disconnect() {
            runCatching { output.close() }
            runCatching { channel.disconnect() }
            runCatching { session.disconnect() }
        }
    }

    private class CallbackHostKeyRepository(
        private val hostPortKey: String,
        private val verifyHostKey: suspend (PresentedHostKey) -> Boolean,
    ) : HostKeyRepository {
        override fun check(hostName: String, key: ByteArray): Int {
            val presented = PresentedHostKey(
                hostPortKey = hostPortKey,
                keyAlgorithm = extractKeyAlgorithm(key),
                fingerprintSha256 = computeSha256Fingerprint(key),
                publicKeyBase64 = Base64.encodeToString(key, Base64.NO_WRAP),
            )
            // JSch check()는 동기 콜백이므로 IO 스레드에서 도메인 검증 코루틴 완료를 기다린다.
            val accepted = runBlocking { verifyHostKey(presented) }
            return if (accepted) HostKeyRepository.OK else HostKeyRepository.CHANGED
        }

        override fun add(hostkey: HostKey?, ui: UserInfo?) = Unit
        override fun remove(host: String?, type: String?) = Unit
        override fun remove(host: String?, type: String?, key: ByteArray?) = Unit
        override fun getKnownHostsRepositoryID(): String = "TerminalKnownHosts"
        override fun getHostKey(): Array<HostKey> = emptyArray()
        override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
    }

    private class InteractiveUserInfo(
        private var cachedPassword: String?,
        private val fallbackSubtitle: String,
        private val requestPassword: suspend (String) -> String?,
    ) : UserInfo {
        override fun getPassphrase(): String? = null
        override fun getPassword(): String? = cachedPassword
        override fun promptPassphrase(message: String?): Boolean = false
        override fun promptYesNo(message: String?): Boolean = false
        override fun showMessage(message: String?) = Unit

        override fun promptPassword(message: String?): Boolean {
            if (cachedPassword != null) return true
            val entered = runBlocking { requestPassword(message ?: fallbackSubtitle) }
            cachedPassword = entered
            return entered != null
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val CHANNEL_TIMEOUT_MS = 10_000

        private fun computeSha256Fingerprint(key: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(key)
            val b64 = Base64.encodeToString(digest, Base64.NO_WRAP or Base64.NO_PADDING)
            return "SHA256:$b64"
        }

        private fun extractKeyAlgorithm(key: ByteArray): String = runCatching {
            // SSH 공개키 와이어 형식은 빅엔디안 uint32 길이 뒤에 ASCII 알고리즘 이름(예: "ssh-ed25519")이 온다.
            if (key.size < 4) return "ssh-key"
            val len = ((key[0].toInt() and 0xFF) shl 24) or
                ((key[1].toInt() and 0xFF) shl 16) or
                ((key[2].toInt() and 0xFF) shl 8) or
                (key[3].toInt() and 0xFF)
            if (len in 1..64 && 4 + len <= key.size) {
                String(key, 4, len, Charsets.US_ASCII)
            } else {
                "ssh-key"
            }
        }.getOrDefault("ssh-key")
    }
}
