package com.example.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.network.AppUpdateInfo

object AppUpdateNotifier {
  private const val CHANNEL_ID = "syncwave_updates_channel"
  private const val NOTIFICATION_ID = 4402
  private const val PREFS_NAME = "syncwave_update_prefs"
  private const val KEY_LAST_NOTIFIED_VERSION = "last_notified_version"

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

  fun notifyIfNeeded(
    context: Context,
    info: AppUpdateInfo,
    forceNotify: Boolean = false,
  ): Boolean {
    if (!hasNotificationPermission(context)) return false

    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val lastNotified = prefs.getString(KEY_LAST_NOTIFIED_VERSION, null)
    if (!forceNotify && lastNotified == info.latestVersion) {
      return false
    }

    ensureChannel(context)
    val downloadIntent =
      Intent(Intent.ACTION_VIEW, Uri.parse(info.preferredOpenUrl)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    val pendingIntent =
      PendingIntent.getActivity(
        context,
        info.latestVersion.hashCode(),
        downloadIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val actionLabel = if (info.apkDownloadUrl != null) "Download APK" else "View Release"
    val bodyText =
      if (info.apkDownloadUrl != null) {
        "Tap to download SyncWave v${info.latestVersion} APK from GitHub."
      } else {
        "Tap to view SyncWave v${info.latestVersion} on GitHub Releases."
      }

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_syncwave_notification)
        .setContentTitle("SyncWave v${info.latestVersion} available")
        .setContentText(bodyText)
        .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .addAction(0, actionLabel, pendingIntent)
        .build()

    val posted =
      runCatching {
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
      }.isSuccess

    if (posted) {
      prefs.edit().putString(KEY_LAST_NOTIFIED_VERSION, info.latestVersion).apply()
    }
    return posted
  }

  private fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(NotificationManager::class.java) ?: return
      if (manager.getNotificationChannel(CHANNEL_ID) == null) {
        val channel =
          NotificationChannel(
            CHANNEL_ID,
            "SyncWave App Updates",
            NotificationManager.IMPORTANCE_DEFAULT,
          ).apply {
            description = "Notifies when a new SyncWave release is published on GitHub"
          }
        manager.createNotificationChannel(channel)
      }
    }
  }
}
