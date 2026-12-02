package com.personal.terminal.adapter.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface HostDao {
    @Query("SELECT * FROM hosts ORDER BY COALESCE(lastConnectedAt, 0) DESC, label ASC")
    fun observeAll(): Flow<List<HostRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(host: HostRow)

    @Query("UPDATE hosts SET lastConnectedAt = :timestamp WHERE id = :id")
    suspend fun touchLastConnected(id: String, timestamp: Long)

    @Query("DELETE FROM hosts WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface IdentityDao {
    @Query("SELECT * FROM identities ORDER BY createdAt DESC, label ASC")
    fun observeAll(): Flow<List<IdentityRow>>

    @Query("SELECT * FROM identities WHERE id = :id")
    suspend fun getById(id: String): IdentityRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(identity: IdentityRow)

    @Query("DELETE FROM identities WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface KnownHostDao {
    @Query("SELECT * FROM known_hosts ORDER BY trustedAt DESC")
    fun observeAll(): Flow<List<KnownHostRow>>

    @Query("SELECT * FROM known_hosts WHERE hostPortKey = :hostPortKey")
    suspend fun getByHostPort(hostPortKey: String): KnownHostRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(knownHost: KnownHostRow)

    @Query("DELETE FROM known_hosts WHERE hostPortKey = :hostPortKey")
    suspend fun deleteByKey(hostPortKey: String)
}

@Dao
interface ExtraKeyDao {
    @Query("SELECT * FROM extra_keys ORDER BY orderIndex ASC")
    fun observeAll(): Flow<List<ExtraKeyRow>>

    @Query("SELECT * FROM extra_keys ORDER BY orderIndex ASC")
    suspend fun getAllOnce(): List<ExtraKeyRow>

    @Query("SELECT COUNT(*) FROM extra_keys")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM extra_keys WHERE barMode != :currentMode")
    suspend fun countOutdatedRows(currentMode: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ExtraKeyRow>)

    @Query("DELETE FROM extra_keys")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(items: List<ExtraKeyRow>) {
        deleteAll()
        upsertAll(items)
    }
}
