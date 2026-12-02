package com.personal.terminal.adapter.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        HostRow::class,
        IdentityRow::class,
        KnownHostRow::class,
        ExtraKeyRow::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class TerminalDatabase : RoomDatabase() {
    abstract fun hostDao(): HostDao
    abstract fun identityDao(): IdentityDao
    abstract fun knownHostDao(): KnownHostDao
    abstract fun extraKeyDao(): ExtraKeyDao

    companion object {
        fun create(context: Context): TerminalDatabase = Room.databaseBuilder(
            context.applicationContext,
            TerminalDatabase::class.java,
            "terminal_vault.db",
        )
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }
}
