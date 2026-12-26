package com.example.data.repository

import com.example.data.local.AppSettings
import com.example.data.local.LedgerDao
import com.example.data.local.SettingsPreferences
import com.example.data.model.LedgerEntry
import com.example.data.model.LedgerJsonCodec
import com.example.util.DateUtil
import kotlinx.coroutines.flow.Flow

class LedgerRepository(
    private val ledgerDao: LedgerDao,
    private val settingsPreferences: SettingsPreferences,
) {
    val entriesFlow: Flow<List<LedgerEntry>> = ledgerDao.observeAllEntries()
    val settingsFlow: Flow<AppSettings> = settingsPreferences.settingsFlow

    suspend fun seedInitialDataIfNeeded() {
        val snapshot = settingsPreferences.getSnapshot()
        if (!snapshot.hasSeededDemo && ledgerDao.getCount() == 0) {
            val today = DateUtil.todayIso()
            val now = System.currentTimeMillis()
            val demo = listOf(
                LedgerEntry(
                    id = "demo1",
                    name = "বাবা",
                    type = "income",
                    amount = 15000.0,
                    date = today,
                    note = "",
                    createdAt = now - 3000L,
                ),
                LedgerEntry(
                    id = "demo2",
                    name = "সবজি",
                    type = "expense",
                    amount = 250.0,
                    date = today,
                    note = "",
                    createdAt = now - 2000L,
                ),
                LedgerEntry(
                    id = "demo3",
                    name = "বাবা",
                    type = "expense",
                    amount = 500.0,
                    date = today,
                    note = "",
                    createdAt = now - 1000L,
                ),
            )
            ledgerDao.insertAll(demo)
            settingsPreferences.markDemoSeeded()
        } else if (!snapshot.hasSeededDemo) {
            settingsPreferences.markDemoSeeded()
        }
    }

    suspend fun getAllEntriesOnce(): List<LedgerEntry> = ledgerDao.getAllEntriesOnce()

    suspend fun addEntry(entry: LedgerEntry) {
        ledgerDao.insert(entry)
    }

    suspend fun updateEntry(entry: LedgerEntry) {
        ledgerDao.update(entry)
    }

    /** Removes entry directly from the local database without affecting backup JSON files. */
    suspend fun deleteEntry(id: String) {
        ledgerDao.deleteById(id)
    }

    /** Removes all entries from the local database without affecting backup JSON files. */
    suspend fun clearAllEntries() {
        ledgerDao.deleteAll()
    }

    suspend fun replaceAllFromJson(json: String): Int {
        val parsed = LedgerJsonCodec.parseBackup(json)
        ledgerDao.replaceAll(parsed.entries)
        return parsed.entries.size
    }

    /** Inserts only the user-selected entries from backup without overwriting or removing existing phone entries. */
    suspend fun restoreSelectedEntries(entries: List<LedgerEntry>): Int {
        if (entries.isEmpty()) return 0
        ledgerDao.insertAll(entries)
        return entries.size
    }

    suspend fun exportAllToJson(): String {
        val all = ledgerDao.getAllEntriesOnce()
        return LedgerJsonCodec.toJson(all)
    }

    suspend fun getSettingsSnapshot(): AppSettings = settingsPreferences.getSnapshot()

    suspend fun setLanguage(lang: String) = settingsPreferences.setLanguage(lang)

    suspend fun setGoogleClientId(clientId: String) = settingsPreferences.setGoogleClientId(clientId)

    suspend fun setSignedInAccount(email: String, name: String) =
        settingsPreferences.setSignedInAccount(email, name)

    suspend fun clearSignedInAccount() = settingsPreferences.clearSignedInAccount()

    suspend fun setDriveAuthorized(authorized: Boolean) =
        settingsPreferences.setDriveAuthorized(authorized)

    suspend fun setAutoDriveBackup(enabled: Boolean) =
        settingsPreferences.setAutoDriveBackup(enabled)

    suspend fun setLastDriveBackupMillis(millis: Long) =
        settingsPreferences.setLastDriveBackupMillis(millis)

    suspend fun setLocalBackupFolder(
        uriString: String,
        displayName: String,
        subfolderName: String,
    ) = settingsPreferences.setLocalBackupFolder(uriString, displayName, subfolderName)

    suspend fun setLastLocalBackupMillis(millis: Long) =
        settingsPreferences.setLastLocalBackupMillis(millis)

    suspend fun setPin(pin: String, enableLock: Boolean = true) =
        settingsPreferences.setPin(pin, enableLock)

    suspend fun setPinLockEnabled(enabled: Boolean) =
        settingsPreferences.setPinLockEnabled(enabled)

    suspend fun verifyPin(pin: String): Boolean =
        settingsPreferences.verifyPin(pin)

    suspend fun setFingerprintEnabled(enabled: Boolean) =
        settingsPreferences.setFingerprintEnabled(enabled)

    suspend fun setRecoverySecret(question: String, answer: String) =
        settingsPreferences.setRecoverySecret(question, answer)

    suspend fun verifyRecoverySecret(answer: String): Boolean =
        settingsPreferences.verifyRecoverySecret(answer)
}
