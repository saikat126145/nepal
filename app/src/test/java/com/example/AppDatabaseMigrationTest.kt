package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.LedgerEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppDatabaseMigrationTest {

    private fun openRawDb(context: Context, name: String): SQLiteDatabase {
        val dbFile = context.getDatabasePath(name)
        dbFile.parentFile?.mkdirs()
        return SQLiteDatabase.openOrCreateDatabase(dbFile, null)
    }

    @Test
    fun `migrates version 1 database to version 2 preserving rows`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migrate_v1_to_v2.db"
        context.deleteDatabase(dbName)

        openRawDb(context, dbName).use { raw ->
            raw.execSQL(
                "CREATE TABLE IF NOT EXISTS `ledger_entries` (" +
                    "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, " +
                    "`amount` REAL NOT NULL, `date` TEXT NOT NULL, `note` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
            )
            raw.execSQL(
                "INSERT INTO `ledger_entries` (`id`, `name`, `type`, `amount`, `date`, `note`, `createdAt`) " +
                    "VALUES ('row1', 'Tea', 'expense', 20.0, '2026-12-26', 'Morning', 1000)"
            )
            raw.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            raw.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES(42, 'old_hash')")
            raw.version = 1
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
            .build()

        try {
            val active = db.ledgerDao().observeActiveEntries().first()
            assertEquals(1, active.size)
            assertEquals("Tea", active[0].name)
            assertEquals(false, active[0].isDeleted)
            assertEquals(0L, active[0].deletedAt)
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `opens existing version 2 database without crashing`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_open_v2.db"
        context.deleteDatabase(dbName)

        val dbFirst = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
            .build()
        dbFirst.ledgerDao().insert(
            LedgerEntry(id = "e1", name = "Salary", type = "income", amount = 1000.0, date = "2026-12-26")
        )
        dbFirst.close()

        val dbSecond = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
            .build()
        try {
            val active = dbSecond.ledgerDao().observeActiveEntries().first()
            assertEquals(1, active.size)
            assertEquals("Salary", active[0].name)
        } finally {
            dbSecond.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `recovers cleanly from higher schema version downgrade`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_downgrade_v3_to_v2.db"
        context.deleteDatabase(dbName)

        openRawDb(context, dbName).use { raw ->
            raw.execSQL(
                "CREATE TABLE IF NOT EXISTS `ledger_entries` (" +
                    "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, " +
                    "`amount` REAL NOT NULL, `date` TEXT NOT NULL, `note` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `deletedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
            )
            raw.version = 3
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
            .build()
        try {
            val active = db.ledgerDao().observeActiveEntries().first()
            assertTrue(active.isEmpty())
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }
}
