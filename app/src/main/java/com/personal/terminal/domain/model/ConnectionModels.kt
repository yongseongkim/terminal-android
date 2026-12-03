package com.personal.terminal.domain.model

import java.util.UUID

@JvmInline
value class Port(val value: Int) {
    init {
        require(value in MIN_PORT..MAX_PORT) { "Port must be in $MIN_PORT..$MAX_PORT" }
    }

    companion object {
        const val MIN_PORT = 1
        const val MAX_PORT = 65535
        val DEFAULT = Port(22)

        fun of(value: Int): Result<Port> =
            if (value in MIN_PORT..MAX_PORT) {
                Result.success(Port(value))
            } else {
                Result.failure(ValidationException(ValidationError.InvalidPort(value)))
            }

        fun parse(raw: String): Result<Port> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return Result.success(DEFAULT)
            val parsed = trimmed.toIntOrNull()
                ?: return Result.failure(ValidationException(ValidationError.InvalidPort(-1)))
            return of(parsed)
        }
    }
}

@JvmInline
value class HostAddress(val value: String) {
    init {
        require(value.isNotBlank()) { "HostAddress cannot be blank" }
    }

    companion object {
        fun parse(raw: String): Result<HostAddress> {
            val trimmed = raw.trim()
            return if (trimmed.isEmpty()) {
                Result.failure(ValidationException(ValidationError.BlankHostname))
            } else {
                Result.success(HostAddress(trimmed))
            }
        }
    }
}

@JvmInline
value class Username(val value: String) {
    init {
        require(value.isNotBlank()) { "Username cannot be blank" }
    }

    companion object {
        fun parse(raw: String): Result<Username> {
            val trimmed = raw.trim()
            return if (trimmed.isEmpty()) {
                Result.failure(ValidationException(ValidationError.BlankUsername))
            } else {
                Result.success(Username(trimmed))
            }
        }
    }
}

@JvmInline
value class TmuxSessionName private constructor(val value: String) {
    companion object {
        private val UNSAFE_CHARS = Regex("[^a-zA-Z0-9._-]")
        val DEFAULT = TmuxSessionName("main")

        /**
         * 셸 명령에 그대로 이어 붙이므로 영숫자·점·밑줄·하이픈 외 문자는 밑줄(_)로 치환한다.
         */
        fun fromRaw(raw: String?): TmuxSessionName {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return DEFAULT
            return TmuxSessionName(trimmed.replace(UNSAFE_CHARS, "_"))
        }
    }
}

sealed interface TmuxStartup {
    fun toShellCommand(): String?

    data object None : TmuxStartup {
        override fun toShellCommand(): String? = null
    }

    data class AutoAttach(val sessionName: TmuxSessionName = TmuxSessionName.DEFAULT) : TmuxStartup {
        override fun toShellCommand(): String = "tmux new-session -A -s ${sessionName.value}"
    }

    @ConsistentCopyVisibility
    data class CustomCommand internal constructor(val command: String) : TmuxStartup {
        override fun toShellCommand(): String = command
    }

    companion object {
        fun custom(raw: String): Result<CustomCommand> {
            val trimmed = raw.trim()
            return if (trimmed.isEmpty()) {
                Result.failure(ValidationException(ValidationError.BlankStartupCommand))
            } else {
                Result.success(CustomCommand(trimmed))
            }
        }
    }
}

data class QuickConnectTarget(
    val username: Username,
    val address: HostAddress,
    val port: Port,
) {
    fun toEphemeralHost(tmuxAutoAttach: Boolean): HostProfile = HostProfile(
        id = "quick_${UUID.randomUUID()}",
        label = "${username.value}@${address.value}",
        address = address,
        port = port,
        username = username,
        groupName = null,
        auth = HostAuth.AskOnConnect,
        tmuxStartup = if (tmuxAutoAttach) TmuxStartup.AutoAttach() else TmuxStartup.None,
        tmuxPrefixOverride = null,
        themeId = null,
        lastConnectedAt = null,
    )

    companion object {
        fun parse(raw: String): Result<QuickConnectTarget> {
            val clean = raw.trim()
            val at = clean.indexOf('@')
            if (at <= 0 || at == clean.lastIndex) {
                return Result.failure(ValidationException(ValidationError.InvalidQuickConnect(raw)))
            }
            val user = Username.parse(clean.substring(0, at)).getOrElse {
                return Result.failure(ValidationException(ValidationError.InvalidQuickConnect(raw)))
            }
            val hostPort = clean.substring(at + 1).trim()
            val colon = hostPort.lastIndexOf(':')
            return if (colon > 0 && colon < hostPort.lastIndex) {
                val address = HostAddress.parse(hostPort.substring(0, colon)).getOrElse {
                    return Result.failure(ValidationException(ValidationError.InvalidQuickConnect(raw)))
                }
                val rawPort = hostPort.substring(colon + 1)
                val portInt = rawPort.toIntOrNull()
                    ?: return Result.failure(ValidationException(ValidationError.InvalidQuickConnect(raw)))
                val port = Port.of(portInt).getOrElse { return Result.failure(it) }
                Result.success(QuickConnectTarget(user, address, port))
            } else {
                val address = HostAddress.parse(hostPort).getOrElse {
                    return Result.failure(ValidationException(ValidationError.InvalidQuickConnect(raw)))
                }
                Result.success(QuickConnectTarget(user, address, Port.DEFAULT))
            }
        }
    }
}

sealed interface HostAuth {
    data object AskOnConnect : HostAuth
    data class SavedIdentity(val identityId: String) : HostAuth
}

data class HostProfile(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val address: HostAddress,
    val port: Port = Port.DEFAULT,
    val username: Username,
    val groupName: String? = null,
    val auth: HostAuth = HostAuth.AskOnConnect,
    val tmuxStartup: TmuxStartup = TmuxStartup.AutoAttach(),
    val tmuxPrefixOverride: KeyChord? = null,
    val themeId: String? = null,
    val lastConnectedAt: Long? = null,
) {
    val hostPortKey: String get() = "${address.value}:${port.value}"
}

enum class AuthKind {
    PASSWORD,
    SSH_KEY,
}

enum class KeyAlgorithm(val displayName: String) {
    ED25519("Ed25519"),
    ECDSA_256("ECDSA 256"),
    RSA_4096("RSA 4096"),
}

data class IdentitySummary(
    val id: String,
    val label: String,
    val kind: AuthKind,
    val keyAlgorithm: String?,
    val publicKey: String?,
    val fingerprint: String?,
    val createdAt: Long,
)

sealed interface DecryptedCredential {
    data class Password(val label: String, val password: String) : DecryptedCredential
    data class SshKey(
        val label: String,
        val privateKeyBytes: ByteArray,
        val passphrase: String?,
    ) : DecryptedCredential
}

data class KnownHostRecord(
    val hostPortKey: String,
    val keyAlgorithm: String,
    val fingerprintSha256: String,
    val publicKeyBase64: String,
    val trustedAt: Long,
)

data class TerminalSize(
    val columns: Int,
    val rows: Int,
) {
    fun clampedForPty(): TerminalSize = TerminalSize(
        columns = columns.coerceAtLeast(MIN_PTY_COLS),
        rows = rows.coerceAtLeast(MIN_PTY_ROWS),
    )

    companion object {
        const val MIN_PTY_COLS = 20
        const val MIN_PTY_ROWS = 10
        val DEFAULT = TerminalSize(columns = 80, rows = 24)
    }
}

data class TerminalCell(
    val col: Int,
    val row: Int,
)

data class CommandSnippet(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val command: String,
    val tag: String? = null,
    val appendNewline: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    fun toPayloadBytes(execute: Boolean = appendNewline): ByteArray {
        val normalized = command.replace("\r\n", "\r").replace("\n", "\r")
        val body = if (execute && !normalized.endsWith("\r")) "$normalized\r" else normalized
        return body.toByteArray(Charsets.UTF_8)
    }

    companion object {
        fun create(
            id: String = UUID.randomUUID().toString(),
            label: String,
            command: String,
            tag: String? = null,
            appendNewline: Boolean = true,
            updatedAt: Long = System.currentTimeMillis(),
        ): Result<CommandSnippet> {
            val cleanLabel = label.trim()
            if (cleanLabel.isEmpty()) {
                return Result.failure(ValidationException(ValidationError.BlankSnippetLabel))
            }
            val cleanCommand = command.trimEnd(' ', '\t')
            if (cleanCommand.isBlank()) {
                return Result.failure(ValidationException(ValidationError.BlankSnippetCommand))
            }
            return Result.success(
                CommandSnippet(
                    id = id,
                    label = cleanLabel,
                    command = cleanCommand,
                    tag = tag?.trim()?.takeIf { it.isNotEmpty() },
                    appendNewline = appendNewline,
                    updatedAt = updatedAt,
                ),
            )
        }

        fun defaultSnippets(): List<CommandSnippet> = listOf(
            CommandSnippet(
                id = "snip_tmux_ls",
                label = "tmux sessions",
                command = "tmux ls",
                tag = "tmux",
                appendNewline = true,
                updatedAt = 4L,
            ),
            CommandSnippet(
                id = "snip_git_status",
                label = "git status",
                command = "git status -sb",
                tag = "git",
                appendNewline = true,
                updatedAt = 3L,
            ),
            CommandSnippet(
                id = "snip_disk_free",
                label = "Disk usage",
                command = "df -h",
                tag = "system",
                appendNewline = true,
                updatedAt = 2L,
            ),
            CommandSnippet(
                id = "snip_docker_ps",
                label = "docker ps",
                command = "docker ps --format \"table {{.Names}}\\t{{.Status}}\\t{{.Ports}}\"",
                tag = "docker",
                appendNewline = true,
                updatedAt = 1L,
            ),
        )
    }
}
