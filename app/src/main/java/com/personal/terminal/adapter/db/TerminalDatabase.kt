package com.personal.terminal.adapter.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        HostRow::class,
        IdentityRow::class,
        KnownHostRow::class,
        ExtraKeyRow::class,
        SnippetRow::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class TerminalDatabase : RoomDatabase() {
    abstract fun hostDao(): HostDao
    abstract fun identityDao(): IdentityDao
    abstract fun knownHostDao(): KnownHostDao
    abstract fun extraKeyDao(): ExtraKeyDao
    abstract fun snippetDao(): SnippetDao

    companion object {
        // 이미 저장된 호스트·키체인·Known Hosts·단축키 테이블을 유지하면서 snippets 테이블만 추가한다.
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `snippets` (
                        `id` TEXT NOT NULL,
                        `label` TEXT NOT NULL,
                        `command` TEXT NOT NULL,
                        `tag` TEXT,
                        `appendNewline` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        fun create(context: Context): TerminalDatabase = Room.databaseBuilder(
            context.applicationContext,
            TerminalDatabase::class.java,
            "terminal_vault.db",
        )
            .addMigrations(MIGRATION_2_3)
            .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
            .build()
    }
}
