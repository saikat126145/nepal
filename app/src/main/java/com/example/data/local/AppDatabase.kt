package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.LedgerEntry

@Database(entities = [LedgerEntry::class], version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val existingColumns = readColumnNames(db, "ledger_entries")
                if ("isDeleted" !in existingColumns) {
                    db.execSQL("ALTER TABLE ledger_entries ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                }
                if ("deletedAt" !in existingColumns) {
                    db.execSQL("ALTER TABLE ledger_entries ADD COLUMN deletedAt INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val existingColumns = readColumnNames(db, "ledger_entries")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `ledger_entries_new` (" +
                        "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, " +
                        "`amount` REAL NOT NULL, `date` TEXT NOT NULL, `note` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                val whereClause = if ("isDeleted" in existingColumns) " WHERE isDeleted = 0" else ""
                db.execSQL(
                    "INSERT INTO `ledger_entries_new` (`id`, `name`, `type`, `amount`, `date`, `note`, `createdAt`) " +
                        "SELECT `id`, `name`, `type`, `amount`, `date`, `note`, `createdAt` FROM `ledger_entries`$whereClause"
                )
                db.execSQL("DROP TABLE `ledger_entries`")
                db.execSQL("ALTER TABLE `ledger_entries_new` RENAME TO `ledger_entries`")
            }
        }

        private fun readColumnNames(db: SupportSQLiteDatabase, tableName: String): Set<String> {
            val cols = mutableSetOf<String>()
            db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
                val nameIndex = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIndex >= 0) {
                        cols.add(cursor.getString(nameIndex))
                    }
                }
            }
            return cols
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "nepal_babur_khata.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
