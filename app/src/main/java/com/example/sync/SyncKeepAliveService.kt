package com.example.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

/**
 * Keeps the local WebSocket server and companion speaker connections alive when the user
 * briefly switches to YouTube or YouTube Music to share a song, playlist, or album.
 */
class SyncKeepAliveService : Service() {

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      stopForeground(STOP_FOREGROUND_REMOVE)
      stopSelf()
      return START_NOT_STICKY
    }

    val roomCode = intent?.getStringExtra(EXTRA_ROOM_CODE).orEmpty().ifBlank { "LIVE" }
    val roleLabel = intent?.getStringExtra(EXTRA_ROLE_LABEL).orEmpty().ifBlank { "Room" }

    ensureChannel()
    val openAppIntent =
      Intent(this, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
      }
    val pendingIntent =
      PendingIntent.getActivity(
        this,
        0,
        openAppIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notification: Notification =
      NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_syncwave_notification)
        .setContentTitle("SyncWave · $roomCode")
        .setContentText("$roleLabel active — keeping speakers synced")
        .setOngoing(true)
        .setSilent(true)
        .setContentIntent(pendingIntent)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .build()

    val started =
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          startForeground(
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
          )
        } else {
          startForeground(NOTIFICATION_ID, notification)
        }
      }
    if (started.isFailure) {
      stopSelf()
      return START_NOT_STICKY
    }

    return START_STICKY
  }

  private fun ensureChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = getSystemService(NotificationManager::class.java) ?: return
      if (manager.getNotificationChannel(CHANNEL_ID) == null) {
        val channel =
          NotificationChannel(
            CHANNEL_ID,
            "SyncWave Room Sync",
            NotificationManager.IMPORTANCE_LOW,
          ).apply {
            description = "Keeps multi-speaker room sync connected in the background"
            setShowBadge(false)
          }
        manager.createNotificationChannel(channel)
      }
    }
  }

  companion object {
    private const val CHANNEL_ID = "syncwave_room_channel"
    private const val NOTIFICATION_ID = 4401
    private const val ACTION_STOP = "com.example.sync.STOP_KEEP_ALIVE"
    private const val EXTRA_ROOM_CODE = "room_code"
    private const val EXTRA_ROLE_LABEL = "role_label"

    fun start(context: Context, roomCode: String, isHost: Boolean) {
      val intent =
        Intent(context, SyncKeepAliveService::class.java).apply {
          putExtra(EXTRA_ROOM_CODE, roomCode)
          putExtra(EXTRA_ROLE_LABEL, if (isHost) "Host server" else "Synced speaker")
        }
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          context.startForegroundService(intent)
        } else {
          context.startService(intent)
        }
      }
    }

    fun stop(context: Context) {
      runCatching {
        context.stopService(Intent(context, SyncKeepAliveService::class.java))
      }
    }
  }
}
