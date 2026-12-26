package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class RemoteAppVersion(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val changelog: List<String>,
)

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : UpdateDownloadState
    data class ReadyToInstall(val apkFile: File) : UpdateDownloadState
    data class PermissionNeeded(val apkFile: File) : UpdateDownloadState
    data class Error(val message: String) : UpdateDownloadState
}

object AppUpdateManager {
    const val VERSION_JSON_URL =
        "https://raw.githubusercontent.com/saikat126145/nepal/main/version.json"

    private val checkClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun getInstalledVersionCode(context: Context): Int {
        return runCatching {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0L),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode
            }
        }.getOrElse { BuildConfig.VERSION_CODE }
    }

    /**
     * Fetches version.json from GitHub and returns RemoteAppVersion only if remote versionCode
     * is strictly greater than installedVersionCode and apkUrl uses HTTPS.
     * Fails silently (returns null) when offline or unreachable.
     */
    suspend fun checkForUpdate(installedVersionCode: Int): RemoteAppVersion? =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(VERSION_JSON_URL)
                    .header("Cache-Control", "no-cache")
                    .get()
                    .build()

                checkClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val body = response.body?.string()?.trim().orEmpty()
                    if (body.isEmpty()) return@withContext null

                    val json = JSONObject(body)
                    val remoteCode = json.optInt("versionCode", 0)
                    val remoteName = json.optString("versionName", "").trim()
                    val apkUrl = json.optString("apkUrl", "").trim()

                    if (remoteCode <= installedVersionCode) return@withContext null
                    if (remoteName.isEmpty() || !apkUrl.startsWith("https://")) return@withContext null

                    val changelog = parseChangelog(json)
                    RemoteAppVersion(
                        versionCode = remoteCode,
                        versionName = remoteName,
                        apkUrl = apkUrl,
                        changelog = changelog,
                    )
                }
            }.getOrNull()
        }

    private fun parseChangelog(json: JSONObject): List<String> {
        val raw = json.opt("changelog") ?: return emptyList()
        return when (raw) {
            is JSONArray -> buildList {
                for (i in 0 until raw.length()) {
                    val line = raw.optString(i, "").trim()
                    if (line.isNotEmpty()) add(line)
                }
            }
            is String -> raw.lines()
                .map { it.trim().removePrefix("-").removePrefix("•").trim() }
                .filter { it.isNotEmpty() }
            else -> emptyList()
        }
    }

    /**
     * Downloads the APK securely over HTTPS into cacheDir/updates/ and validates its ZIP/APK signature.
     */
    suspend fun downloadApk(
        context: Context,
        version: RemoteAppVersion,
        onProgress: (progress: Float, downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(version.apkUrl.startsWith("https://")) { "Update URL must use HTTPS" }

            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Remove older cached APKs to keep storage tidy
            updatesDir.listFiles()?.forEach { old ->
                if (old.isFile && old.name.endsWith(".apk")) old.delete()
            }

            val outFile = File(updatesDir, "nepal_babur_khata_v${version.versionCode}.apk")
            val request = Request.Builder().url(version.apkUrl).get().build()

            downloadClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Download failed (HTTP ${response.code})")
                }
                val body = response.body ?: error("Empty download response")
                val totalBytes = body.contentLength()
                var downloadedBytes = 0L
                var lastReportMs = 0L

                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 80L || (totalBytes > 0 && downloadedBytes >= totalBytes)) {
                                lastReportMs = now
                                val progress = if (totalBytes > 0L) {
                                    (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    -1f
                                }
                                onProgress(progress, downloadedBytes, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (!isValidApkFile(outFile)) {
                outFile.delete()
                error("Downloaded file is not a valid APK")
            }

            outFile
        }
    }

    private fun isValidApkFile(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        val magic = ByteArray(4)
        return runCatching {
            FileInputStream(file).use { it.read(magic) == 4 } &&
                magic[0] == 0x50.toByte() && // 'P'
                magic[1] == 0x4B.toByte() && // 'K'
                magic[2] == 0x03.toByte() &&
                magic[3] == 0x04.toByte()
        }.getOrDefault(false)
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildUnknownSourcesSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    fun buildInstallApkIntent(context: Context, apkFile: File): Intent {
        val authority = "${context.packageName}.fileprovider"
        val apkUri = FileProvider.getUriForFile(context, authority, apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
