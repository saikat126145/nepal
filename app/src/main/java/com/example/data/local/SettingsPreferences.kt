package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "khata_settings"
)

const val DEFAULT_GOOGLE_CLIENT_ID =
    "392378995262-6d9g1hc0269td899nr76dkap968istrl.apps.googleusercontent.com"

data class AppSettings(
    val language: String = "bn",
    val googleClientId: String = DEFAULT_GOOGLE_CLIENT_ID,
    val signedInEmail: String = "",
    val signedInName: String = "",
    val driveAuthorized: Boolean = false,
    val autoDriveBackup: Boolean = true,
    val lastDriveBackupMillis: Long = 0L,
    val hasSeededDemo: Boolean = false,
    val pinLockEnabled: Boolean = false,
    val hasPinSet: Boolean = false,
    val fingerprintEnabled: Boolean = true,
    val recoveryQuestion: String = "",
    val hasRecoverySet: Boolean = false,
    val localBackupFolderUri: String = "",
    val localBackupFolderName: String = "",
    val localBackupSubfolderName: String = "Nepal Babur Khata Backup",
    val lastLocalBackupMillis: Long = 0L,
)

class SettingsPreferences(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val GOOGLE_CLIENT_ID = stringPreferencesKey("google_client_id")
        val SIGNED_IN_EMAIL = stringPreferencesKey("signed_in_email")
        val SIGNED_IN_NAME = stringPreferencesKey("signed_in_name")
        val DRIVE_AUTHORIZED = booleanPreferencesKey("drive_authorized")
        val AUTO_DRIVE_BACKUP = booleanPreferencesKey("auto_drive_backup")
        val LAST_DRIVE_BACKUP = longPreferencesKey("last_drive_backup")
        val HAS_SEEDED_DEMO = booleanPreferencesKey("has_seeded_demo")
        val PIN_LOCK_ENABLED = booleanPreferencesKey("pin_lock_enabled")
        val APP_PIN_HASH = stringPreferencesKey("app_pin_hash")
        val APP_PIN_SALT = stringPreferencesKey("app_pin_salt")
        val PIN_LENGTH = intPreferencesKey("pin_length")
        val FINGERPRINT_ENABLED = booleanPreferencesKey("fingerprint_enabled")
        val RECOVERY_QUESTION = stringPreferencesKey("recovery_question")
        val RECOVERY_HASH = stringPreferencesKey("recovery_hash")
        val RECOVERY_SALT = stringPreferencesKey("recovery_salt")
        val LOCAL_BACKUP_FOLDER_URI = stringPreferencesKey("local_backup_folder_uri")
        val LOCAL_BACKUP_FOLDER_NAME = stringPreferencesKey("local_backup_folder_name")
        val LOCAL_BACKUP_SUBFOLDER_NAME = stringPreferencesKey("local_backup_subfolder_name")
        val LAST_LOCAL_BACKUP = longPreferencesKey("last_local_backup")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val hasSixDigitPin = !prefs[Keys.APP_PIN_HASH].isNullOrBlank() && (prefs[Keys.PIN_LENGTH] == 6)
        val hasRecovery = !prefs[Keys.RECOVERY_HASH].isNullOrBlank()
        AppSettings(
            language = prefs[Keys.LANGUAGE] ?: "bn",
            googleClientId = DEFAULT_GOOGLE_CLIENT_ID,
            signedInEmail = prefs[Keys.SIGNED_IN_EMAIL] ?: "",
            signedInName = prefs[Keys.SIGNED_IN_NAME] ?: "",
            driveAuthorized = prefs[Keys.DRIVE_AUTHORIZED] ?: false,
            autoDriveBackup = prefs[Keys.AUTO_DRIVE_BACKUP] ?: true,
            lastDriveBackupMillis = prefs[Keys.LAST_DRIVE_BACKUP] ?: 0L,
            hasSeededDemo = prefs[Keys.HAS_SEEDED_DEMO] ?: false,
            pinLockEnabled = (prefs[Keys.PIN_LOCK_ENABLED] ?: false) && hasSixDigitPin,
            hasPinSet = hasSixDigitPin,
            fingerprintEnabled = prefs[Keys.FINGERPRINT_ENABLED] ?: true,
            recoveryQuestion = prefs[Keys.RECOVERY_QUESTION] ?: "",
            hasRecoverySet = hasRecovery,
            localBackupFolderUri = prefs[Keys.LOCAL_BACKUP_FOLDER_URI] ?: "",
            localBackupFolderName = prefs[Keys.LOCAL_BACKUP_FOLDER_NAME] ?: "",
            localBackupSubfolderName = prefs[Keys.LOCAL_BACKUP_SUBFOLDER_NAME]
                ?.takeIf { it.isNotBlank() }
                ?: "Nepal Babur Khata Backup",
            lastLocalBackupMillis = prefs[Keys.LAST_LOCAL_BACKUP] ?: 0L,
        )
    }

    suspend fun getSnapshot(): AppSettings = settingsFlow.first()

    suspend fun setLanguage(lang: String) {
        context.settingsDataStore.edit { it[Keys.LANGUAGE] = lang }
    }

    suspend fun setGoogleClientId(clientId: String) {
        context.settingsDataStore.edit { it[Keys.GOOGLE_CLIENT_ID] = clientId.trim() }
    }

    suspend fun setSignedInAccount(email: String, name: String) {
        context.settingsDataStore.edit {
            it[Keys.SIGNED_IN_EMAIL] = email
            it[Keys.SIGNED_IN_NAME] = name
        }
    }

    suspend fun clearSignedInAccount() {
        context.settingsDataStore.edit {
            it[Keys.SIGNED_IN_EMAIL] = ""
            it[Keys.SIGNED_IN_NAME] = ""
            it[Keys.DRIVE_AUTHORIZED] = false
        }
    }

    suspend fun setDriveAuthorized(authorized: Boolean) {
        context.settingsDataStore.edit { it[Keys.DRIVE_AUTHORIZED] = authorized }
    }

    suspend fun setAutoDriveBackup(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_DRIVE_BACKUP] = enabled }
    }

    suspend fun setLastDriveBackupMillis(millis: Long) {
        context.settingsDataStore.edit { it[Keys.LAST_DRIVE_BACKUP] = millis }
    }

    suspend fun setLocalBackupFolder(
        uriString: String,
        displayName: String,
        subfolderName: String,
    ) {
        context.settingsDataStore.edit {
            it[Keys.LOCAL_BACKUP_FOLDER_URI] = uriString
            it[Keys.LOCAL_BACKUP_FOLDER_NAME] = displayName
            it[Keys.LOCAL_BACKUP_SUBFOLDER_NAME] = subfolderName
        }
    }

    suspend fun setLastLocalBackupMillis(millis: Long) {
        context.settingsDataStore.edit { it[Keys.LAST_LOCAL_BACKUP] = millis }
    }

    suspend fun markDemoSeeded() {
        context.settingsDataStore.edit { it[Keys.HAS_SEEDED_DEMO] = true }
    }

    suspend fun setPin(pin: String, enableLock: Boolean = true) {
        require(pin.length == 6 && pin.all { it.isDigit() }) { "PIN must be 6 digits" }
        val saltHex = generateSaltHex()
        val hashHex = sha256Salted(saltHex, pin)
        context.settingsDataStore.edit {
            it[Keys.APP_PIN_SALT] = saltHex
            it[Keys.APP_PIN_HASH] = hashHex
            it[Keys.PIN_LENGTH] = 6
            it[Keys.PIN_LOCK_ENABLED] = enableLock
        }
    }

    suspend fun setPinLockEnabled(enabled: Boolean) {
        context.settingsDataStore.edit {
            it[Keys.PIN_LOCK_ENABLED] = enabled
        }
    }

    suspend fun setFingerprintEnabled(enabled: Boolean) {
        context.settingsDataStore.edit {
            it[Keys.FINGERPRINT_ENABLED] = enabled
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        if (pin.length != 6 || !pin.all { it.isDigit() }) return false
        val prefs = context.settingsDataStore.data.first()
        if (prefs[Keys.PIN_LENGTH] != 6) return false
        val saltHex = prefs[Keys.APP_PIN_SALT] ?: return false
        val storedHash = prefs[Keys.APP_PIN_HASH] ?: return false
        val computedHash = sha256Salted(saltHex, pin)
        return MessageDigest.isEqual(
            storedHash.toByteArray(Charsets.UTF_8),
            computedHash.toByteArray(Charsets.UTF_8),
        )
    }

    suspend fun setRecoverySecret(question: String, answer: String) {
        val cleanQuestion = question.trim()
        val cleanAnswer = answer.trim().lowercase()
        require(cleanAnswer.isNotEmpty()) { "Recovery answer/code cannot be empty" }
        val saltHex = generateSaltHex()
        val hashHex = sha256Salted(saltHex, cleanAnswer)
        context.settingsDataStore.edit {
            it[Keys.RECOVERY_QUESTION] = cleanQuestion
            it[Keys.RECOVERY_SALT] = saltHex
            it[Keys.RECOVERY_HASH] = hashHex
        }
    }

    suspend fun verifyRecoverySecret(answer: String): Boolean {
        val cleanAnswer = answer.trim().lowercase()
        if (cleanAnswer.isEmpty()) return false
        val prefs = context.settingsDataStore.data.first()
        val saltHex = prefs[Keys.RECOVERY_SALT] ?: return false
        val storedHash = prefs[Keys.RECOVERY_HASH] ?: return false
        val computedHash = sha256Salted(saltHex, cleanAnswer)
        return MessageDigest.isEqual(
            storedHash.toByteArray(Charsets.UTF_8),
            computedHash.toByteArray(Charsets.UTF_8),
        )
    }

    private fun generateSaltHex(): String {
        val saltBytes = ByteArray(16)
        SecureRandom().nextBytes(saltBytes)
        return saltBytes.joinToString("") { "%02x".format(it) }
    }

    private fun sha256Salted(saltHex: String, secret: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$saltHex:$secret".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
