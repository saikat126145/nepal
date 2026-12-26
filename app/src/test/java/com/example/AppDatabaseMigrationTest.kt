package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.LedgerEntry
import com.example.data.model.LedgerJsonCodec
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
    fun `migrates version 1 database to version 3 preserving rows`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migrate_v1_to_v3.db"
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
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
            .build()

        try {
            val entries = db.ledgerDao().observeAllEntries().first()
            assertEquals(1, entries.size)
            assertEquals("Tea", entries[0].name)
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `migrates version 2 database to version 3 keeping active rows only`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migrate_v2_to_v3.db"
        context.deleteDatabase(dbName)

        openRawDb(context, dbName).use { raw ->
            raw.execSQL(
                "CREATE TABLE IF NOT EXISTS `ledger_entries` (" +
                    "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, " +
                    "`amount` REAL NOT NULL, `date` TEXT NOT NULL, `note` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `deletedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
            )
            raw.execSQL(
                "INSERT INTO `ledger_entries` VALUES ('a1', 'Rice', 'expense', 50.0, '2026-12-26', '', 1000, 0, 0)"
            )
            raw.execSQL(
                "INSERT INTO `ledger_entries` VALUES ('t1', 'OldTrash', 'expense', 10.0, '2026-12-26', '', 900, 1, 1500)"
            )
            raw.version = 2
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
            .build()

        try {
            val entries = db.ledgerDao().observeAllEntries().first()
            assertEquals(1, entries.size)
            assertEquals("a1", entries[0].id)
            assertEquals("Rice", entries[0].name)
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `recovers cleanly from higher schema version downgrade`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_downgrade_v4_to_v3.db"
        context.deleteDatabase(dbName)

        openRawDb(context, dbName).use { raw ->
            raw.execSQL(
                "CREATE TABLE IF NOT EXISTS `ledger_entries` (" +
                    "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, " +
                    "`amount` REAL NOT NULL, `date` TEXT NOT NULL, `note` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
            )
            raw.version = 4
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
            .build()
        try {
            val entries = db.ledgerDao().observeAllEntries().first()
            assertTrue(entries.isEmpty())
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `mergeAndSerialize preserves deleted backup entries while adding and updating local entries`() {
        val existingBackup = LedgerJsonCodec.toJson(
            listOf(
                LedgerEntry(id = "e1", name = "DeletedLocally", type = "expense", amount = 100.0, date = "2026-12-20", createdAt = 100),
                LedgerEntry(id = "e2", name = "EditedOld", type = "income", amount = 200.0, date = "2026-12-21", createdAt = 200),
            )
        )
        val localEntries = listOf(
            LedgerEntry(id = "e2", name = "EditedNew", type = "income", amount = 350.0, date = "2026-12-21", createdAt = 200),
            LedgerEntry(id = "e3", name = "BrandNew", type = "expense", amount = 50.0, date = "2026-12-26", createdAt = 300),
        )

        val mergedJson = LedgerJsonCodec.mergeAndSerialize(existingBackup, localEntries)
        val parsed = LedgerJsonCodec.parseBackup(mergedJson).entries.associateBy { it.id }

        assertEquals(3, parsed.size)
        assertEquals("DeletedLocally", parsed["e1"]?.name)
        assertEquals("EditedNew", parsed["e2"]?.name)
        assertEquals(350.0, parsed["e2"]?.amount ?: 0.0, 0.001)
        assertEquals("BrandNew", parsed["e3"]?.name)
    }

    @Test
    fun `parseBackup flattens legacy v2 recycleBin entries directly into restored list`() {
        val legacyV2Json = """
            {
              "schemaVersion": 2,
              "updatedAt": 1700000000000,
              "entries": [
                { "id": "a1", "name": "Active", "type": "income", "amount": 500, "date": "2026-12-26", "note": "", "createdAt": 200 }
              ],
              "recycleBin": [
                { "id": "t1", "name": "TrashedOld", "type": "expense", "amount": 75, "date": "2026-12-25", "note": "", "createdAt": 100, "isDeleted": true, "deletedAt": 300 }
              ]
            }
        """.trimIndent()

        val parsed = LedgerJsonCodec.parseBackup(legacyV2Json).entries.associateBy { it.id }
        assertEquals(2, parsed.size)
        assertEquals("Active", parsed["a1"]?.name)
        assertEquals("TrashedOld", parsed["t1"]?.name)
    }
}
