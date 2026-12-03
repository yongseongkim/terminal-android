package com.personal.terminal.domain.port

import com.personal.terminal.domain.model.DecryptedCredential
import com.personal.terminal.domain.model.HostProfile
import com.personal.terminal.domain.model.KnownHostRecord
import com.personal.terminal.domain.model.TerminalCell
import com.personal.terminal.domain.model.TerminalSize

interface KnownHostStore {
    suspend fun get(hostPortKey: String): KnownHostRecord?
    suspend fun save(record: KnownHostRecord)
}

interface CredentialProvider {
    suspend fun resolveCredential(identityId: String): DecryptedCredential?
    suspend fun touchHostConnected(hostId: String)
}

interface TerminalSink {
    val currentSize: TerminalSize
    val cursorPosition: TerminalCell? get() = null
    fun writeOutput(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size)
    fun setOnKeyboardInput(listener: (ByteArray) -> Unit)
    fun setOnResize(listener: (TerminalSize) -> Unit)
    fun applyTheme(themeId: String)
    fun close() = Unit
}

fun interface TerminalSinkFactory {
    fun create(themeId: String): TerminalSink
}

data class PresentedHostKey(
    val hostPortKey: String,
    val keyAlgorithm: String,
    val fingerprintSha256: String,
    val publicKeyBase64: String,
)

interface SshShellConnection {
    val isClosed: Boolean
    val exitStatus: Int
    suspend fun read(buffer: ByteArray): Int
    suspend fun write(bytes: ByteArray)
    suspend fun resizePty(size: TerminalSize)
    fun disconnect()
}

interface SshTransport {
    suspend fun openShell(
        host: HostProfile,
        credential: DecryptedCredential?,
        initialSize: TerminalSize,
        keepAliveIntervalSec: Int,
        verifyHostKey: suspend (PresentedHostKey) -> Boolean,
        requestInteractivePassword: suspend (String) -> String?,
    ): SshShellConnection
}
