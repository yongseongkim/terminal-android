package com.personal.terminal.adapter.db

import com.personal.terminal.adapter.crypto.BouncyCastleSshKeyService
import com.personal.terminal.adapter.crypto.SecretCipher
import com.personal.terminal.adapter.db.RoomMappers.toDomain
import com.personal.terminal.adapter.db.RoomMappers.toRow
import com.personal.terminal.adapter.db.RoomMappers.toSummary
import com.personal.terminal.domain.input.TmuxInputEncoder
import com.personal.terminal.domain.model.AuthKind
import com.personal.terminal.domain.model.BarMode
import com.personal.terminal.domain.model.DecryptedCredential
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

    val allExtraKeys: Flow<List<ExtraKeyButton>> = extraKeyDao.observeAll().map { rows ->
        rows.mapNotNull { it.toDomain() }
    }

    fun extraKeys(mode: BarMode): Flow<List<ExtraKeyButton>> =
        extraKeyDao.observeByMode(mode.name).map { rows -> rows.mapNotNull { it.toDomain() } }

    suspend fun ensureDefaultsSeeded() = withContext(Dispatchers.IO) {
        if (extraKeyDao.count() == 0) {
            extraKeyDao.upsertAll(TmuxInputEncoder.defaultExtraKeys().map { it.toRow() })
        }
    }

    suspend fun resetExtraKeysToDefaults() = withContext(Dispatchers.IO) {
        extraKeyDao.deleteAll()
        extraKeyDao.upsertAll(TmuxInputEncoder.defaultExtraKeys().map { it.toRow() })
    }

    suspend fun upsertExtraKey(button: ExtraKeyButton) = withContext(Dispatchers.IO) {
        extraKeyDao.upsert(button.toRow())
    }

    suspend fun deleteExtraKey(id: String) = withContext(Dispatchers.IO) {
        extraKeyDao.deleteById(id)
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
