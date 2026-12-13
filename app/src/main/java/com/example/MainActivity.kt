package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.sync.AppUpdateNotifier
import com.example.ui.screens.LobbyScreen
import com.example.ui.screens.RoomScreen
import com.example.ui.theme.SyncWaveTheme
import com.example.viewmodel.SyncRoomViewModel

class MainActivity : ComponentActivity() {

  private val roomViewModel: SyncRoomViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    handleIncomingIntent(intent)

    setContent {
      SyncWaveTheme {
        val uiState by roomViewModel.uiState.collectAsStateWithLifecycle()
        val notifLauncher =
          rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            roomViewModel.onNotificationPermissionResult(granted)
          }

        LaunchedEffect(Unit) {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
              !AppUpdateNotifier.hasNotificationPermission(this@MainActivity)
          ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        }

        AnimatedContent(
          targetState = uiState.inRoom,
          transitionSpec = {
            fadeIn(tween(durationMillis = 280, easing = FastOutSlowInEasing)) togetherWith
              fadeOut(tween(durationMillis = 220, easing = FastOutSlowInEasing))
          },
          label = "lobby_room_transition",
        ) { inRoom ->
          if (!inRoom) {
            LobbyScreen(
              uiState = uiState,
              onDisplayNameChange = roomViewModel::updateDisplayName,
              onCreateRoom = roomViewModel::createRoom,
              onJoinWithInput = roomViewModel::joinRoomWithInput,
              onJoinDiscovered = roomViewModel::joinDiscoveredRoom,
              onDismissError = roomViewModel::dismissError,
              onDismissUpdateBanner = roomViewModel::dismissUpdateBanner,
            )
          } else {
            RoomScreen(
              uiState = uiState,
              youTubeBridge = roomViewModel.youTubeBridge,
              onUnlockSpeakers = roomViewModel::unlockSpeakers,
              onSchedulePlay = { roomViewModel.requestScheduledPlay() },
              onSchedulePause = roomViewModel::requestScheduledPause,
              onScheduleSeek = roomViewModel::requestScheduledSeek,
              onForceScheduleAnyway = roomViewModel::forceScheduleAnyway,
              onSchedulePrevious = roomViewModel::requestPreviousTrack,
              onPlayNext = roomViewModel::playNextInQueue,
              onPlayQueueItem = roomViewModel::playQueueItem,
              onMoveQueueTo = roomViewModel::moveQueueItemTo,
              onRemoveQueueItem = roomViewModel::removeQueueItem,
              onClearQueue = roomViewModel::clearQueue,
              onToggleAutoplay = roomViewModel::setAutoplayEnabled,
              onSearchQueryChange = roomViewModel::updateSearchQuery,
              onSearchFilterChange = roomViewModel::updateSearchFilter,
              onSearchSubmit = { roomViewModel.searchYouTubeMusic() },
              onAddSearchResult = roomViewModel::addSearchResultToQueue,
              onDelayChange = roomViewModel::setLeadDelaySeconds,
              onAdjustManualOffset = roomViewModel::adjustManualOffsetMs,
              onResetManualOffset = roomViewModel::resetManualOffsetMs,
              onScreenSaverVisibilitySecondsChange = roomViewModel::setScreenSaverVisibilitySeconds,
              onTriggerNtpResync = roomViewModel::triggerNtpResync,
              onCheckForUpdates = { roomViewModel.checkForAppUpdate(manual = true) },
              onNotificationPermissionChanged = roomViewModel::onNotificationPermissionResult,
              onDismissUpdateBanner = roomViewModel::dismissUpdateBanner,
              onLeaveRoom = roomViewModel::leaveRoom,
              onDismissError = roomViewModel::dismissError,
              onDismissStatusBanner = roomViewModel::dismissStatusBanner,
            )
          }
        }
      }
    }
  }

  override fun onResume() {
    super.onResume()
    roomViewModel.onAppForegrounded()
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleIncomingIntent(intent)
  }

  private fun handleIncomingIntent(intent: Intent?) {
    if (intent == null) return
    if (intent.getBooleanExtra("syncwave_intent_handled", false)) return

    when (intent.action) {
      Intent.ACTION_VIEW -> {
        val dataStr = intent.dataString ?: return
        intent.putExtra("syncwave_intent_handled", true)
        if (dataStr.startsWith("syncwave://", ignoreCase = true) || dataStr.contains("wsPort=")) {
          roomViewModel.joinRoomWithInput(dataStr)
        } else {
          roomViewModel.handleSharedContent(dataStr)
        }
      }
      Intent.ACTION_SEND -> {
        val clipText =
          runCatching {
            val count = intent.clipData?.itemCount ?: 0
            (0 until count)
              .mapNotNull { i -> intent.clipData?.getItemAt(i)?.coerceToText(this)?.toString() }
              .firstOrNull { it.isNotBlank() }
          }.getOrNull()
        val sharedText =
          listOfNotNull(
            intent.getStringExtra(Intent.EXTRA_TEXT),
            intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
            clipText,
            intent.getStringExtra(Intent.EXTRA_SUBJECT),
            intent.dataString,
          ).firstOrNull { it.isNotBlank() } ?: return
        intent.putExtra("syncwave_intent_handled", true)
        roomViewModel.handleSharedContent(sharedText)
      }
    }
  }
}
