package com.example.auth

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class DriveBackupReadResult(
    val rawJson: String,
    val sourceLabel: String,
    val modifiedTimeMillis: Long,
)

data class GoogleAccountInfo(
    val email: String,
    val displayName: String,
)

sealed interface DriveAuthOutcome {
    data class Granted(val accessToken: String) : DriveAuthOutcome
    data class NeedsConsent(val pendingIntent: PendingIntent) : DriveAuthOutcome
}

data class BrowserOAuthResult(
    val account: GoogleAccountInfo,
    val accessToken: String,
)

class CredentialFallbackException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)

class GoogleDriveBackupManager {

    companion object {
        const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
        const val SCOPE_OPENID = "openid"
        const val SCOPE_EMAIL = "email"
        const val SCOPE_PROFILE = "profile"
        const val REDIRECT_URI = "com.aistudio.nepalbaburkhata.krmxvp:/oauth2redirect"
        const val DRIVE_BACKUP_FOLDER_NAME = "Nepal Babur Khata Backup"
        const val BACKUP_FILE_NAME = "nepal_babur_khata_backup.json"

        private const val GOOGLE_AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
        private const val GOOGLE_TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
        private const val GOOGLE_USERINFO_ENDPOINT = "https://www.googleapis.com/oauth2/v3/userinfo"
        private const val DRIVE_FOLDER_MIME = "application/vnd.google-apps.folder"
        private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        private const val OAUTH_PREFS = "khata_oauth_prefs"
        private const val KEY_VERIFIER = "pending_code_verifier"
        private const val KEY_STATE = "pending_oauth_state"
        private const val KEY_PENDING_CLIENT_ID = "pending_oauth_client_id"
        private const val KEY_ACCESS_TOKEN = "oauth_access_token"
        private const val KEY_REFRESH_TOKEN = "oauth_refresh_token"
        private const val KEY_EXPIRES_AT = "oauth_expires_at_ms"
        private const val KEY_TOKEN_CLIENT_ID = "oauth_token_client_id"
        private const val KEY_SCOPE_VERSION = "oauth_scope_version"
        private const val CURRENT_SCOPE_VERSION = 2 // 2 = drive.file visible folder
        private const val KEY_DRIVE_FOLDER_ID = "drive_backup_folder_id"
    }

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    // Ephemeral in-memory fallback mirrored to SharedPreferences across process restarts
    @Volatile
    private var pendingCodeVerifier: String? = null

    @Volatile
    private var pendingOAuthState: String? = null

    @Volatile
    private var pendingOAuthClientId: String? = null

    private fun generateRandomUrlSafe(byteLength: Int = 32): String {
        val randomBytes = ByteArray(byteLength)
        SecureRandom().nextBytes(randomBytes)
        return Base64.encodeToString(
            randomBytes,
            Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING
        )
    }

    private fun sha256CodeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(
            digest,
            Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING
        )
    }

    /**
     * Native Google Sign-In via Jetpack Credential Manager.
     * Passes the foreground Activity context directly so system bottom-sheet UI attaches reliably.
     */
    suspend fun signInWithGoogle(
        activity: Activity,
        rawClientId: String,
    ): Result<GoogleAccountInfo> = runCatching {
        val clientId = rawClientId.trim()
        require(clientId.isNotEmpty()) { "GOOGLE_CLIENT_ID is empty" }

        val credentialManager = CredentialManager.create(activity)
        val signInOption = GetSignInWithGoogleOption.Builder(clientId)
            .setNonce(generateRandomUrlSafe())
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        val response = try {
            credentialManager.getCredential(
                context = activity,
                request = request,
            )
        } catch (e: NoCredentialException) {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(clientId)
                .setNonce(generateRandomUrlSafe())
                .build()
            val fallbackReq = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            try {
                credentialManager.getCredential(
                    context = activity,
                    request = fallbackReq,
                )
            } catch (inner: Exception) {
                throw CredentialFallbackException(
                    "Native Credential Manager unavailable (${inner.localizedMessage ?: inner::class.simpleName})",
                    inner
                )
            }
        } catch (e: GetCredentialCancellationException) {
            throw CredentialFallbackException(
                "Credential Manager cancelled (${e.errorMessage ?: "check SHA-1/Client ID or use Browser OAuth"})",
                e
            )
        }

        val credential = response.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            val email = googleCred.id
            val displayName = googleCred.displayName ?: googleCred.givenName ?: email
            GoogleAccountInfo(email = email, displayName = displayName)
        } else {
            throw IllegalStateException("Unexpected credential type: ${credential.type}")
        }
    }

    /**
     * Launches Chrome Custom Tabs (with external browser fallback) for Google OAuth 2.0 PKCE flow
     * requesting OpenID userinfo + Google Drive visible file scope (`drive.file`).
     */
    fun launchChromeCustomTabsOAuth(context: Context, rawClientId: String): Result<Unit> = runCatching {
        val clientId = rawClientId.trim()
        require(clientId.isNotEmpty()) { "GOOGLE_CLIENT_ID is empty" }

        val verifier = generateRandomUrlSafe(48)
        val challenge = sha256CodeChallenge(verifier)
        val state = generateRandomUrlSafe(24)

        pendingCodeVerifier = verifier
        pendingOAuthState = state
        pendingOAuthClientId = clientId

        context.getSharedPreferences(OAUTH_PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_VERIFIER, verifier)
            .putString(KEY_STATE, state)
            .putString(KEY_PENDING_CLIENT_ID, clientId)
            .apply()

        val scopeStr = "$SCOPE_OPENID $SCOPE_EMAIL $SCOPE_PROFILE $SCOPE_DRIVE_FILE"
        val authUri = Uri.parse(GOOGLE_AUTH_ENDPOINT).buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", scopeStr)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", state)
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("include_granted_scopes", "true")
            .appendQueryParameter("prompt", "select_account consent")
            .build()

        val colorParams = CustomTabColorSchemeParams.Builder()
            .setToolbarColor(0xFF0F2547.toInt())
            .build()

        val customTabsIntent = CustomTabsIntent.Builder()
            .setDefaultColorSchemeParams(colorParams)
            .setShowTitle(true)
            .build()

        try {
            customTabsIntent.launchUrl(context, authUri)
        } catch (_: Exception) {
            val externalIntent = Intent(Intent.ACTION_VIEW, authUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(externalIntent)
        }
    }

    /**
     * Completes the Chrome Custom Tabs / external browser OAuth redirect by validating state,
     * exchanging the authorization code with PKCE code_verifier, persisting tokens, and fetching user profile.
     */
    suspend fun completeBrowserOAuthRedirect(context: Context, uri: Uri): Result<BrowserOAuthResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val err = uri.getQueryParameter("error")
                if (!err.isNullOrBlank()) {
                    val desc = uri.getQueryParameter("error_description") ?: err
                    throw IllegalStateException("Google OAuth error: $desc")
                }

                val prefs = context.getSharedPreferences(OAUTH_PREFS, Context.MODE_PRIVATE)
                val returnedState = uri.getQueryParameter("state")
                val expectedState = pendingOAuthState ?: prefs.getString(KEY_STATE, null)
                if (expectedState == null || returnedState != expectedState) {
                    throw IllegalStateException("OAuth state mismatch. Please try signing in again.")
                }

                val code = uri.getQueryParameter("code")
                    ?: throw IllegalStateException("Missing authorization code in redirect URI")
                val verifier = pendingCodeVerifier ?: prefs.getString(KEY_VERIFIER, null)
                    ?: throw IllegalStateException("Missing PKCE verifier")
                val clientId = pendingOAuthClientId ?: prefs.getString(KEY_PENDING_CLIENT_ID, null)
                    ?: throw IllegalStateException("Missing OAuth Client ID")

                pendingCodeVerifier = null
                pendingOAuthState = null
                prefs.edit()
                    .remove(KEY_VERIFIER)
                    .remove(KEY_STATE)
                    .remove(KEY_PENDING_CLIENT_ID)
                    .apply()

                val formBody = FormBody.Builder()
                    .add("code", code)
                    .add("client_id", clientId)
                    .add("code_verifier", verifier)
                    .add("redirect_uri", REDIRECT_URI)
                    .add("grant_type", "authorization_code")
                    .build()

                val tokenReq = Request.Builder()
                    .url(GOOGLE_TOKEN_ENDPOINT)
                    .post(formBody)
                    .build()

                var refreshToken: String? = null
                var expiresInSec = 3500L

                val accessToken = httpClient.newCall(tokenReq).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val errJson = runCatching { JSONObject(raw) }.getOrNull()
                        val msg = errJson?.optString("error_description")
                            ?.ifBlank { errJson.optString("error") }
                            ?: "HTTP ${response.code}"
                        throw IllegalStateException("Token exchange failed: $msg")
                    }
                    val json = JSONObject(raw)
                    refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() }
                    expiresInSec = json.optLong("expires_in", 3500L).coerceAtLeast(60L)
                    json.optString("access_token").takeIf { it.isNotBlank() }
                        ?: throw IllegalStateException("Access token missing in token response")
                }

                val expiresAtMs = System.currentTimeMillis() + (expiresInSec - 60L) * 1000L
                prefs.edit()
                    .putString(KEY_ACCESS_TOKEN, accessToken)
                    .putLong(KEY_EXPIRES_AT, expiresAtMs)
                    .putString(KEY_TOKEN_CLIENT_ID, clientId)
                    .putInt(KEY_SCOPE_VERSION, CURRENT_SCOPE_VERSION)
                    .apply {
                        if (!refreshToken.isNullOrBlank()) {
                            putString(KEY_REFRESH_TOKEN, refreshToken)
                        }
                    }
                    .apply()

                val account = fetchUserInfo(accessToken).getOrElse {
                    GoogleAccountInfo(email = "Google Account", displayName = "Google User")
                }

                BrowserOAuthResult(account = account, accessToken = accessToken)
            }
        }

    suspend fun getStoredOrRefreshedAccessToken(context: Context): String? =
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences(OAUTH_PREFS, Context.MODE_PRIVATE)
            // If stored token was issued for legacy drive.appdata scope, force fresh drive.file consent.
            if (prefs.getInt(KEY_SCOPE_VERSION, 1) < CURRENT_SCOPE_VERSION) {
                return@withContext null
            }
            val savedToken = prefs.getString(KEY_ACCESS_TOKEN, null)
            val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
            if (!savedToken.isNullOrBlank() && System.currentTimeMillis() < expiresAt) {
                return@withContext savedToken
            }
            val refreshToken = prefs.getString(KEY_REFRESH_TOKEN, null)
            val clientId = prefs.getString(KEY_TOKEN_CLIENT_ID, null)
            if (!refreshToken.isNullOrBlank() && !clientId.isNullOrBlank()) {
                val refreshed = runCatching {
                    val formBody = FormBody.Builder()
                        .add("refresh_token", refreshToken)
                        .add("client_id", clientId)
                        .add("grant_type", "refresh_token")
                        .build()
                    val req = Request.Builder()
                        .url(GOOGLE_TOKEN_ENDPOINT)
                        .post(formBody)
                        .build()
                    httpClient.newCall(req).execute().use { response ->
                        if (!response.isSuccessful) return@use null
                        val json = JSONObject(response.body?.string().orEmpty())
                        val newToken = json.optString("access_token").takeIf { it.isNotBlank() }
                            ?: return@use null
                        val exp = json.optLong("expires_in", 3500L).coerceAtLeast(60L)
                        prefs.edit()
                            .putString(KEY_ACCESS_TOKEN, newToken)
                            .putLong(KEY_EXPIRES_AT, System.currentTimeMillis() + (exp - 60L) * 1000L)
                            .apply()
                        newToken
                    }
                }.getOrNull()
                if (!refreshed.isNullOrBlank()) {
                    return@withContext refreshed
                }
            }
            getSilentDriveAccessToken(context)
        }

    suspend fun signOut(context: Context) {
        pendingCodeVerifier = null
        pendingOAuthState = null
        pendingOAuthClientId = null
        context.getSharedPreferences(OAUTH_PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        runCatching {
            val credentialManager = CredentialManager.create(context)
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        }
    }

    /**
     * Requests native Google Play Services AuthorizationClient consent.
     * When [includeIdentityScopes] is true, also requests openid/email/profile so it can
     * identify the user via userinfo endpoint even if Credential Manager did not sign in first.
     */
    suspend fun authorizeDriveAppData(
        activity: Activity,
        includeIdentityScopes: Boolean = false,
    ): Result<DriveAuthOutcome> = runCatching {
        val scopes = if (includeIdentityScopes) {
            listOf(
                Scope(SCOPE_OPENID),
                Scope(SCOPE_EMAIL),
                Scope(SCOPE_PROFILE),
                Scope(SCOPE_DRIVE_FILE),
            )
        } else {
            listOf(Scope(SCOPE_DRIVE_FILE))
        }

        val authorizationRequest = AuthorizationRequest.builder()
            .setRequestedScopes(scopes)
            .build()

        val result = suspendCancellableCoroutine { cont ->
            Identity.getAuthorizationClient(activity)
                .authorize(authorizationRequest)
                .addOnSuccessListener { authResult -> cont.resume(authResult) }
                .addOnFailureListener { exc -> cont.resumeWithException(exc) }
        }

        if (result.hasResolution()) {
            val pendingIntent = result.pendingIntent
                ?: throw IllegalStateException("Missing resolution PendingIntent")
            DriveAuthOutcome.NeedsConsent(pendingIntent)
        } else {
            val token = result.accessToken
                ?: throw IllegalStateException("Drive access token unavailable")
            DriveAuthOutcome.Granted(token)
        }
    }

    fun extractTokenFromIntent(context: Context, data: Intent?): Result<String> = runCatching {
        val authResult = Identity.getAuthorizationClient(context)
            .getAuthorizationResultFromIntent(data)
        authResult.accessToken
            ?: throw IllegalStateException("Drive access token missing after consent")
    }

    suspend fun getSilentDriveAccessToken(context: Context): String? {
        return runCatching {
            val authorizationRequest = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(SCOPE_DRIVE_FILE)))
                .build()
            val result = suspendCancellableCoroutine { cont ->
                Identity.getAuthorizationClient(context)
                    .authorize(authorizationRequest)
                    .addOnSuccessListener { authResult -> cont.resume(authResult) }
                    .addOnFailureListener { exc -> cont.resumeWithException(exc) }
            }
            if (!result.hasResolution()) result.accessToken else null
        }.getOrNull()
    }

    suspend fun fetchUserInfo(accessToken: String): Result<GoogleAccountInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url(GOOGLE_USERINFO_ENDPOINT)
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                httpClient.newCall(req).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("UserInfo failed (${response.code})")
                    }
                    val json = JSONObject(response.body?.string().orEmpty())
                    val email = json.optString("email", "").ifBlank { "Google Account" }
                    val name = json.optString("name", "").ifBlank { email }
                    GoogleAccountInfo(email = email, displayName = name)
                }
            }
        }

    /**
     * Clears only cached OAuth tokens (used when migrating scope or handling 401/403).
     */
    fun clearCachedTokens(context: Context) {
        context.getSharedPreferences(OAUTH_PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_EXPIRES_AT)
            .remove(KEY_SCOPE_VERSION)
            .remove(KEY_DRIVE_FOLDER_ID)
            .apply()
    }

    /**
     * Downloads any existing `nepal_babur_khata_backup.json` inside `Nepal Babur Khata Backup`,
     * merges [localEntries] into it (preserving entries that were deleted locally while adding/updating
     * new or edited entries), and updates that same single JSON file on Google Drive.
     */
    suspend fun backupMergedEntriesToDrive(
        context: Context,
        accessToken: String,
        localEntries: List<com.example.data.model.LedgerEntry>,
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val folderId = getOrCreateBackupFolderId(context, accessToken)
            val existingFileId = findBackupFileId(accessToken, folderId)

            val existingRawJson: String? = if (existingFileId != null) {
                val downloadReq = Request.Builder()
                    .url("$DRIVE_FILES_URL/$existingFileId?alt=media")
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()
                httpClient.newCall(downloadReq).execute().use { response ->
                    when {
                        response.isSuccessful -> response.body?.string()?.takeIf { it.isNotBlank() }
                        response.code == 404 -> null
                        else -> throw IllegalStateException("Drive read before merge failed (${response.code})")
                    }
                }
            } else {
                null
            }

            val now = System.currentTimeMillis()
            val mergedJson = com.example.data.model.LedgerJsonCodec.mergeAndSerialize(
                existingBackupRawJson = existingRawJson,
                localEntries = localEntries,
                updatedAtMillis = now,
            )

            uploadJsonPayloadToDrive(context, accessToken, folderId, existingFileId, mergedJson)
            now
        }
    }

    /**
     * Downloads the existing `nepal_babur_khata_backup.json` from Drive, permanently removes
     * entries matching [idsToRemove], and updates that same single file in `Nepal Babur Khata Backup`.
     */
    suspend fun removeEntriesFromDriveBackup(
        context: Context,
        accessToken: String,
        idsToRemove: Set<String>,
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val folderId = findBackupFolderId(accessToken)
            val fileInfo = (folderId?.let { findBackupFileInfo(accessToken, it) })
                ?: findBackupFileInfo(accessToken, null)
                ?: throw IllegalStateException("No $BACKUP_FILE_NAME found in Google Drive")

            val downloadReq = Request.Builder()
                .url("$DRIVE_FILES_URL/${fileInfo.id}?alt=media")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            val existingRawJson = httpClient.newCall(downloadReq).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Drive download failed (${response.code})")
                }
                response.body?.string()?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Empty backup response from Drive")
            }

            val now = System.currentTimeMillis()
            val cleanedJson = com.example.data.model.LedgerJsonCodec.removeEntriesAndSerialize(
                existingBackupRawJson = existingRawJson,
                idsToRemove = idsToRemove,
                updatedAtMillis = now,
            )

            uploadJsonPayloadToDrive(
                context = context,
                accessToken = accessToken,
                folderId = folderId ?: "",
                existingFileId = fileInfo.id,
                jsonPayload = cleanedJson,
            )
            now
        }
    }

    /**
     * Uploads strictly ONE JSON backup file (`nepal_babur_khata_backup.json`) into the visible
     * Google Drive folder `Nepal Babur Khata Backup`. Overwrites the same file on every update.
     */
    suspend fun backupJsonToDrive(
        context: Context,
        accessToken: String,
        jsonPayload: String,
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val folderId = getOrCreateBackupFolderId(context, accessToken)
            val existingFileId = findBackupFileId(accessToken, folderId)
            uploadJsonPayloadToDrive(context, accessToken, folderId, existingFileId, jsonPayload)
            System.currentTimeMillis()
        }
    }

    private fun uploadJsonPayloadToDrive(
        context: Context,
        accessToken: String,
        folderId: String,
        existingFileId: String?,
        jsonPayload: String,
    ) {
        val boundary = "khata_boundary_${System.currentTimeMillis()}"

        val metadataObj = JSONObject().apply {
            put("name", BACKUP_FILE_NAME)
            put("mimeType", "application/json")
            if (existingFileId == null) {
                put("parents", JSONArray().put(folderId))
            }
        }

        val bodyString = buildString {
            append("--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadataObj.toString())
            append("\r\n--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(jsonPayload)
            append("\r\n--$boundary--")
        }

        val mediaType = "multipart/related; boundary=$boundary".toMediaType()
        val requestBody = bodyString.toRequestBody(mediaType)

        val requestBuilder = Request.Builder()
            .header("Authorization", "Bearer $accessToken")

        val request = if (existingFileId != null) {
            requestBuilder
                .url("$DRIVE_UPLOAD_URL/$existingFileId?uploadType=multipart")
                .patch(requestBody)
                .build()
        } else {
            requestBuilder
                .url("$DRIVE_UPLOAD_URL?uploadType=multipart")
                .post(requestBody)
                .build()
        }

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errMsg = response.body?.string()?.take(200) ?: "HTTP ${response.code}"
                if (response.code == 404 && existingFileId != null) {
                    clearCachedFolderId(context)
                }
                throw IllegalStateException("Drive upload failed (${response.code}): $errMsg")
            }
        }
    }

    /**
     * Restores the single JSON backup file from the visible `Nepal Babur Khata Backup` folder
     * along with its modified timestamp so the UI can show a confirmation dialog first.
     */
    suspend fun restoreJsonFromDrive(context: Context, accessToken: String): Result<DriveBackupReadResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val folderId = findBackupFolderId(accessToken)
                val fileInfo = (folderId?.let { findBackupFileInfo(accessToken, it) })
                    ?: findBackupFileInfo(accessToken, null)
                    ?: throw IllegalStateException(
                        "No $BACKUP_FILE_NAME found in Google Drive folder '$DRIVE_BACKUP_FOLDER_NAME'"
                    )

                if (folderId != null) {
                    context.getSharedPreferences(OAUTH_PREFS, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_DRIVE_FOLDER_ID, folderId)
                        .apply()
                }

                val request = Request.Builder()
                    .url("$DRIVE_FILES_URL/${fileInfo.id}?alt=media")
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                val rawJson = httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Drive download failed (${response.code})")
                    }
                    response.body?.string()?.takeIf { it.isNotBlank() }
                        ?: throw IllegalStateException("Empty backup response from Drive")
                }

                DriveBackupReadResult(
                    rawJson = rawJson,
                    sourceLabel = "$DRIVE_BACKUP_FOLDER_NAME/$BACKUP_FILE_NAME",
                    modifiedTimeMillis = fileInfo.modifiedTimeMillis,
                )
            }
        }

    /**
     * Quickly checks whether a backup file exists in Drive and returns its metadata+payload if present,
     * returning null silently if no backup exists yet (used for fresh-login auto-prompt).
     */
    suspend fun fetchBackupIfExists(context: Context, accessToken: String): DriveBackupReadResult? =
        withContext(Dispatchers.IO) {
            runCatching {
                val folderId = findBackupFolderId(accessToken)
                val fileInfo = (folderId?.let { findBackupFileInfo(accessToken, it) })
                    ?: findBackupFileInfo(accessToken, null)
                    ?: return@runCatching null

                if (folderId != null) {
                    context.getSharedPreferences(OAUTH_PREFS, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_DRIVE_FOLDER_ID, folderId)
                        .apply()
                }

                val request = Request.Builder()
                    .url("$DRIVE_FILES_URL/${fileInfo.id}?alt=media")
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                val rawJson = httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@runCatching null
                    response.body?.string()?.takeIf { it.isNotBlank() } ?: return@runCatching null
                }

                DriveBackupReadResult(
                    rawJson = rawJson,
                    sourceLabel = "$DRIVE_BACKUP_FOLDER_NAME/$BACKUP_FILE_NAME",
                    modifiedTimeMillis = fileInfo.modifiedTimeMillis,
                )
            }.getOrNull()
        }

    private fun clearCachedFolderId(context: Context) {
        context.getSharedPreferences(OAUTH_PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_DRIVE_FOLDER_ID)
            .apply()
    }

    private fun getOrCreateBackupFolderId(context: Context, accessToken: String): String {
        val prefs = context.getSharedPreferences(OAUTH_PREFS, Context.MODE_PRIVATE)
        val cachedId = prefs.getString(KEY_DRIVE_FOLDER_ID, null)
        if (!cachedId.isNullOrBlank() && isFolderAlive(accessToken, cachedId)) {
            return cachedId
        }

        val existingId = findBackupFolderId(accessToken)
        if (existingId != null) {
            prefs.edit().putString(KEY_DRIVE_FOLDER_ID, existingId).apply()
            return existingId
        }

        val folderMeta = JSONObject().apply {
            put("name", DRIVE_BACKUP_FOLDER_NAME)
            put("mimeType", DRIVE_FOLDER_MIME)
        }
        val req = Request.Builder()
            .url("$DRIVE_FILES_URL?fields=id,name")
            .header("Authorization", "Bearer $accessToken")
            .post(folderMeta.toString().toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .build()

        val createdId = httpClient.newCall(req).execute().use { response ->
            if (!response.isSuccessful) {
                val errMsg = response.body?.string()?.take(200) ?: "HTTP ${response.code}"
                throw IllegalStateException("Drive folder create failed (${response.code}): $errMsg")
            }
            val json = JSONObject(response.body?.string().orEmpty())
            json.optString("id").takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Created Drive folder missing id")
        }
        prefs.edit().putString(KEY_DRIVE_FOLDER_ID, createdId).apply()
        return createdId
    }

    private fun isFolderAlive(accessToken: String, folderId: String): Boolean {
        val req = Request.Builder()
            .url("$DRIVE_FILES_URL/$folderId?fields=id,trashed")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { response ->
                if (!response.isSuccessful) return@use false
                val json = JSONObject(response.body?.string().orEmpty())
                !json.optBoolean("trashed", false)
            }
        }.getOrDefault(false)
    }

    private fun findBackupFolderId(accessToken: String): String? {
        val rawQuery = "name = '$DRIVE_BACKUP_FOLDER_NAME' and mimeType = '$DRIVE_FOLDER_MIME' and trashed = false"
        val encodedQuery = Uri.encode(rawQuery)
        val queryUrl = "$DRIVE_FILES_URL?spaces=drive&q=$encodedQuery&fields=files(id,name)&pageSize=1"
        val request = Request.Builder()
            .url(queryUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Drive folder query failed (${response.code})")
            }
            val body = response.body?.string() ?: return null
            val files = JSONObject(body).optJSONArray("files") ?: return null
            if (files.length() == 0) return null
            return files.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
        }
    }

    private data class DriveBackupFileInfo(
        val id: String,
        val modifiedTimeMillis: Long,
    )

    private fun findBackupFileId(accessToken: String, folderId: String?): String? =
        findBackupFileInfo(accessToken, folderId)?.id

    private fun findBackupFileInfo(accessToken: String, folderId: String?): DriveBackupFileInfo? {
        val rawQuery = buildString {
            append("name = '$BACKUP_FILE_NAME' and trashed = false")
            if (!folderId.isNullOrBlank()) {
                append(" and '$folderId' in parents")
            }
        }
        val encodedQuery = Uri.encode(rawQuery)
        val queryUrl =
            "$DRIVE_FILES_URL?spaces=drive&q=$encodedQuery&fields=files(id,name,modifiedTime)&orderBy=modifiedTime%20desc&pageSize=1"
        val request = Request.Builder()
            .url(queryUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Drive query failed (${response.code})")
            }
            val body = response.body?.string() ?: return null
            val json = JSONObject(body)
            val files = json.optJSONArray("files") ?: return null
            if (files.length() == 0) return null
            val first = files.optJSONObject(0) ?: return null
            val id = first.optString("id").takeIf { it.isNotBlank() } ?: return null
            val modStr = first.optString("modifiedTime", "")
            return DriveBackupFileInfo(
                id = id,
                modifiedTimeMillis = parseRfc3339Millis(modStr),
            )
        }
    }

    private fun parseRfc3339Millis(raw: String): Long {
        if (raw.isBlank()) return 0L
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(raw)?.time
            }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        return 0L
    }

    @Suppress("DEPRECATION")
    fun getAppSigningSha1(context: Context): String {
        return runCatching {
            val pm = context.packageManager
            val pkg = context.packageName
            val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = info.signingInfo
                val sigs = if (signingInfo?.hasMultipleSigners() == true) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo?.signingCertificateHistory
                }
                sigs?.firstOrNull()?.toByteArray()
            } else {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
                info.signatures?.firstOrNull()?.toByteArray()
            }
            if (certBytes == null) return@runCatching "Unavailable"
            val md = MessageDigest.getInstance("SHA-1")
            val digest = md.digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }
        }.getOrDefault("Unavailable")
    }
}
