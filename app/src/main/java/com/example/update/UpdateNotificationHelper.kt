package com.example.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object UpdateNotificationHelper {
    const val PREFS_NAME = "update_notification_prefs"
    const val KEY_LAST_NOTIFIED_VERSION_CODE = "last_notified_version_code"
    const val KEY_PERMISSION_ASKED = "notification_permission_asked"

    const val CHANNEL_ID = "app_updates_channel"
    const val NOTIFICATION_ID = 4102

    const val EXTRA_TRIGGER_UPDATE_CHECK = "extra_trigger_update_check"
    const val EXTRA_UPDATE_VERSION_CODE = "extra_update_version_code"

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "App Updates",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Notifications when a new version of Nepal Babur Khata is available"
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun shouldAskNotificationPermissionOnce(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        if (hasNotificationPermission(context)) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return !prefs.getBoolean(KEY_PERMISSION_ASKED, false)
    }

    fun markNotificationPermissionAsked(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PERMISSION_ASKED, true)
            .apply()
    }

    fun getLastNotifiedVersionCode(context: Context): Int {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_LAST_NOTIFIED_VERSION_CODE, 0)
    }

    fun setLastNotifiedVersionCode(context: Context, versionCode: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_LAST_NOTIFIED_VERSION_CODE, versionCode)
            .apply()
    }

    fun shouldNotifyForVersion(
        remoteVersionCode: Int,
        installedVersionCode: Int,
        lastNotifiedVersionCode: Int,
    ): Boolean {
        return remoteVersionCode > installedVersionCode &&
            remoteVersionCode > lastNotifiedVersionCode
    }

    /**
     * Posts a local update notification if permitted and if this version has not already been notified.
     * Returns true when a notification was actually posted.
     */
    fun notifyIfNewer(context: Context, remoteVersion: RemoteAppVersion): Boolean {
        val installedCode = AppUpdateManager.getInstalledVersionCode(context)
        val lastNotified = getLastNotifiedVersionCode(context)
        if (!shouldNotifyForVersion(remoteVersion.versionCode, installedCode, lastNotified)) {
            return false
        }
        if (!hasNotificationPermission(context)) {
            return false
        }
        val managerCompat = NotificationManagerCompat.from(context)
        if (!managerCompat.areNotificationsEnabled()) {
            return false
        }

        ensureNotificationChannel(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TRIGGER_UPDATE_CHECK, true)
            putExtra(EXTRA_UPDATE_VERSION_CODE, remoteVersion.versionCode)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = "নেপাল বাবুর খাতা - নতুন আপডেট!"
        val text = "নতুন ভার্সন ${remoteVersion.versionName} পাওয়া গেছে। আপডেট করতে ট্যাপ করুন।"

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_update_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        return runCatching {
            managerCompat.notify(NOTIFICATION_ID, notification)
            setLastNotifiedVersionCode(context, remoteVersion.versionCode)
            true
        }.getOrDefault(false)
    }
}
