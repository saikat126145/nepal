package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.model.LedgerEntry
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {
    @Query("SELECT * FROM ledger_entries WHERE isDeleted = 0 ORDER BY date DESC, createdAt DESC")
    fun observeActiveEntries(): Flow<List<LedgerEntry>>

    @Query("SELECT * FROM ledger_entries WHERE isDeleted = 1 ORDER BY deletedAt DESC, date DESC, createdAt DESC")
    fun observeTrashedEntries(): Flow<List<LedgerEntry>>

    @Query("SELECT * FROM ledger_entries ORDER BY date DESC, createdAt DESC")
    suspend fun getAllEntriesOnce(): List<LedgerEntry>

    @Query("SELECT COUNT(*) FROM ledger_entries WHERE isDeleted = 0")
    suspend fun getActiveCount(): Int

    @Query("SELECT COUNT(*) FROM ledger_entries")
    suspend fun getCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: LedgerEntry)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<LedgerEntry>)

    @Update
    suspend fun update(entry: LedgerEntry)

    @Query("UPDATE ledger_entries SET isDeleted = 1, deletedAt = :deletedAt WHERE id = :id")
    suspend fun softDeleteById(id: String, deletedAt: Long)

    @Query("UPDATE ledger_entries SET isDeleted = 1, deletedAt = :deletedAt WHERE isDeleted = 0")
    suspend fun softDeleteAllActive(deletedAt: Long)

    @Query("UPDATE ledger_entries SET isDeleted = 0, deletedAt = 0 WHERE id = :id")
    suspend fun restoreFromTrashById(id: String)

    @Query("DELETE FROM ledger_entries WHERE id = :id")
    suspend fun permanentlyDeleteById(id: String)

    @Query("DELETE FROM ledger_entries WHERE isDeleted = 1")
    suspend fun emptyTrash()

    @Query("DELETE FROM ledger_entries")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(entries: List<LedgerEntry>) {
        deleteAll()
        if (entries.isNotEmpty()) {
            insertAll(entries)
        }
    }
}
