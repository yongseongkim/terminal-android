package com.personal.terminal.adapter.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "hosts")
data class HostRow(
    @PrimaryKey val id: String,
    val label: String,
    val hostname: String,
    val port: Int,
    val username: String,
    val groupName: String?,
    val identityId: String?,
    val tmuxMode: String,
    val tmuxSessionName: String,
    val startupCommand: String?,
    val tmuxPrefixOverride: String?,
    val themeId: String?,
    val lastConnectedAt: Long?,
)

@Entity(tableName = "identities")
data class IdentityRow(
    @PrimaryKey val id: String,
    val label: String,
    val type: String,
    val keyAlgorithm: String?,
    val publicKey: String?,
    val fingerprint: String?,
    val encryptedSecret: ByteArray,
    val secretIv: ByteArray,
    val encryptedPassphrase: ByteArray?,
    val passphraseIv: ByteArray?,
    val createdAt: Long,
)

@Entity(tableName = "known_hosts")
data class KnownHostRow(
    @PrimaryKey val hostPortKey: String,
    val keyAlgorithm: String,
    val fingerprintSha256: String,
    val publicKeyBase64: String,
    val trustedAt: Long,
)

@Entity(tableName = "extra_keys")
data class ExtraKeyRow(
    @PrimaryKey val id: String,
    val barMode: String,
    val label: String,
    val actionType: String,
    val payload: String,
    val orderIndex: Int,
    val enabled: Boolean,
)

@Entity(tableName = "snippets")
data class SnippetRow(
    @PrimaryKey val id: String,
    val label: String,
    val command: String,
    val tag: String?,
    val appendNewline: Boolean,
    val updatedAt: Long,
)
