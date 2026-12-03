package com.personal.terminal.adapter.db

import com.personal.terminal.adapter.crypto.BouncyCastleSshKeyService
import com.personal.terminal.adapter.crypto.SecretCipher
import com.personal.terminal.adapter.db.RoomMappers.toDomain
import com.personal.terminal.adapter.db.RoomMappers.toRow
import com.personal.terminal.adapter.db.RoomMappers.toSummary
import com.personal.terminal.domain.input.TmuxInputEncoder
import com.personal.terminal.domain.model.AuthKind
import com.personal.terminal.domain.model.CommandSnippet
import com.personal.terminal.domain.model.DecryptedCredential
import com.personal.terminal.domain.model.ExtraKeyAction
import com.personal.terminal.domain.model.ExtraKeyButton
import com.personal.terminal.domain.model.HostProfile
import com.personal.terminal.domain.model.IdentitySummary
import com.personal.terminal.domain.model.KeyAlgorithm
import com.personal.terminal.domain.model.KnownHostRecord
import com.personal.terminal.domain.port.CredentialProvider
import com.personal.terminal.domain.port.KnownHostStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class RoomVaultStore(
    private val hostDao: HostDao,
    private val identityDao: IdentityDao,
    private val knownHostDao: KnownHostDao,
    private val extraKeyDao: ExtraKeyDao,
    private val snippetDao: SnippetDao,
    private val cipher: SecretCipher,
) : KnownHostStore, CredentialProvider {

    val hosts: Flow<List<HostProfile>> = hostDao.observeAll().map { rows ->
        rows.mapNotNull { it.toDomain() }
    }

    val identities: Flow<List<IdentitySummary>> = identityDao.observeAll().map { rows ->
        rows.map { it.toSummary() }
    }

    val knownHosts: Flow<List<KnownHostRecord>> = knownHostDao.observeAll().map { rows ->
        rows.map { it.toDomain() }
    }

    val extraKeys: Flow<List<ExtraKeyButton>> = extraKeyDao.observeAll().map { rows ->
        rows.mapNotNull { it.toDomain() }
    }

    val snippets: Flow<List<CommandSnippet>> = snippetDao.observeAll().map { rows ->
        rows.map { it.toDomain() }
    }

    suspend fun ensureDefaultsSeeded() = withContext(Dispatchers.IO) {
        when {
            extraKeyDao.count() == 0 -> {
                extraKeyDao.upsertAll(TmuxInputEncoder.defaultExtraKeys().map { it.toRow() })
            }
            extraKeyDao.countOutdatedRows(RoomMappers.CURRENT_BAR_MODE_MARKER) > 0 -> {
                val existingRows = extraKeyDao.getAllOnce()
                val allPrevUnified = existingRows.all { it.barMode == RoomMappers.PREV_UNIFIED_MARKER }
                val merged = if (allPrevUnified) {
                    // 구버전 통합 목록(UNIFIED)이 남아 있으면 사용자 순서를 유지하고 없는 Ctrl·Alt 버튼만 목록 맨 앞에 붙인다.
                    val existing = existingRows.mapNotNull { it.toDomain() }
                    val prefixModifiers = buildList {
                        if (existing.none { it.action == ExtraKeyAction.ModifierCtrl }) {
                            add(ExtraKeyButton("key_ctrl", "Ctrl", ExtraKeyAction.ModifierCtrl, 0))
                        }
                        if (existing.none { it.action == ExtraKeyAction.ModifierAlt }) {
                            add(ExtraKeyButton("key_alt", "Alt", ExtraKeyAction.ModifierAlt, 1))
                        }
                    }
                    prefixModifiers + existing
                } else {
                    val customButtons = existingRows
                        .filter { it.id.startsWith("custom_") }
                        .mapNotNull { it.toDomain() }
                    TmuxInputEncoder.defaultExtraKeys() + customButtons
                }
                val normalized = merged.mapIndexed { index, button -> button.copy(orderIndex = index) }
                extraKeyDao.replaceAll(normalized.map { it.toRow() })
            }
        }
        if (snippetDao.count() == 0) {
            snippetDao.upsertAll(CommandSnippet.defaultSnippets().map { it.toRow() })
        }
    }

    suspend fun upsertSnippet(snippet: CommandSnippet) = withContext(Dispatchers.IO) {
        snippetDao.upsert(snippet.toRow())
    }

    suspend fun deleteSnippet(id: String) = withContext(Dispatchers.IO) {
        snippetDao.deleteById(id)
    }

    suspend fun resetExtraKeysToDefaults() = withContext(Dispatchers.IO) {
        extraKeyDao.replaceAll(TmuxInputEncoder.defaultExtraKeys().map { it.toRow() })
    }

    suspend fun replaceExtraKeys(buttons: List<ExtraKeyButton>) = withContext(Dispatchers.IO) {
        extraKeyDao.replaceAll(buttons.map { it.toRow() })
    }

    suspend fun upsertHost(host: HostProfile) = withContext(Dispatchers.IO) {
        hostDao.upsert(host.toRow())
    }

    suspend fun deleteHost(id: String) = withContext(Dispatchers.IO) {
        hostDao.deleteById(id)
    }

    suspend fun savePasswordIdentity(label: String, password: String): IdentitySummary =
        withContext(Dispatchers.IO) {
            val enc = cipher.encrypt(password.toByteArray(Charsets.UTF_8))
            val row = IdentityRow(
                id = UUID.randomUUID().toString(),
                label = label.trim(),
                type = AuthKind.PASSWORD.name,
                keyAlgorithm = null,
                publicKey = null,
                fingerprint = null,
                encryptedSecret = enc.cipherText,
                secretIv = enc.iv,
                encryptedPassphrase = null,
                passphraseIv = null,
                createdAt = System.currentTimeMillis(),
            )
            identityDao.upsert(row)
            row.toSummary()
        }

    suspend fun generateAndSaveSshKey(
        label: String,
        algorithm: KeyAlgorithm,
        passphrase: String?,
    ): Result<IdentitySummary> = withContext(Dispatchers.IO) {
        runCatching {
            val generated = BouncyCastleSshKeyService.generateKey(
                algorithm = algorithm,
                comment = "${label.trim().replace(' ', '_')}@android",
                passphrase = passphrase,
            )
            val encKey = cipher.encrypt(generated.privateKeyPem)
            val encPass = passphrase?.takeIf { it.isNotEmpty() }?.let {
                cipher.encrypt(it.toByteArray(Charsets.UTF_8))
            }
            val row = IdentityRow(
                id = UUID.randomUUID().toString(),
                label = label.trim(),
                type = AuthKind.SSH_KEY.name,
                keyAlgorithm = algorithm.displayName,
                publicKey = generated.publicKeyOpenSsh,
                fingerprint = generated.fingerprint,
                encryptedSecret = encKey.cipherText,
                secretIv = encKey.iv,
                encryptedPassphrase = encPass?.cipherText,
                passphraseIv = encPass?.iv,
                createdAt = System.currentTimeMillis(),
            )
            identityDao.upsert(row)
            row.toSummary()
        }
    }

    suspend fun importSshKey(
        label: String,
        privateKeyBytes: ByteArray,
        passphrase: String?,
    ): Result<IdentitySummary> = withContext(Dispatchers.IO) {
        BouncyCastleSshKeyService.inspectPrivateKey(privateKeyBytes, passphrase).map { info ->
            val encKey = cipher.encrypt(privateKeyBytes)
            val encPass = passphrase?.takeIf { it.isNotEmpty() }?.let {
                cipher.encrypt(it.toByteArray(Charsets.UTF_8))
            }
            val row = IdentityRow(
                id = UUID.randomUUID().toString(),
                label = label.trim(),
                type = AuthKind.SSH_KEY.name,
                keyAlgorithm = info.algorithmName,
                publicKey = info.publicKeyOpenSsh,
                fingerprint = info.fingerprint,
                encryptedSecret = encKey.cipherText,
                secretIv = encKey.iv,
                encryptedPassphrase = encPass?.cipherText,
                passphraseIv = encPass?.iv,
                createdAt = System.currentTimeMillis(),
            )
            identityDao.upsert(row)
            row.toSummary()
        }
    }

    suspend fun deleteIdentity(id: String) = withContext(Dispatchers.IO) {
        identityDao.deleteById(id)
    }

    suspend fun deleteKnownHost(hostPortKey: String) = withContext(Dispatchers.IO) {
        knownHostDao.deleteByKey(hostPortKey)
    }

    override suspend fun get(hostPortKey: String): KnownHostRecord? = withContext(Dispatchers.IO) {
        knownHostDao.getByHostPort(hostPortKey)?.toDomain()
    }

    override suspend fun save(record: KnownHostRecord) = withContext(Dispatchers.IO) {
        knownHostDao.upsert(record.toRow())
    }

    override suspend fun resolveCredential(identityId: String): DecryptedCredential? =
        withContext(Dispatchers.IO) {
            val row = identityDao.getById(identityId) ?: return@withContext null
            val secretBytes = cipher.decrypt(row.encryptedSecret, row.secretIv)
            when (runCatching { AuthKind.valueOf(row.type) }.getOrDefault(AuthKind.SSH_KEY)) {
                AuthKind.PASSWORD -> DecryptedCredential.Password(
                    label = row.label,
                    password = secretBytes.toString(Charsets.UTF_8),
                )
                AuthKind.SSH_KEY -> {
                    val pass = if (row.encryptedPassphrase != null && row.passphraseIv != null) {
                        cipher.decrypt(row.encryptedPassphrase, row.passphraseIv)
                            .toString(Charsets.UTF_8)
                    } else {
                        null
                    }
                    DecryptedCredential.SshKey(
                        label = row.label,
                        privateKeyBytes = secretBytes,
                        passphrase = pass,
                    )
                }
            }
        }

    override suspend fun touchHostConnected(hostId: String) = withContext(Dispatchers.IO) {
        hostDao.touchLastConnected(hostId, System.currentTimeMillis())
    }
}
