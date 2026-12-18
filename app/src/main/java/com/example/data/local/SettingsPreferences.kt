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
    "392378995262-qegka6uqikg7k7q3cl2iptj919fhgb48.apps.googleusercontent.com"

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
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val hasSixDigitPin = !prefs[Keys.APP_PIN_HASH].isNullOrBlank() && (prefs[Keys.PIN_LENGTH] == 6)
        AppSettings(
            language = prefs[Keys.LANGUAGE] ?: "bn",
            googleClientId = prefs[Keys.GOOGLE_CLIENT_ID]?.takeIf { it.isNotBlank() } ?: DEFAULT_GOOGLE_CLIENT_ID,
            signedInEmail = prefs[Keys.SIGNED_IN_EMAIL] ?: "",
            signedInName = prefs[Keys.SIGNED_IN_NAME] ?: "",
            driveAuthorized = prefs[Keys.DRIVE_AUTHORIZED] ?: false,
            autoDriveBackup = prefs[Keys.AUTO_DRIVE_BACKUP] ?: true,
            lastDriveBackupMillis = prefs[Keys.LAST_DRIVE_BACKUP] ?: 0L,
            hasSeededDemo = prefs[Keys.HAS_SEEDED_DEMO] ?: false,
            pinLockEnabled = (prefs[Keys.PIN_LOCK_ENABLED] ?: false) && hasSixDigitPin,
            hasPinSet = hasSixDigitPin,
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

    suspend fun markDemoSeeded() {
        context.settingsDataStore.edit { it[Keys.HAS_SEEDED_DEMO] = true }
    }

    suspend fun setPin(pin: String, enableLock: Boolean = true) {
        require(pin.length == 6 && pin.all { it.isDigit() }) { "PIN must be 6 digits" }
        val saltBytes = ByteArray(16)
        SecureRandom().nextBytes(saltBytes)
        val saltHex = saltBytes.joinToString("") { "%02x".format(it) }
        val hashHex = hashPin(saltHex, pin)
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

    suspend fun verifyPin(pin: String): Boolean {
        if (pin.length != 6 || !pin.all { it.isDigit() }) return false
        val prefs = context.settingsDataStore.data.first()
        if (prefs[Keys.PIN_LENGTH] != 6) return false
        val saltHex = prefs[Keys.APP_PIN_SALT] ?: return false
        val storedHash = prefs[Keys.APP_PIN_HASH] ?: return false
        val computedHash = hashPin(saltHex, pin)
        return MessageDigest.isEqual(
            storedHash.toByteArray(Charsets.UTF_8),
            computedHash.toByteArray(Charsets.UTF_8),
        )
    }

    private fun hashPin(saltHex: String, pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$saltHex:$pin".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
