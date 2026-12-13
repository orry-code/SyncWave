package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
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
import androidx.lifecycle.lifecycleScope
import com.example.sync.AppUpdateNotifier
import com.example.ui.screens.LobbyScreen
import com.example.ui.screens.RoomScreen
import com.example.ui.theme.SyncWaveTheme
import com.example.viewmodel.SyncRoomViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

  private val roomViewModel: SyncRoomViewModel by viewModels()

  private var activeVolumeKeyCode: Int? = null
  private var volumeHoldTriggered: Boolean = false
  private var volumeHoldJob: Job? = null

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
              onSetScreenSaverActive = roomViewModel::setScreenSaverActive,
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

  override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
    val state = roomViewModel.uiState.value
    if (state.inRoom &&
        state.isScreenSaverActive &&
        (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
    ) {
      if (event?.repeatCount == 0 && activeVolumeKeyCode == null) {
        activeVolumeKeyCode = keyCode
        volumeHoldTriggered = false
        volumeHoldJob?.cancel()
        volumeHoldJob =
          lifecycleScope.launch {
            delay(VOLUME_HOLD_THRESHOLD_MS)
            val current = roomViewModel.uiState.value
            if (activeVolumeKeyCode == keyCode &&
                !volumeHoldTriggered &&
                current.inRoom &&
                current.isScreenSaverActive
            ) {
              volumeHoldTriggered = true
              window?.decorView?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
              roomViewModel.triggerScreenSaverVolumeAction(
                isNext = keyCode == KeyEvent.KEYCODE_VOLUME_UP
              )
            }
          }
      }
      return true
    }
    return super.onKeyDown(keyCode, event)
  }

  override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
    if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
        activeVolumeKeyCode == keyCode
    ) {
      volumeHoldJob?.cancel()
      volumeHoldJob = null
      val wasTriggered = volumeHoldTriggered
      activeVolumeKeyCode = null
      volumeHoldTriggered = false
      if (!wasTriggered && roomViewModel.uiState.value.isScreenSaverActive) {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val direction =
          if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) AudioManager.ADJUST_RAISE
          else AudioManager.ADJUST_LOWER
        audioManager?.adjustStreamVolume(
          AudioManager.STREAM_MUSIC,
          direction,
          AudioManager.FLAG_SHOW_UI,
        )
      }
      return true
    }
    return super.onKeyUp(keyCode, event)
  }

  override fun onPause() {
    super.onPause()
    cancelPendingVolumeHold()
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (!hasFocus) cancelPendingVolumeHold()
  }

  private fun cancelPendingVolumeHold() {
    volumeHoldJob?.cancel()
    volumeHoldJob = null
    activeVolumeKeyCode = null
    volumeHoldTriggered = false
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

  companion object {
    private const val VOLUME_HOLD_THRESHOLD_MS = 480L
  }
}
