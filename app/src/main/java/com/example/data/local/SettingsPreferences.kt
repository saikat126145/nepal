package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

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
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            language = prefs[Keys.LANGUAGE] ?: "bn",
            googleClientId = prefs[Keys.GOOGLE_CLIENT_ID]?.takeIf { it.isNotBlank() } ?: DEFAULT_GOOGLE_CLIENT_ID,
            signedInEmail = prefs[Keys.SIGNED_IN_EMAIL] ?: "",
            signedInName = prefs[Keys.SIGNED_IN_NAME] ?: "",
            driveAuthorized = prefs[Keys.DRIVE_AUTHORIZED] ?: false,
            autoDriveBackup = prefs[Keys.AUTO_DRIVE_BACKUP] ?: true,
            lastDriveBackupMillis = prefs[Keys.LAST_DRIVE_BACKUP] ?: 0L,
            hasSeededDemo = prefs[Keys.HAS_SEEDED_DEMO] ?: false,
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
}
