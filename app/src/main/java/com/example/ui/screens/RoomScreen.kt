package com.example.ui.screens

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SpeakerGroup
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import com.example.network.MusicSearchFilter
import com.example.player.YouTubePlayerWebView
import com.example.player.YouTubeSyncBridge
import com.example.sync.DeviceReadiness
import com.example.sync.DeviceRole
import com.example.sync.MusicSearchResult
import com.example.ui.components.ClockFormatter
import com.example.ui.components.FadedEdgeMarqueeText
import com.example.ui.components.MonochromaticLiveBackground
import com.example.ui.components.UpdateAvailableBanner
import com.example.ui.components.expressivePressScale
import com.example.ui.components.rememberArtworkAspectRatio
import com.example.ui.components.rememberPrewarmedBlurredArtwork
import com.example.ui.components.rememberSyncHaptics
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.SyncWaveUiState
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RoomScreen(
  uiState: SyncWaveUiState,
  youTubeBridge: YouTubeSyncBridge,
  onUnlockSpeakers: () -> Unit,
  onSchedulePlay: () -> Unit,
  onSchedulePause: () -> Unit,
  onScheduleSeek: (Double) -> Unit,
  onForceScheduleAnyway: () -> Unit,
  onSchedulePrevious: () -> Unit,
  onPlayNext: () -> Unit,
  onPlayQueueItem: (String) -> Unit,
  onMoveQueueTo: (String, Int) -> Unit,
  onRemoveQueueItem: (String) -> Unit,
  onClearQueue: () -> Unit,
  onToggleAutoplay: (Boolean) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onSearchFilterChange: (MusicSearchFilter) -> Unit,
  onSearchSubmit: () -> Unit,
  onAddSearchResult: (MusicSearchResult, Boolean) -> Unit,
  onDelayChange: (Double) -> Unit,
  onAdjustManualOffset: (Long) -> Unit,
  onResetManualOffset: () -> Unit,
  onScreenSaverVisibilitySecondsChange: (Int) -> Unit,
  onSetScreenSaverActive: (Boolean) -> Unit,
  onTriggerNtpResync: () -> Unit,
  onCheckForUpdates: () -> Unit,
  onNotificationPermissionChanged: (Boolean) -> Unit,
  onDismissUpdateBanner: () -> Unit,
  onLeaveRoom: () -> Unit,
  onDismissError: () -> Unit,
  onDismissStatusBanner: () -> Unit,
) {
  val context = LocalContext.current
  val clipboard = LocalClipboardManager.current
  val density = LocalDensity.current
  val haptics = rememberSyncHaptics()
  val scope = rememberCoroutineScope()

  var showQrDialog by rememberSaveable { mutableStateOf(false) }
  var showSettingsDialog by rememberSaveable { mutableStateOf(false) }
  val isScreenSaverActive = uiState.isScreenSaverActive
  var isVideoFullscreen by rememberSaveable { mutableStateOf(false) }
  var fullscreenOpenedFromMusicMode by rememberSaveable { mutableStateOf(false) }
  var isQueueDragging by remember { mutableStateOf(false) }
  var selectedTab by rememberSaveable { mutableIntStateOf(0) }

  // Continuous morph progress: 0f = RoomScreen + Bottom Pill, 1f = Fullscreen Music Mode
  val musicModeProgress = remember { Animatable(0f) }

  val members = uiState.roomSnapshot?.members.orEmpty()
  val queue = uiState.roomSnapshot?.queue.orEmpty()
  val isHost = uiState.role == DeviceRole.HOST
  val track = uiState.roomSnapshot?.currentTrack
  val snap = uiState.roomSnapshot
  val autoplayEnabled = snap?.autoplayEnabled ?: true
  val autoplaySuggestion = snap?.autoplaySuggestion
  val hasNextTrack =
    queue.isNotEmpty() ||
      (track != null && autoplayEnabled && (autoplaySuggestion != null || isHost))
  val delaySeconds = snap?.delaySeconds ?: 5.0
  val isVideoTrack = track?.isVideo == true
  val allReady =
    members.isNotEmpty() && members.all { it.readiness == DeviceReadiness.READY }

  fun animateMusicModeTo(target: Float) {
    scope.launch {
      musicModeProgress.animateTo(
        targetValue = target.coerceIn(0f, 1f),
        animationSpec =
          spring(
            dampingRatio = 0.90f,
            stiffness = 360f,
          ),
      )
    }
  }

  fun onMorphDragDelta(deltaProgress: Float) {
    val next = (musicModeProgress.value + deltaProgress).coerceIn(0f, 1f)
    scope.launch { musicModeProgress.snapTo(next) }
  }

  fun onExpandDragEnd(velocityY: Float) {
    val target =
      if (velocityY < -320f || musicModeProgress.value > 0.14f) 1f else 0f
    haptics.toggle(target > 0.5f)
    animateMusicModeTo(target)
  }

  fun onCollapseDragEnd(velocityY: Float) {
    val target =
      if (velocityY > 320f || musicModeProgress.value < 0.86f) 0f else 1f
    haptics.toggle(target > 0.5f)
    animateMusicModeTo(target)
  }

  fun enterVideoFullscreen(fromMusicMode: Boolean) {
    fullscreenOpenedFromMusicMode = fromMusicMode
    isVideoFullscreen = true
  }

  fun exitVideoFullscreen() {
    isVideoFullscreen = false
    if (fullscreenOpenedFromMusicMode) {
      animateMusicModeTo(1f)
    } else {
      animateMusicModeTo(0f)
    }
  }

  // Exit video fullscreen if track is cleared
  LaunchedEffect(track == null) {
    if (track == null && isVideoFullscreen) {
      exitVideoFullscreen()
    }
  }

  SystemFullscreenOrientationEffect(
    isVideoFullscreen = isVideoFullscreen && track != null && !isScreenSaverActive
  )

  BackHandler(enabled = isVideoFullscreen && !isScreenSaverActive) {
    exitVideoFullscreen()
  }

  BackHandler(enabled = !isVideoFullscreen && !isScreenSaverActive && musicModeProgress.value <= 0.1f) {
    onLeaveRoom()
  }

  // Tactile countdown heartbeat & execution lock pulse
  var lastTickSecond by remember { mutableLongStateOf(-1L) }
  var lastConfirmedTarget by remember { mutableLongStateOf(-1L) }
  LaunchedEffect(uiState.activeCountdown?.remainingMs, uiState.activeCountdown?.effectiveTargetTimeMs) {
    val cd = uiState.activeCountdown
    if (cd == null) {
      lastTickSecond = -1L
      return@LaunchedEffect
    }
    val wholeSec = cd.remainingMs / 1000L
    if (cd.remainingMs > 60L && wholeSec != lastTickSecond) {
      lastTickSecond = wholeSec
      haptics.tick()
    }
    if (cd.remainingMs <= 30L && lastConfirmedTarget != cd.effectiveTargetTimeMs) {
      lastConfirmedTarget = cd.effectiveTargetTimeMs
      haptics.confirm()
    }
  }

  LaunchedEffect(uiState.errorMessage) {
    if (uiState.errorMessage != null) {
      haptics.reject()
    }
  }

  DisposableEffect(uiState.isWakeLockActive) {
    val activity = context as? Activity
    if (uiState.isWakeLockActive) {
      activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    onDispose {
      activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
  }

  val bgActivity =
    when {
      uiState.activeCountdown != null -> 1.0f
      track?.isPlaying == true && uiState.playerProgress.playerState == 1 -> 0.85f
      track != null -> 0.6f
      else -> 0.42f
    }

  var rootWidthPx by remember { mutableFloatStateOf(0f) }
  var rootHeightPx by remember { mutableFloatStateOf(0f) }
  var topBarBottomPx by remember { mutableFloatStateOf(0f) }
  var roomVideoSlotBounds by remember { mutableStateOf(Rect.Zero) }
  var musicModeVideoSlotBounds by remember { mutableStateOf(Rect.Zero) }
  var musicModeHeroExpanded by remember { mutableStateOf(true) }

  val pMorph = musicModeProgress.value
  val pillVisible = track != null && !isVideoFullscreen && !isScreenSaverActive && pMorph < 0.98f
  val prewarmedBackdrop = rememberPrewarmedBlurredArtwork(track?.thumbnailUrl)
  val topBarBottomDp = with(density) { topBarBottomPx.toDp() }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .onGloballyPositioned { coords ->
          rootWidthPx = coords.size.width.toFloat()
          rootHeightPx = coords.size.height.toFloat()
        },
  ) {
    // LAYER 0: Main Room Screen (live monochromatic gradient + Scaffold + Scrollable content)
    MonochromaticLiveBackground(
      activityLevel = bgActivity,
      modifier =
        Modifier.fillMaxSize()
          .zIndex(0f)
          .graphicsLayer {
            if (pMorph > 0.001f) {
              val s = 1f - 0.03f * pMorph
              scaleX = s
              scaleY = s
            }
          },
    ) {
      Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets =
          WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
        topBar = {
          RoomTopBar(
            roomCode = uiState.roomCode,
            deviceCount = members.size.coerceAtLeast(1),
            hasAvailableUpdate = uiState.availableUpdate != null,
            onOpenSettings = {
              haptics.tap()
              showSettingsDialog = true
            },
            onEnterScreenSaver = {
              haptics.confirm()
              onSetScreenSaverActive(true)
            },
            onShowQr = {
              haptics.tap()
              showQrDialog = true
            },
            onLeaveRoom = {
              haptics.tap()
              onLeaveRoom()
            },
            modifier =
              Modifier.onGloballyPositioned { coords ->
                topBarBottomPx = coords.boundsInRoot().bottom
              },
          )
        },
      ) { innerPadding ->
        BoxWithConstraints(
          modifier = Modifier.fillMaxSize().padding(innerPadding),
        ) {
          val isWide = maxWidth >= 840.dp
          val extraBottomDp = if (track != null) 104.dp else 14.dp

          if (isWide) {
            Row(
              modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp),
              horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
              Column(
                modifier = Modifier.weight(1.05f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                RoomPrimaryColumn(
                  uiState = uiState,
                  onReportVideoSlotBounds = { roomVideoSlotBounds = it },
                  onUnlockSpeakers = onUnlockSpeakers,
                  onSchedulePlay = onSchedulePlay,
                  onSchedulePause = onSchedulePause,
                  onScheduleSeek = onScheduleSeek,
                  onPlayNext = onPlayNext,
                  hasQueueItems = hasNextTrack,
                  onForceScheduleAnyway = onForceScheduleAnyway,
                  isHost = isHost,
                  allReady = allReady,
                  onDismissError = onDismissError,
                  onDismissStatusBanner = onDismissStatusBanner,
                  onDismissUpdateBanner = onDismissUpdateBanner,
                )
                Spacer(Modifier.height(extraBottomDp))
              }

              Column(
                modifier =
                  Modifier.weight(0.95f)
                    .verticalScroll(rememberScrollState(), enabled = !isQueueDragging),
                verticalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                SecondaryTabsSection(
                  selectedTab = selectedTab,
                  onSelectTab = { selectedTab = it },
                  queueCount = queue.size,
                  deviceCount = members.size,
                  uiState = uiState,
                  isHost = isHost,
                  delaySeconds = delaySeconds,
                  onPlayNext = onPlayNext,
                  onPlayQueueItem = onPlayQueueItem,
                  onMoveQueueTo = onMoveQueueTo,
                  onQueueDragActiveChanged = { isQueueDragging = it },
                  onRemoveQueueItem = onRemoveQueueItem,
                  onClearQueue = onClearQueue,
                  onToggleAutoplay = onToggleAutoplay,
                  onSearchQueryChange = onSearchQueryChange,
                  onSearchFilterChange = onSearchFilterChange,
                  onSearchSubmit = onSearchSubmit,
                  onAddSearchResult = onAddSearchResult,
                  onDelayChange = onDelayChange,
                  onAdjustManualOffset = onAdjustManualOffset,
                  onResetManualOffset = onResetManualOffset,
                  onTriggerNtpResync = onTriggerNtpResync,
                )
                Spacer(Modifier.height(extraBottomDp))
              }
            }
          } else {
            Column(
              modifier =
                Modifier.fillMaxSize()
                  .verticalScroll(rememberScrollState(), enabled = !isQueueDragging)
                  .padding(horizontal = 16.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              RoomPrimaryColumn(
                uiState = uiState,
                onReportVideoSlotBounds = { roomVideoSlotBounds = it },
                onUnlockSpeakers = onUnlockSpeakers,
                onSchedulePlay = onSchedulePlay,
                onSchedulePause = onSchedulePause,
                onScheduleSeek = onScheduleSeek,
                onPlayNext = onPlayNext,
                hasQueueItems = hasNextTrack,
                onForceScheduleAnyway = onForceScheduleAnyway,
                isHost = isHost,
                allReady = allReady,
                onDismissError = onDismissError,
                onDismissStatusBanner = onDismissStatusBanner,
                onDismissUpdateBanner = onDismissUpdateBanner,
              )

              SecondaryTabsSection(
                selectedTab = selectedTab,
                onSelectTab = { selectedTab = it },
                queueCount = queue.size,
                deviceCount = members.size,
                uiState = uiState,
                isHost = isHost,
                delaySeconds = delaySeconds,
                onPlayNext = onPlayNext,
                onPlayQueueItem = onPlayQueueItem,
                onMoveQueueTo = onMoveQueueTo,
                onQueueDragActiveChanged = { isQueueDragging = it },
                onRemoveQueueItem = onRemoveQueueItem,
                onClearQueue = onClearQueue,
                onToggleAutoplay = onToggleAutoplay,
                onSearchQueryChange = onSearchQueryChange,
                onSearchFilterChange = onSearchFilterChange,
                onSearchSubmit = onSearchSubmit,
                onAddSearchResult = onAddSearchResult,
                onDelayChange = onDelayChange,
                onAdjustManualOffset = onAdjustManualOffset,
                onResetManualOffset = onResetManualOffset,
                onTriggerNtpResync = onTriggerNtpResync,
              )

              Spacer(Modifier.height(extraBottomDp))
            }
          }
        }
      }
    }

    // Determine exact placement for the SINGLE stationary root YouTubePlayerWebView
    val showFullscreenWebView =
      isVideoFullscreen && !isScreenSaverActive && track != null && rootWidthPx > 0f && rootHeightPx > 0f
    val showMusicModeVideo =
      !isVideoFullscreen && !isScreenSaverActive && pMorph >= 0.72f && isVideoTrack && musicModeVideoSlotBounds.width > 8f
    val roomSlotInViewport =
      pMorph < 0.36f &&
        !isVideoFullscreen &&
        !isScreenSaverActive &&
        roomVideoSlotBounds.width > 8f &&
        roomVideoSlotBounds.bottom > topBarBottomPx &&
        roomVideoSlotBounds.top < rootHeightPx

    val roomSlotFadeAlpha = (1f - pMorph * 2.8f).coerceIn(0f, 1f)
    val musicModeVideoAlpha by
      animateFloatAsState(
        targetValue = if (showMusicModeVideo) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "music_mode_video_alpha",
      )

    // LAYER 1 / 11 / 12: SINGLE STATIONARY WebView — NEVER reparented or destroyed across mode switches.
    // When in Room Mode, the clipping container starts right below RoomTopBar so scrolling clips cleanly
    // behind the top bar while keeping the player aspect ratio 100% locked.
    val webViewZIndex =
      when {
        showFullscreenWebView -> 12f
        showMusicModeVideo -> 11f
        roomSlotInViewport -> 1f
        else -> 0.2f
      }
    Box(
      modifier =
        if (roomSlotInViewport) {
          Modifier.fillMaxSize().zIndex(webViewZIndex).padding(top = topBarBottomDp).clipToBounds()
        } else {
          Modifier.fillMaxSize().zIndex(webViewZIndex)
        },
    ) {
      val webViewModifier =
        when {
          showFullscreenWebView ->
            Modifier.fillMaxSize().alpha(1f)
          showMusicModeVideo -> {
            val wDp = with(density) { musicModeVideoSlotBounds.width.toDp() }
            val hDp = with(density) { musicModeVideoSlotBounds.height.toDp() }
            val corner = if (musicModeHeroExpanded) 26.dp else 14.dp
            Modifier
              .offset {
                IntOffset(
                  musicModeVideoSlotBounds.left.roundToInt(),
                  musicModeVideoSlotBounds.top.roundToInt(),
                )
              }
              .size(wDp, hDp)
              .clip(RoundedCornerShape(corner))
              .alpha(musicModeVideoAlpha)
          }
          roomSlotInViewport -> {
            val wDp = with(density) { roomVideoSlotBounds.width.toDp() }
            val hDp = with(density) { roomVideoSlotBounds.height.toDp() }
            Modifier
              .offset {
                IntOffset(
                  roomVideoSlotBounds.left.roundToInt(),
                  (roomVideoSlotBounds.top - topBarBottomPx).roundToInt(),
                )
              }
              .size(wDp, hDp)
              .clip(MaterialTheme.shapes.medium)
              .alpha(roomSlotFadeAlpha)
          }
          else ->
            Modifier.size(1.dp).alpha(0.01f)
        }

      YouTubePlayerWebView(
        bridge = youTubeBridge,
        modifier = webViewModifier,
      )
    }

    // LAYER 2: RoomScreen video HUD overlay (clips seamlessly below top bar, no ratio distortion on scroll)
    if (roomSlotInViewport && roomSlotFadeAlpha > 0.01f) {
      val wDp = with(density) { roomVideoSlotBounds.width.toDp() }
      val hDp = with(density) { roomVideoSlotBounds.height.toDp() }
      Box(
        modifier =
          Modifier.fillMaxSize()
            .zIndex(2f)
            .padding(top = topBarBottomDp)
            .clipToBounds(),
      ) {
        Box(
          modifier =
            Modifier
              .offset {
                IntOffset(
                  roomVideoSlotBounds.left.roundToInt(),
                  (roomVideoSlotBounds.top - topBarBottomPx).roundToInt(),
                )
              }
              .size(wDp, hDp)
              .clip(MaterialTheme.shapes.medium)
              .graphicsLayer { alpha = roomSlotFadeAlpha },
        ) {
          if (track == null) {
            Box(
              modifier =
                Modifier.fillMaxSize()
                  .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f)),
              contentAlignment = Alignment.Center,
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(20.dp),
              ) {
                Text(
                  text = "No Track Loaded",
                  style = MaterialTheme.typography.titleLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "Search YT Music below or share directly from YouTube.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          if (uiState.isPrimingLocal) {
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f),
              shape = CircleShape,
              modifier = Modifier.align(Alignment.Center),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                LoadingIndicator(
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(26.dp),
                )
                Text(
                  text = "Priming audio...",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }

          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.84f),
            shape = CircleShape,
            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
          ) {
            Text(
              text = ClockFormatter.formatWallClockWithMillis(uiState.syncedNowMs),
              fontFamily = JetBrainsMonoFontFamily,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }

          if (track != null) {
            val expandBtnInt = remember { MutableInteractionSource() }
            Surface(
              onClick = {
                haptics.confirm()
                enterVideoFullscreen(fromMusicMode = false)
              },
              interactionSource = expandBtnInt,
              color = Color.Black.copy(alpha = 0.56f),
              shape = CircleShape,
              modifier =
                Modifier.align(Alignment.BottomEnd)
                  .padding(10.dp)
                  .size(48.dp)
                  .expressivePressScale(expandBtnInt)
                  .testTag("video_player_fullscreen_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Default.Fullscreen,
                  contentDescription = "Open fullscreen video player",
                  tint = Color.White,
                  modifier = Modifier.size(22.dp),
                )
              }
            }
          }
        }
      }
    }

    if (pMorph > 0.002f && !isVideoFullscreen && !isScreenSaverActive) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .zIndex(9f)
            .background(Color.Black.copy(alpha = 0.36f * pMorph)),
      )
    }

    // LAYER 5: Fixed M3 Expressive Floating Bottom Music Pill (CD spin + faded marquee + 3 controls)
    if (pillVisible && track != null) {
      FloatingMusicPill(
        track = track,
        hasNext = hasNextTrack,
        morphProgress = pMorph,
        onOpenMusicMode = { animateMusicModeTo(1f) },
        onDragProgressDelta = ::onMorphDragDelta,
        onDragProgressEnd = ::onExpandDragEnd,
        onSchedulePlay = onSchedulePlay,
        onSchedulePause = onSchedulePause,
        onSchedulePrevious = onSchedulePrevious,
        onPlayNext = onPlayNext,
        modifier = Modifier.zIndex(5f).align(Alignment.BottomCenter),
      )
    }

    // LAYER 10: Morphing Music Mode Sheet (unmounts cleanly at pMorph <= 0.004f with zero residue)
    if (pMorph > 0.004f && !isVideoFullscreen && !isScreenSaverActive) {
      Box(modifier = Modifier.fillMaxSize().zIndex(10f)) {
        MusicModeSheet(
          uiState = uiState,
          morphProgress = pMorph,
          prewarmedBackdrop = prewarmedBackdrop,
          onSetVideoFullscreen = { enter ->
            if (enter) enterVideoFullscreen(fromMusicMode = true) else exitVideoFullscreen()
          },
          onReportVideoSlotBounds = { musicModeVideoSlotBounds = it },
          onReportHeroExpanded = { musicModeHeroExpanded = it },
          onMorphDragDelta = ::onMorphDragDelta,
          onMorphDragEnd = ::onCollapseDragEnd,
          onDismissMusicMode = { animateMusicModeTo(0f) },
          onSchedulePlay = onSchedulePlay,
          onSchedulePause = onSchedulePause,
          onScheduleSeek = onScheduleSeek,
          onSchedulePrevious = onSchedulePrevious,
          onPlayNext = onPlayNext,
          onPlayQueueItem = onPlayQueueItem,
          onMoveQueueTo = onMoveQueueTo,
          onRemoveQueueItem = onRemoveQueueItem,
        )
      }
    }

    // LAYER 13: Video Gesture + Fullscreen Button overlay positioned directly over Music Mode Video WebView
    if (showMusicModeVideo) {
      val wDp = with(density) { musicModeVideoSlotBounds.width.toDp() }
      val hDp = with(density) { musicModeVideoSlotBounds.height.toDp() }
      val corner = if (musicModeHeroExpanded) 26.dp else 14.dp
      MusicModeVideoOverlayLayer(
        hasNext = hasNextTrack,
        showFullscreenButton = musicModeHeroExpanded,
        onEnterFullscreen = { enterVideoFullscreen(fromMusicMode = true) },
        onMorphDragDelta = ::onMorphDragDelta,
        onMorphDragEnd = ::onCollapseDragEnd,
        onSchedulePrevious = onSchedulePrevious,
        onPlayNext = onPlayNext,
        modifier =
          Modifier.zIndex(13f)
            .offset {
              IntOffset(
                musicModeVideoSlotBounds.left.roundToInt(),
                musicModeVideoSlotBounds.top.roundToInt(),
              )
            }
            .size(wDp, hDp)
            .clip(RoundedCornerShape(corner)),
      )
    }

    // LAYER 11.5 & 14: Definite Landscape Video Fullscreen backing + YouTube-style Controls with fade transition
    AnimatedVisibility(
      visible = showFullscreenWebView && track != null,
      enter = fadeIn(tween(240, easing = FastOutSlowInEasing)),
      exit = fadeOut(tween(240, easing = FastOutSlowInEasing)),
      modifier = Modifier.fillMaxSize().zIndex(14f),
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
        if (track != null) {
          LandscapeVideoFullscreenControlsOverlay(
            track = track,
            queue = queue,
            uiState = uiState,
            onSchedulePlay = onSchedulePlay,
            onSchedulePause = onSchedulePause,
            onScheduleSeek = onScheduleSeek,
            onSchedulePrevious = onSchedulePrevious,
            onPlayNext = onPlayNext,
            onPlayQueueItem = onPlayQueueItem,
            onMoveQueueTo = onMoveQueueTo,
            onRemoveQueueItem = onRemoveQueueItem,
            onExitFullscreen = {
              haptics.tap()
              exitVideoFullscreen()
            },
          )
        }
      }
    }

    // LAYER 20: Pure OLED Black Screen Saver Overlay (single-tap clock/media toggle, double-tap exit)
    AnimatedVisibility(
      visible = isScreenSaverActive,
      enter = fadeIn(tween(360, easing = FastOutSlowInEasing)),
      exit = fadeOut(tween(300, easing = FastOutSlowInEasing)),
      modifier = Modifier.fillMaxSize().zIndex(20f),
    ) {
      ScreenSaverOverlay(
        uiState = uiState,
        onSchedulePlay = onSchedulePlay,
        onSchedulePause = onSchedulePause,
        onScheduleSeek = onScheduleSeek,
        onSchedulePrevious = onSchedulePrevious,
        onPlayNext = onPlayNext,
        onExitScreenSaver = { onSetScreenSaverActive(false) },
      )
    }
  }

  if (showQrDialog) {
    ShareRoomDialog(
      roomCode = uiState.roomCode,
      inviteUrl = uiState.inviteUrl,
      qrBitmap = uiState.qrBitmap,
      onCopyLink = { clipboard.setText(AnnotatedString(uiState.inviteUrl)) },
      onDismiss = { showQrDialog = false },
    )
  }

  if (showSettingsDialog) {
    RoomSettingsDialog(
      uiState = uiState,
      onDelayChange = onDelayChange,
      onAdjustManualOffset = onAdjustManualOffset,
      onResetManualOffset = onResetManualOffset,
      onScreenSaverVisibilitySecondsChange = onScreenSaverVisibilitySecondsChange,
      onToggleAutoplay = onToggleAutoplay,
      onOpenScreenSaver = { onSetScreenSaverActive(true) },
      onTriggerNtpResync = onTriggerNtpResync,
      onUnlockSpeakers = onUnlockSpeakers,
      onShowQr = { showQrDialog = true },
      onCheckForUpdates = onCheckForUpdates,
      onNotificationPermissionChanged = onNotificationPermissionChanged,
      onLeaveRoom = onLeaveRoom,
      onDismiss = { showSettingsDialog = false },
    )
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SecondaryTabsSection(
  selectedTab: Int,
  onSelectTab: (Int) -> Unit,
  queueCount: Int,
  deviceCount: Int,
  uiState: SyncWaveUiState,
  isHost: Boolean,
  delaySeconds: Double,
  onPlayNext: () -> Unit,
  onPlayQueueItem: (String) -> Unit,
  onMoveQueueTo: (String, Int) -> Unit,
  onQueueDragActiveChanged: (Boolean) -> Unit,
  onRemoveQueueItem: (String) -> Unit,
  onClearQueue: () -> Unit,
  onToggleAutoplay: (Boolean) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onSearchFilterChange: (MusicSearchFilter) -> Unit,
  onSearchSubmit: () -> Unit,
  onAddSearchResult: (MusicSearchResult, Boolean) -> Unit,
  onDelayChange: (Double) -> Unit,
  onAdjustManualOffset: (Long) -> Unit,
  onResetManualOffset: () -> Unit,
  onTriggerNtpResync: () -> Unit,
) {
  val haptics = rememberSyncHaptics()

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
      val tabs =
        listOf(
          Triple("Queue ($queueCount)", Icons.Default.QueueMusic, "tab_queue"),
          Triple("YT Music", Icons.Default.Search, "tab_search"),
          Triple("Sync ($deviceCount)", Icons.Default.SpeakerGroup, "tab_devices"),
        )
      tabs.forEachIndexed { idx, (label, icon, tag) ->
        val shapes =
          when (idx) {
            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
            tabs.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
          }
        ToggleButton(
          checked = selectedTab == idx,
          onCheckedChange = {
            haptics.toggle(true)
            onSelectTab(idx)
          },
          shapes = shapes,
          colors =
            ToggleButtonDefaults.toggleButtonColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f),
              contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
              checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
              checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
          modifier = Modifier.weight(1f).height(48.dp).testTag(tag),
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(5.dp))
          Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }

    AnimatedContent(
      targetState = selectedTab,
      transitionSpec = {
        fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith
          fadeOut(tween(180, easing = FastOutSlowInEasing))
      },
      label = "room_secondary_tab_fade",
    ) { tabIndex ->
      when (tabIndex) {
        0 -> {
          RoomQueueCard(
            queue = uiState.roomSnapshot?.queue.orEmpty(),
            isHost = isHost,
            autoplayEnabled = uiState.roomSnapshot?.autoplayEnabled ?: true,
            autoplaySuggestion = uiState.roomSnapshot?.autoplaySuggestion,
            hasCurrentTrack = uiState.roomSnapshot?.currentTrack != null,
            onToggleAutoplay = onToggleAutoplay,
            onPlayNext = onPlayNext,
            onPlayQueueItem = onPlayQueueItem,
            onMoveQueueTo = onMoveQueueTo,
            onDragActiveChanged = onQueueDragActiveChanged,
            onRemoveItem = onRemoveQueueItem,
            onClearQueue = onClearQueue,
          )
        }
        1 -> {
          YouTubeMusicSearchCard(
            query = uiState.searchQuery,
            selectedFilter = uiState.searchFilter,
            results = uiState.searchResults,
            isSearching = uiState.isSearchingMusic,
            addingResultId = uiState.addingResultId,
            onQueryChange = onSearchQueryChange,
            onFilterChange = onSearchFilterChange,
            onSearchSubmit = onSearchSubmit,
            onAddToQueue = { item -> onAddSearchResult(item, false) },
            onPlayNow = { item -> onAddSearchResult(item, true) },
          )
        }
        else -> {
          RoomRosterAndControls(
            members = uiState.roomSnapshot?.members.orEmpty(),
            isHost = isHost,
            delaySeconds = delaySeconds,
            manualOffsetMs = uiState.manualOffsetMs,
            localClockOffsetMs = uiState.clockOffsetMs,
            localRttMs = uiState.rttMs,
            onDelayChange = onDelayChange,
            onAdjustManualOffset = onAdjustManualOffset,
            onResetManualOffset = onResetManualOffset,
            onTriggerNtpResync = onTriggerNtpResync,
          )
        }
      }
    }
  }
}

@Composable
private fun RoomTopBar(
  roomCode: String,
  deviceCount: Int,
  hasAvailableUpdate: Boolean,
  onOpenSettings: () -> Unit,
  onEnterScreenSaver: () -> Unit,
  onShowQr: () -> Unit,
  onLeaveRoom: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptics = rememberSyncHaptics()
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
          )
          .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      // Top-left corner: Hamburger menu button for scrollable Room & Sync Settings dialog
      val menuInteraction = remember { MutableInteractionSource() }
      Box {
        FilledTonalIconButton(
          onClick = {
            haptics.tap()
            onOpenSettings()
          },
          interactionSource = menuInteraction,
          colors =
            IconButtonDefaults.filledTonalIconButtonColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
              contentColor = MaterialTheme.colorScheme.onSurface,
            ),
          modifier =
            Modifier.size(48.dp)
              .expressivePressScale(menuInteraction)
              .testTag("hamburger_menu_button"),
        ) {
          Icon(
            imageVector = Icons.Default.Menu,
            contentDescription = "Open room settings",
            modifier = Modifier.size(22.dp),
          )
        }
        if (hasAvailableUpdate) {
          Box(
            modifier =
              Modifier.align(Alignment.TopEnd)
                .padding(4.dp)
                .size(10.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .testTag("hamburger_update_dot"),
          )
        }
      }

      val qrInteraction = remember { MutableInteractionSource() }
      Surface(
        onClick = onShowQr,
        interactionSource = qrInteraction,
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = CircleShape,
        modifier =
          Modifier.heightIn(min = 48.dp)
            .expressivePressScale(qrInteraction)
            .testTag("share_qr_button"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(
            imageVector = Icons.Default.QrCode2,
            contentDescription = "Show room QR code",
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = roomCode,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
      }

      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
        shape = CircleShape,
      ) {
        Text(
          text = "$deviceCount ${if (deviceCount == 1) "Device" else "Devices"}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
        )
      }

      // Screen Saver button filling the free space where Ready used to sit
      val saverInteraction = remember { MutableInteractionSource() }
      Surface(
        onClick = onEnterScreenSaver,
        interactionSource = saverInteraction,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
        shape = CircleShape,
        modifier =
          Modifier.weight(1f)
            .height(48.dp)
            .expressivePressScale(saverInteraction)
            .testTag("screensaver_button"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
        ) {
          Icon(
            imageVector = Icons.Default.Bedtime,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(5.dp))
          FadedEdgeMarqueeText(
            text = "Screen Saver",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.weight(1f, fill = false),
          )
        }
      }

      val leaveInteraction = remember { MutableInteractionSource() }
      FilledTonalIconButton(
        onClick = onLeaveRoom,
        interactionSource = leaveInteraction,
        colors =
          IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ),
        modifier =
          Modifier.size(48.dp)
            .expressivePressScale(leaveInteraction)
            .testTag("leave_room_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ExitToApp,
          contentDescription = "Leave room",
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RoomPrimaryColumn(
  uiState: SyncWaveUiState,
  onReportVideoSlotBounds: (Rect) -> Unit,
  onUnlockSpeakers: () -> Unit,
  onSchedulePlay: () -> Unit,
  onSchedulePause: () -> Unit,
  onScheduleSeek: (Double) -> Unit,
  onPlayNext: () -> Unit,
  hasQueueItems: Boolean,
  onForceScheduleAnyway: () -> Unit,
  isHost: Boolean,
  allReady: Boolean,
  onDismissError: () -> Unit,
  onDismissStatusBanner: () -> Unit,
  onDismissUpdateBanner: () -> Unit,
) {
  val track = uiState.roomSnapshot?.currentTrack
  val haptics = rememberSyncHaptics()

  AnimatedVisibility(
    visible = uiState.errorMessage != null,
    enter = fadeIn(tween(220)) + expandVertically(),
    exit = fadeOut(tween(180)) + shrinkVertically(),
  ) {
    uiState.errorMessage?.let { err ->
      Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.medium,
        modifier =
          Modifier.fillMaxWidth().clickable {
            haptics.tap()
            onDismissError()
          },
      ) {
        Text(
          text = "$err (Tap to dismiss)",
          color = MaterialTheme.colorScheme.onErrorContainer,
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.padding(14.dp),
        )
      }
    }
  }

  AnimatedVisibility(
    visible = uiState.statusBanner != null,
    enter = fadeIn(tween(220)) + expandVertically(),
    exit = fadeOut(tween(180)) + shrinkVertically(),
  ) {
    uiState.statusBanner?.let { banner ->
      Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier =
          Modifier.fillMaxWidth().clickable {
            haptics.tap()
            onDismissStatusBanner()
          },
      ) {
        FadedEdgeMarqueeText(
          text = "$banner (Tap to dismiss)",
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          modifier = Modifier.padding(12.dp),
        )
      }
    }
  }

  val activeUpdate =
    uiState.availableUpdate?.takeIf { it.latestVersion != uiState.dismissedUpdateVersion }
  AnimatedVisibility(
    visible = activeUpdate != null,
    enter = fadeIn(tween(220)) + expandVertically(),
    exit = fadeOut(tween(180)) + shrinkVertically(),
  ) {
    activeUpdate?.let { update ->
      UpdateAvailableBanner(
        update = update,
        onDismiss = onDismissUpdateBanner,
      )
    }
  }

  // Prominent M3 Expressive Audio Unlock Gate
  AnimatedVisibility(visible = !uiState.isAudioUnlocked) {
    val unlockInteraction = remember { MutableInteractionSource() }
    Card(
      colors =
        CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f)
        ),
      shape = MaterialTheme.shapes.large,
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier =
              Modifier.size(44.dp)
                .clip(MaterialShapes.Sunny.toShape())
                .background(MaterialTheme.colorScheme.tertiary),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Default.VolumeUp,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onTertiary,
              modifier = Modifier.size(22.dp),
            )
          }
          Column {
            Text(
              text = "Unlock Audio",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Text(
              text = "Required once so scheduled playback auto-starts on this speaker.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
            )
          }
        }
        Button(
          onClick = {
            haptics.confirm()
            onUnlockSpeakers()
          },
          interactionSource = unlockInteraction,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.tertiary,
              contentColor = MaterialTheme.colorScheme.onTertiary,
            ),
          shape = CircleShape,
          modifier =
            Modifier.fillMaxWidth()
              .height(56.dp)
              .expressivePressScale(unlockInteraction)
              .testTag("unlock_speakers_button"),
        ) {
          Icon(Icons.Default.VolumeUp, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text(
            text = "Tap to Unlock Speakers",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }

  // Alarm-Style Scheduling Banner with M3 Expressive LinearWavyProgressIndicator
  AnimatedVisibility(visible = uiState.activeCountdown != null) {
    uiState.activeCountdown?.let { countdown ->
      val progress =
        (1f - (countdown.remainingMs.toFloat() / countdown.totalLeadMs.coerceAtLeast(1L).toFloat()))
          .coerceIn(0f, 1f)
      val formattedSeconds = String.format("-%.2fs", countdown.remainingMs / 1000.0)

      Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().testTag("schedule_countdown_banner"),
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Default.Alarm,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Text(
                text =
                  "Scheduled ${countdown.command.action.name} at ${
                    ClockFormatter.formatWallClockShort(countdown.command.targetExecutionTime)
                  }",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
            Text(
              text = formattedSeconds,
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.Bold,
              style = MaterialTheme.typography.headlineMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }

          LinearWavyProgressIndicator(
            progress = { progress },
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.fillMaxWidth(),
          )

          Text(
            text =
              "Target ${
                ClockFormatter.formatTrackSeconds(countdown.command.targetPositionSeconds)
              } · Acoustic ${ClockFormatter.formatSignedMs(uiState.manualOffsetMs)} · By ${countdown.command.issuedBy}",
            fontFamily = JetBrainsMonoFontFamily,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
          )
        }
      }
    }
  }

  // Clean Expressive Center Player Card (no URL input box, no sample chips, no cheap visualizer)
  val measuredRatio =
    rememberArtworkAspectRatio(
      imageUrl = track?.thumbnailUrl,
      isVideo = track?.isVideo == true,
    )
  val animatedPlayerAspectRatio by
    animateFloatAsState(
      targetValue = if (track == null) 16f / 9f else measuredRatio,
      animationSpec =
        spring(
          dampingRatio = 0.88f,
          stiffness = Spring.StiffnessMediumLow,
        ),
      label = "room_player_aspect_ratio",
    )

  Card(
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.86f)
      ),
    shape = MaterialTheme.shapes.extraLarge,
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Measured anchor box for the single stationary root YouTubePlayerWebView
      Box(
        modifier =
          Modifier.align(Alignment.CenterHorizontally)
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .aspectRatio(animatedPlayerAspectRatio)
            .clip(MaterialTheme.shapes.medium)
            .background(Color.Black)
            .onGloballyPositioned { coords ->
              onReportVideoSlotBounds(coords.boundsInRoot())
            },
      )

      AnimatedContent(
        targetState = (track?.title ?: "Ready for YouTube or YT Music") to track,
        transitionSpec = {
          fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith
            fadeOut(tween(180, easing = FastOutSlowInEasing))
        },
        label = "room_player_track_meta",
      ) { (displayTitle, currentTrack) ->
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
          FadedEdgeMarqueeText(
            text = displayTitle,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          if (currentTrack != null) {
            val sub = buildString {
              if (currentTrack.artist.isNotBlank()) append("${currentTrack.artist} · ")
              append("Added by ${currentTrack.submittedBy}")
            }
            FadedEdgeMarqueeText(
              text =
                if (uiState.isPrimingLocal) "Pre-buffering & waking audio decoder..."
                else sub,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Normal,
              color =
                if (uiState.isPrimingLocal) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      val duration =
        (track?.durationSeconds ?: 0.0)
          .coerceAtLeast(uiState.playerProgress.durationSeconds)
          .takeIf { it.isFinite() && it > 0.0 } ?: 0.0
      val currentPos =
        uiState.playerProgress.currentTimeSeconds.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
      var isDragging by remember { mutableStateOf(false) }
      var dragPos by remember { mutableFloatStateOf(0f) }
      var lastSeekHapticSec by remember { mutableIntStateOf(-1) }

      if (track != null && duration > 1.0) {
        Column {
          Slider(
            value =
              if (isDragging) dragPos.coerceIn(0f, duration.toFloat())
              else currentPos.toFloat().coerceIn(0f, duration.toFloat()),
            onValueChange = {
              isDragging = true
              dragPos = it
              val sec = it.toInt()
              if (sec != lastSeekHapticSec) {
                lastSeekHapticSec = sec
                haptics.segmentTick()
              }
            },
            onValueChangeFinished = {
              isDragging = false
              haptics.confirm()
              onScheduleSeek(dragPos.toDouble())
            },
            valueRange = 0f..duration.toFloat(),
            colors =
              SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
              ),
            modifier = Modifier.fillMaxWidth().testTag("sync_seek_slider"),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text =
                ClockFormatter.formatTrackSeconds(
                  if (isDragging) dragPos.toDouble() else currentPos
                ),
              fontFamily = JetBrainsMonoFontFamily,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = ClockFormatter.formatTrackSeconds(duration),
              fontFamily = JetBrainsMonoFontFamily,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      // M3 Expressive Connected Transport Button Group with spring scale + haptics
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
      ) {
        val playInt = remember { MutableInteractionSource() }
        Button(
          onClick = {
            haptics.confirm()
            onSchedulePlay()
          },
          interactionSource = playInt,
          enabled = track != null,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          shape = ButtonGroupDefaults.connectedLeadingButtonShapes().shape,
          modifier =
            Modifier.weight(1.2f)
              .height(54.dp)
              .expressivePressScale(playInt)
              .testTag("sync_play_button"),
        ) {
          Icon(Icons.Default.PlayArrow, contentDescription = null)
          Spacer(Modifier.width(4.dp))
          Text(
            text = "Play",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }

        val pauseInt = remember { MutableInteractionSource() }
        FilledTonalButton(
          onClick = {
            haptics.confirm()
            onSchedulePause()
          },
          interactionSource = pauseInt,
          enabled = track != null,
          shape =
            if (hasQueueItems) ButtonGroupDefaults.connectedMiddleButtonShapes().shape
            else ButtonGroupDefaults.connectedTrailingButtonShapes().shape,
          colors =
            ButtonDefaults.filledTonalButtonColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
              contentColor = MaterialTheme.colorScheme.onSurface,
            ),
          modifier =
            Modifier.weight(1f)
              .height(54.dp)
              .expressivePressScale(pauseInt)
              .testTag("sync_pause_button"),
        ) {
          Icon(Icons.Default.Pause, contentDescription = null)
          Spacer(Modifier.width(4.dp))
          Text(
            text = "Pause",
            style = MaterialTheme.typography.titleMedium,
          )
        }

        if (hasQueueItems) {
          val nextInt = remember { MutableInteractionSource() }
          FilledTonalButton(
            onClick = {
              haptics.confirm()
              onPlayNext()
            },
            interactionSource = nextInt,
            shape = ButtonGroupDefaults.connectedTrailingButtonShapes().shape,
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
              ),
            modifier =
              Modifier.height(54.dp)
                .expressivePressScale(nextInt)
                .testTag("player_next_button"),
          ) {
            Icon(
              imageVector = Icons.Default.SkipNext,
              contentDescription = "Skip to next song in queue",
            )
          }
        }
      }

      if (isHost && track != null && !allReady) {
        val forceInt = remember { MutableInteractionSource() }
        FilledTonalButton(
          onClick = {
            haptics.confirm()
            onForceScheduleAnyway()
          },
          interactionSource = forceInt,
          colors =
            ButtonDefaults.filledTonalButtonColors(
              containerColor = MaterialTheme.colorScheme.tertiaryContainer,
              contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            ),
          shape = CircleShape,
          modifier =
            Modifier.fillMaxWidth()
              .height(50.dp)
              .expressivePressScale(forceInt)
              .testTag("force_schedule_button"),
        ) {
          Icon(
            imageVector = Icons.Default.FastForward,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = "Force Schedule Anyway",
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }
  }
}

@Composable
private fun ShareRoomDialog(
  roomCode: String,
  inviteUrl: String,
  qrBitmap: androidx.compose.ui.graphics.ImageBitmap?,
  onCopyLink: () -> Unit,
  onDismiss: () -> Unit,
) {
  val haptics = rememberSyncHaptics()
  var copied by remember { mutableStateOf(false) }

  LaunchedEffect(copied) {
    if (copied) {
      delay(1800L)
      copied = false
    }
  }

  Dialog(onDismissRequest = onDismiss) {
    Card(
      colors =
        CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
      shape = MaterialTheme.shapes.extraLarge,
    ) {
      Column(
        modifier = Modifier.padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Text(
          text = "Invite Friends to Sync",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "Scan with SyncWave or any phone camera — opens the app or live web room",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (qrBitmap != null) {
          Surface(
            color = Color.White,
            shape = MaterialTheme.shapes.large,
          ) {
            Image(
              bitmap = qrBitmap,
              contentDescription = "Room invite QR code",
              modifier = Modifier.size(210.dp).padding(14.dp),
            )
          }
        }

        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = CircleShape,
        ) {
          Text(
            text = "CODE: $roomCode",
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
          )
        }

        Text(
          text = inviteUrl,
          fontFamily = JetBrainsMonoFontFamily,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = {
              haptics.confirm()
              copied = true
              onCopyLink()
            },
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            shape = CircleShape,
            modifier = Modifier.weight(1f).height(48.dp).testTag("copy_invite_button"),
          ) {
            Icon(
              imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(if (copied) "Copied" else "Copy Link")
          }
          FilledTonalButton(
            onClick = {
              haptics.tap()
              onDismiss()
            },
            shape = CircleShape,
            modifier = Modifier.height(48.dp),
          ) {
            Text("Close")
          }
        }
      }
    }
  }
}
