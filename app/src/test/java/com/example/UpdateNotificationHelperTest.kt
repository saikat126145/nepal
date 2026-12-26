package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.update.RemoteAppVersion
import com.example.update.UpdateNotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UpdateNotificationHelperTest {

    private lateinit var context: Application

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(UpdateNotificationHelper.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `shouldNotifyForVersion only notifies strictly newer unnotified versions`() {
        assertTrue(
            UpdateNotificationHelper.shouldNotifyForVersion(
                remoteVersionCode = 5,
                installedVersionCode = 4,
                lastNotifiedVersionCode = 0,
            )
        )
        assertFalse(
            UpdateNotificationHelper.shouldNotifyForVersion(
                remoteVersionCode = 4,
                installedVersionCode = 4,
                lastNotifiedVersionCode = 0,
            )
        )
        assertFalse(
            UpdateNotificationHelper.shouldNotifyForVersion(
                remoteVersionCode = 5,
                installedVersionCode = 4,
                lastNotifiedVersionCode = 5,
            )
        )
        assertTrue(
            UpdateNotificationHelper.shouldNotifyForVersion(
                remoteVersionCode = 6,
                installedVersionCode = 4,
                lastNotifiedVersionCode = 5,
            )
        )
    }

    @Test
    fun `permission prompt asks only once when not granted`() {
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(UpdateNotificationHelper.shouldAskNotificationPermissionOnce(context))

        UpdateNotificationHelper.markNotificationPermissionAsked(context)
        assertFalse(UpdateNotificationHelper.shouldAskNotificationPermissionOnce(context))
    }

    @Test
    fun `notifyIfNewer posts exact Bangla notification and deduplicates same version`() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val shadowNotificationManager = shadowOf(notificationManager)

        val remoteV5 = RemoteAppVersion(
            versionCode = 5,
            versionName = "1.4",
            apkUrl = "https://example.com/app-v5.apk",
            changelog = listOf("Bug fixes"),
        )

        assertTrue(UpdateNotificationHelper.notifyIfNewer(context, remoteV5))
        assertEquals(5, UpdateNotificationHelper.getLastNotifiedVersionCode(context))
        assertEquals(1, shadowNotificationManager.allNotifications.size)

        val posted = shadowNotificationManager.allNotifications.first()
        assertEquals(
            "নেপাল বাবুর খাতা - নতুন আপডেট!",
            posted.extras.getString(Notification.EXTRA_TITLE),
        )
        assertEquals(
            "নতুন ভার্সন 1.4 পাওয়া গেছে। আপডেট করতে ট্যাপ করুন।",
            posted.extras.getString(Notification.EXTRA_TEXT),
        )

        // Repeating for the same versionCode must NOT spam
        assertFalse(UpdateNotificationHelper.notifyIfNewer(context, remoteV5))
        assertEquals(1, shadowNotificationManager.allNotifications.size)

        // Newer versionCode SHOULD notify again
        val remoteV6 = remoteV5.copy(versionCode = 6, versionName = "1.5")
        assertTrue(UpdateNotificationHelper.notifyIfNewer(context, remoteV6))
        assertEquals(6, UpdateNotificationHelper.getLastNotifiedVersionCode(context))
    }

    @Test
    fun `notifyIfNewer does not save lastNotifiedVersionCode when permission denied`() {
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val remoteV5 = RemoteAppVersion(
            versionCode = 5,
            versionName = "1.4",
            apkUrl = "https://example.com/app-v5.apk",
            changelog = emptyList(),
        )

        assertFalse(UpdateNotificationHelper.notifyIfNewer(context, remoteV5))
        assertEquals(0, UpdateNotificationHelper.getLastNotifiedVersionCode(context))
    }
}
