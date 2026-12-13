package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SpeakerGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import com.example.sync.TrackInfo
import com.example.ui.components.FadedEdgeMarqueeText
import com.example.ui.components.buildTrimmedArtworkRequest
import com.example.ui.components.expressivePressScale
import com.example.ui.components.rememberSyncHaptics
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.SyncWaveUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * Pure OLED black (#000000) Screen Saver overlay:
 * - Features an AOD-style digital clock + date and an Android M3 Media Notification control card.
 * - Both elements gently drift across small coordinates to minimize OLED burn-in risk.
 * - Clock and controls auto-fade out after [uiState.screenSaverVisibilitySeconds] seconds of inactivity.
 * - Single tap on blank space fades clock & controls back in (or toggles them off);
 *   double tap anywhere on blank space exits Screen Saver completely.
 */
@Composable
fun ScreenSaverOverlay(
  uiState: SyncWaveUiState,
  onSchedulePlay: () -> Unit,
  onSchedulePause: () -> Unit,
  onScheduleSeek: (Double) -> Unit,
  onSchedulePrevious: () -> Unit,
  onPlayNext: () -> Unit,
  onExitScreenSaver: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current
  val haptics = rememberSyncHaptics()
  val visibilitySeconds = uiState.screenSaverVisibilitySeconds.coerceIn(2, 30)
  val track = uiState.roomSnapshot?.currentTrack
  val snap = uiState.roomSnapshot
  val hasNext =
    !snap?.queue.isNullOrEmpty() ||
      (track != null &&
        snap?.autoplayEnabled == true &&
        (snap.autoplaySuggestion != null || uiState.role == com.example.sync.DeviceRole.HOST))

  var controlsVisible by remember { mutableStateOf(true) }
  var interactionTick by remember { mutableIntStateOf(0) }
  var burnInStep by remember { mutableIntStateOf(0) }

  BackHandler {
    haptics.tap()
    onExitScreenSaver()
  }

  SystemScreenSaverImmersiveEffect(isActive = true)

  // Auto-fade clock & controls after configured inactivity duration (default 5s)
  LaunchedEffect(controlsVisible, interactionTick, visibilitySeconds) {
    if (controlsVisible) {
      delay(visibilitySeconds * 1000L)
      controlsVisible = false
    }
  }

  // Periodic OLED pixel-shift drift while clock/controls are visible + shift on re-appear
  LaunchedEffect(controlsVisible) {
    if (controlsVisible) {
      burnInStep++
      while (true) {
        delay(12_000L)
        burnInStep++
      }
    }
  }

  val clockShiftRadiusXPx = with(density) { 16.dp.toPx() }
  val clockShiftRadiusYPx = with(density) { 22.dp.toPx() }
  val cardShiftRadiusXPx = with(density) { 14.dp.toPx() }
  val cardShiftRadiusYPx = with(density) { 18.dp.toPx() }

  val angle = burnInStep * 1.15
  val targetClockOffset =
    IntOffset(
      x = (cos(angle) * clockShiftRadiusXPx).roundToInt(),
      y = (sin(angle * 0.85) * clockShiftRadiusYPx).roundToInt(),
    )
  val targetCardOffset =
    IntOffset(
      x = (sin(angle * 1.1 + PI / 3.0) * cardShiftRadiusXPx).roundToInt(),
      y = (cos(angle * 0.9 + PI / 4.0) * cardShiftRadiusYPx).roundToInt(),
    )

  val clockOffset by
    animateIntOffsetAsState(
      targetValue = targetClockOffset,
      animationSpec = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
      label = "oled_clock_shift",
    )
  val cardOffset by
    animateIntOffsetAsState(
      targetValue = targetCardOffset,
      animationSpec = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
      label = "oled_card_shift",
    )

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(Color.Black)
        .testTag("screensaver_overlay")
        .pointerInput(Unit) {
          detectTapGestures(
            onTap = {
              haptics.tap()
              if (controlsVisible) {
                controlsVisible = false
              } else {
                controlsVisible = true
                interactionTick++
              }
            },
            onDoubleTap = {
              haptics.confirm()
              onExitScreenSaver()
            },
          )
        },
  ) {
    AnimatedVisibility(
      visible = controlsVisible,
      enter = fadeIn(tween(durationMillis = 360, easing = FastOutSlowInEasing)),
      exit = fadeOut(tween(durationMillis = 520, easing = FastOutSlowInEasing)),
      modifier = Modifier.fillMaxSize(),
    ) {
      BoxWithConstraints(
        modifier =
          Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 20.dp),
      ) {
        val isCompactHeight = maxHeight < 460.dp

        if (isCompactHeight) {
          // Landscape / short screen layout: clock on left, media notification on right
          Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
          ) {
            AodClockBlock(
              epochMs = uiState.syncedNowMs,
              compact = true,
              modifier = Modifier.offset { clockOffset },
            )
            ScreenSaverMediaNotificationCard(
              track = track,
              roomCode = uiState.roomCode,
              deviceName = uiState.displayName.ifBlank { "This phone" },
              hasNext = hasNext,
              playerProgressSeconds = uiState.playerProgress.currentTimeSeconds,
              playerDurationSeconds = uiState.playerProgress.durationSeconds,
              playerState = uiState.playerProgress.playerState,
              onUserActivity = { interactionTick++ },
              onSchedulePlay = onSchedulePlay,
              onSchedulePause = onSchedulePause,
              onScheduleSeek = onScheduleSeek,
              onSchedulePrevious = onSchedulePrevious,
              onPlayNext = onPlayNext,
              modifier =
                Modifier.widthIn(max = 420.dp)
                  .weight(1f)
                  .offset { cardOffset },
            )
          }
        } else {
          // Portrait AOD lock-screen inspired layout (matching Android M3 AOD + media notification)
          Column(
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
          ) {
            Spacer(Modifier.height(12.dp))

            AodClockBlock(
              epochMs = uiState.syncedNowMs,
              compact = false,
              modifier = Modifier.offset { clockOffset },
            )

            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(18.dp),
              modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
            ) {
              ScreenSaverMediaNotificationCard(
                track = track,
                roomCode = uiState.roomCode,
                deviceName = uiState.displayName.ifBlank { "This phone" },
                hasNext = hasNext,
                playerProgressSeconds = uiState.playerProgress.currentTimeSeconds,
                playerDurationSeconds = uiState.playerProgress.durationSeconds,
                playerState = uiState.playerProgress.playerState,
                onUserActivity = { interactionTick++ },
                onSchedulePlay = onSchedulePlay,
                onSchedulePause = onSchedulePause,
                onScheduleSeek = onScheduleSeek,
                onSchedulePrevious = onSchedulePrevious,
                onPlayNext = onPlayNext,
                modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp).offset { cardOffset },
              )

              Text(
                text = "Tap blank space to hide · Double-tap to exit\nHold Vol+ for next · Hold Vol− for previous",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.40f),
                textAlign = TextAlign.Center,
              )
            }
          }
        }
      }
    }

    AnimatedVisibility(
      visible = uiState.screenSaverFeedbackLabel != null,
      enter = fadeIn(tween(180)),
      exit = fadeOut(tween(320)),
      modifier =
        Modifier.align(Alignment.TopCenter)
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(top = 28.dp),
    ) {
      uiState.screenSaverFeedbackLabel?.let { label ->
        Surface(
          color = Color(0xFF141B24).copy(alpha = 0.92f),
          shape = CircleShape,
          modifier =
            Modifier.border(
              width = 1.dp,
              color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
              shape = CircleShape,
            ).testTag("screensaver_volume_feedback_pill"),
        ) {
          Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun AodClockBlock(
  epochMs: Long,
  compact: Boolean,
  modifier: Modifier = Modifier,
) {
  val dateText =
    remember(epochMs / 60_000L) {
      SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date(epochMs))
    }
  val hourText =
    remember(epochMs / 60_000L) {
      SimpleDateFormat("hh", Locale.getDefault()).format(Date(epochMs))
    }
  val minuteText =
    remember(epochMs / 60_000L) {
      SimpleDateFormat("mm", Locale.getDefault()).format(Date(epochMs))
    }
  val amPmText =
    remember(epochMs / 60_000L) {
      SimpleDateFormat("a", Locale.getDefault()).format(Date(epochMs))
    }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp),
    modifier = modifier.testTag("screensaver_clock"),
  ) {
    Row(
      verticalAlignment = Alignment.Bottom,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = hourText,
        fontSize = if (compact) 74.sp else 96.sp,
        lineHeight = if (compact) 74.sp else 96.sp,
        fontWeight = FontWeight.Light,
        letterSpacing = (-2).sp,
        color = Color.White.copy(alpha = 0.94f),
      )
      Column(
        horizontalAlignment = Alignment.Start,
        modifier = Modifier.padding(bottom = if (compact) 6.dp else 10.dp),
      ) {
        Text(
          text = dateText,
          style = MaterialTheme.typography.bodyMedium,
          color = Color.White.copy(alpha = 0.68f),
          fontWeight = FontWeight.Medium,
        )
        Row(
          verticalAlignment = Alignment.Bottom,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = minuteText,
            fontSize = if (compact) 48.sp else 64.sp,
            lineHeight = if (compact) 50.sp else 66.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = (-1).sp,
            color = Color.White.copy(alpha = 0.90f),
          )
          Text(
            text = amPmText,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = JetBrainsMonoFontFamily,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
            modifier = Modifier.padding(bottom = 8.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun ScreenSaverMediaNotificationCard(
  track: TrackInfo?,
  roomCode: String,
  deviceName: String,
  hasNext: Boolean,
  playerProgressSeconds: Double,
  playerDurationSeconds: Double,
  playerState: Int,
  onUserActivity: () -> Unit,
  onSchedulePlay: () -> Unit,
  onSchedulePause: () -> Unit,
  onScheduleSeek: (Double) -> Unit,
  onSchedulePrevious: () -> Unit,
  onPlayNext: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val haptics = rememberSyncHaptics()
  val isActivelyPlaying = track?.isPlaying == true || playerState == 1
  val duration =
    (track?.durationSeconds ?: 0.0)
      .coerceAtLeast(playerDurationSeconds)
      .takeIf { it.isFinite() && it > 0.0 } ?: 0.0
  val currentPos =
    playerProgressSeconds.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0

  var isScrubbing by remember { mutableStateOf(false) }
  var dragPos by remember { mutableFloatStateOf(0f) }
  var lastTickSec by remember { mutableIntStateOf(-1) }

  val playButtonRadius by
    animateDpAsState(
      targetValue = if (isActivelyPlaying) 18.dp else 26.dp,
      animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
      label = "ss_play_morph_radius",
    )

  Surface(
    shape = RoundedCornerShape(28.dp),
    color = Color(0xFF0E1318),
    modifier =
      modifier
        .clip(RoundedCornerShape(28.dp))
        .border(
          width = 1.dp,
          color = Color.White.copy(alpha = 0.12f),
          shape = RoundedCornerShape(28.dp),
        )
        // Consume taps inside notification card so blank-space single/double tap doesn't toggle
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = { onUserActivity() },
        )
        .testTag("screensaver_media_card"),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      // Blurred/tinted artwork backdrop matching Android M3 media notification look
      if (!track?.thumbnailUrl.isNullOrBlank()) {
        AsyncImage(
          model = remember(track?.thumbnailUrl) { buildTrimmedArtworkRequest(context, track?.thumbnailUrl) },
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.matchParentSize(),
        )
      }

      Box(
        modifier =
          Modifier.matchParentSize().background(
            Brush.verticalGradient(
              listOf(
                Color.Black.copy(alpha = 0.44f),
                Color(0xFF090D12).copy(alpha = 0.72f),
                Color.Black.copy(alpha = 0.84f),
              )
            )
          )
      )

      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Top notification row: Music Note icon + Active speaker / room pill
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Default.MusicNote,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.92f),
            modifier = Modifier.size(20.dp),
          )
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
            shape = CircleShape,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Icon(
                imageVector = Icons.Default.SpeakerGroup,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(13.dp),
              )
              Text(
                text = "$roomCode · ${deviceName.take(14)}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }
        }

        // Middle row: Song Title & Artist + Play/Pause squircle button
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            FadedEdgeMarqueeText(
              text = track?.title ?: "No Track Loaded",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = Color.White,
            )
            FadedEdgeMarqueeText(
              text =
                if (track != null) track.artist.ifBlank { "Added by ${track.submittedBy}" }
                else "Search or share a track to begin playback",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Normal,
              color = Color.White.copy(alpha = 0.78f),
            )
          }

          val playInt = remember { MutableInteractionSource() }
          Surface(
            onClick = {
              onUserActivity()
              if (track != null) {
                haptics.confirm()
                if (isActivelyPlaying) onSchedulePause() else onSchedulePlay()
              }
            },
            enabled = track != null,
            interactionSource = playInt,
            shape = RoundedCornerShape(playButtonRadius),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier =
              Modifier.size(52.dp)
                .expressivePressScale(playInt)
                .testTag("screensaver_play_pause_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = if (isActivelyPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isActivelyPlaying) "Pause" else "Play",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(26.dp),
              )
            }
          }
        }

        // Bottom row: Skip Previous + Seek bar + Skip Next
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          IconButton(
            onClick = {
              onUserActivity()
              haptics.tick()
              onSchedulePrevious()
            },
            enabled = track != null,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .size(44.dp)
                .testTag("screensaver_prev_button"),
          ) {
            Icon(
              imageVector = Icons.Default.SkipPrevious,
              contentDescription = "Previous track",
              tint = Color.White.copy(alpha = if (track != null) 0.94f else 0.35f),
            )
          }

          Slider(
            value =
              when {
                track == null || duration <= 1.0 -> 0f
                isScrubbing -> dragPos.coerceIn(0f, duration.toFloat())
                else -> currentPos.toFloat().coerceIn(0f, duration.toFloat())
              },
            onValueChange = { value ->
              onUserActivity()
              isScrubbing = true
              dragPos = value
              val sec = value.toInt()
              if (sec != lastTickSec) {
                lastTickSec = sec
                haptics.segmentTick()
              }
            },
            onValueChangeFinished = {
              onUserActivity()
              isScrubbing = false
              if (track != null && duration > 1.0) {
                haptics.confirm()
                onScheduleSeek(dragPos.toDouble())
              }
            },
            enabled = track != null && duration > 1.0,
            valueRange = 0f..(if (duration > 1.0) duration.toFloat() else 1f),
            colors =
              SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = MaterialTheme.colorScheme.primaryContainer,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                disabledThumbColor = Color.White.copy(alpha = 0.3f),
                disabledActiveTrackColor = Color.White.copy(alpha = 0.2f),
                disabledInactiveTrackColor = Color.White.copy(alpha = 0.14f),
              ),
            modifier = Modifier.weight(1f).testTag("screensaver_seek_slider"),
          )

          IconButton(
            onClick = {
              onUserActivity()
              haptics.confirm()
              onPlayNext()
            },
            enabled = hasNext,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .size(44.dp)
                .testTag("screensaver_next_button"),
          ) {
            Icon(
              imageVector = Icons.Default.SkipNext,
              contentDescription = "Next track",
              tint = Color.White.copy(alpha = if (hasNext) 0.94f else 0.35f),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SystemScreenSaverImmersiveEffect(isActive: Boolean) {
  val context = LocalContext.current
  val view = LocalView.current
  val activity = context as? Activity

  DisposableEffect(isActive) {
    val window = activity?.window
    if (window != null && isActive) {
      val controller = WindowCompat.getInsetsController(window, view)
      controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      controller.hide(WindowInsetsCompat.Type.systemBars())
    }
    onDispose {
      if (window != null) {
        WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
      }
    }
  }
}
