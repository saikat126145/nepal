package com.example.auth

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.util.Base64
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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class GoogleAccountInfo(
    val email: String,
    val displayName: String,
)

sealed interface DriveAuthOutcome {
    data class Granted(val accessToken: String) : DriveAuthOutcome
    data class NeedsConsent(val pendingIntent: PendingIntent) : DriveAuthOutcome
}

class GoogleDriveBackupManager {

    companion object {
        const val SCOPE_DRIVE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"
        private const val BACKUP_FILE_NAME = "nepal_babur_khata_backup.json"
        private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
    }

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private fun generateNonce(byteLength: Int = 32): String {
        val randomBytes = ByteArray(byteLength)
        SecureRandom().nextBytes(randomBytes)
        return Base64.encodeToString(
            randomBytes,
            Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING
        )
    }

    suspend fun signInWithGoogle(
        activityContext: Context,
        rawClientId: String,
    ): Result<GoogleAccountInfo> = runCatching {
        val clientId = rawClientId.trim()
        require(clientId.isNotEmpty()) { "GOOGLE_CLIENT_ID is empty" }

        val credentialManager = CredentialManager.create(activityContext)
        val mutableContext = ContextWrapper(activityContext)

        val signInOption = GetSignInWithGoogleOption.Builder(clientId)
            .setNonce(generateNonce())
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        val response = try {
            credentialManager.getCredential(
                context = mutableContext,
                request = request,
            )
        } catch (e: NoCredentialException) {
            // Fallback to GetGoogleIdOption with filterByAuthorizedAccounts = false
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(clientId)
                .setNonce(generateNonce())
                .build()
            val fallbackReq = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            credentialManager.getCredential(
                context = mutableContext,
                request = fallbackReq,
            )
        } catch (e: GetCredentialCancellationException) {
            throw IllegalStateException("Sign-in cancelled", e)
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

    suspend fun signOut(context: Context) {
        runCatching {
            val credentialManager = CredentialManager.create(context)
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        }
    }

    suspend fun authorizeDriveAppData(activity: Activity): Result<DriveAuthOutcome> = runCatching {
        val authorizationRequest = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(SCOPE_DRIVE_APPDATA)))
            .build()

        val result = suspendCancellableCoroutine { cont ->
            Identity.getAuthorizationClient(activity)
                .authorize(authorizationRequest)
                .addOnSuccessListener { authResult ->
                    cont.resume(authResult)
                }
                .addOnFailureListener { exc ->
                    cont.resumeWithException(exc)
                }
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
                .setRequestedScopes(listOf(Scope(SCOPE_DRIVE_APPDATA)))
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

    suspend fun backupJsonToDrive(accessToken: String, jsonPayload: String): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                val existingFileId = findBackupFileId(accessToken)
                val boundary = "khata_boundary_${System.currentTimeMillis()}"

                val metadataObj = JSONObject().apply {
                    put("name", BACKUP_FILE_NAME)
                    put("mimeType", "application/json")
                    if (existingFileId == null) {
                        put("parents", JSONArray().put("appDataFolder"))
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
                        throw IllegalStateException("Drive upload failed (${response.code}): $errMsg")
                    }
                }
                System.currentTimeMillis()
            }
        }

    suspend fun restoreJsonFromDrive(accessToken: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fileId = findBackupFileId(accessToken)
                    ?: throw IllegalStateException("No backup found in Google Drive appDataFolder")

                val request = Request.Builder()
                    .url("$DRIVE_FILES_URL/$fileId?alt=media")
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Drive download failed (${response.code})")
                    }
                    response.body?.string()
                        ?: throw IllegalStateException("Empty backup response from Drive")
                }
            }
        }

    private fun findBackupFileId(accessToken: String): String? {
        val queryUrl =
            "$DRIVE_FILES_URL?spaces=appDataFolder&q=name%3D'$BACKUP_FILE_NAME'&fields=files(id,name,modifiedTime)&pageSize=1"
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
            return files.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
        }
    }
}
