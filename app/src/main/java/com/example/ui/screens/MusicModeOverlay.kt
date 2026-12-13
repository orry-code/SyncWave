package com.example.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.sync.DeviceRole
import com.example.sync.QueueItem
import com.example.sync.TrackInfo
import com.example.ui.components.ClockFormatter
import com.example.ui.components.FadedEdgeMarqueeText
import com.example.ui.components.ReorderableQueueLazyColumn
import com.example.ui.components.buildTrimmedArtworkRequest
import com.example.ui.components.expressivePressScale
import com.example.ui.components.rememberSyncHaptics
import com.example.ui.components.trimLetterboxBars
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.SyncWaveUiState
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * M3 Expressive Floating Bottom Music Pill (modeled after compact circular CD + marquee pill):
 * - Left: rotating circular album cover / video thumbnail while playing.
 * - Right top: horizontally marquee-scrolling song title & artist with faded edges.
 * - Right bottom: Previous, Play/Pause, Next controls.
 * - Gestures: tap or swipe UP to morph into Music Mode; swipe LEFT/RIGHT to change tracks.
 */
@Composable
fun FloatingMusicPill(
  track: TrackInfo,
  hasNext: Boolean,
  morphProgress: Float,
  onOpenMusicMode: () -> Unit,
  onDragProgressDelta: (Float) -> Unit,
  onDragProgressEnd: (Float) -> Unit,
  onSchedulePlay: () -> Unit,
  onSchedulePause: () -> Unit,
  onSchedulePrevious: () -> Unit,
  onPlayNext: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val density = LocalDensity.current
  val haptics = rememberSyncHaptics()
  val scope = rememberCoroutineScope()

  val isPlaying = track.isPlaying
  val pillAlpha = (1f - morphProgress * 2.2f).coerceIn(0f, 1f)
  if (pillAlpha <= 0.01f) return

  // Continuous spinning CD angle that freezes smoothly when paused
  var cdAngle by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(isPlaying) {
    if (!isPlaying) return@LaunchedEffect
    var lastNanos = 0L
    while (isActive) {
      withFrameNanos { frameNanos ->
        if (lastNanos != 0L) {
          val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
          cdAngle = (cdAngle + dtSec * 36f) % 360f
        }
        lastNanos = frameNanos
      }
    }
  }

  val horizontalSwipeX = remember { Animatable(0f) }
  val swipeThresholdPx = with(density) { 36.dp.toPx() }
  val maxElasticSwipePx = with(density) { 112.dp.toPx() }
  val dragMorphDistancePx = with(density) { 175.dp.toPx() }

  val pillDetails =
    buildString {
      append(track.title)
      if (track.artist.isNotBlank()) {
        append("  •  ")
        append(track.artist)
      }
    }

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 16.dp, vertical = 10.dp),
    contentAlignment = Alignment.BottomCenter,
  ) {
    Surface(
      color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.96f),
      contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
      shape = CircleShape,
      shadowElevation = 12.dp,
      tonalElevation = 8.dp,
      modifier =
        Modifier
          .widthIn(max = 460.dp)
          .fillMaxWidth()
          .height(74.dp)
          .offset { IntOffset(horizontalSwipeX.value.roundToInt(), 0) }
          .graphicsLayer {
            alpha = pillAlpha
            val scale = 1f + 0.035f * morphProgress
            scaleX = scale
            scaleY = scale
          }
          .border(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            shape = CircleShape,
          )
          .pointerInput(track.videoId, hasNext) {
            val touchSlop = viewConfiguration.touchSlop
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = false)
              val tracker = VelocityTracker()
              tracker.addPointerInputChange(down)
              var totalX = 0f
              var totalY = 0f
              var axis = 0 // 0 = undecided, 1 = horizontal track swipe, 2 = vertical morph up
              var armedHoriz = false
              var armedUp = false

              while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                tracker.addPointerInputChange(change)
                val d = change.positionChange()
                totalX += d.x
                totalY += d.y

                if (axis == 0) {
                  if (abs(totalX) > touchSlop && abs(totalX) > abs(totalY) * 1.1f) {
                    axis = 1
                    change.consume()
                  } else if (abs(totalY) > touchSlop && totalY < 0f && abs(totalY) > abs(totalX)) {
                    axis = 2
                    haptics.tap()
                    change.consume()
                  }
                } else if (axis == 1) {
                  change.consume()
                  val elastic =
                    maxElasticSwipePx * tanh(totalX / maxElasticSwipePx)
                  scope.launch { horizontalSwipeX.snapTo(elastic) }
                  val nowArmed = abs(totalX) >= swipeThresholdPx
                  if (nowArmed != armedHoriz) {
                    armedHoriz = nowArmed
                    if (nowArmed) haptics.segmentTick() else haptics.tap()
                  }
                } else if (axis == 2) {
                  change.consume()
                  onDragProgressDelta(-d.y / dragMorphDistancePx)
                  val nowUpArmed = -totalY >= with(density) { 26.dp.toPx() }
                  if (nowUpArmed && !armedUp) {
                    armedUp = true
                    haptics.segmentTick()
                  }
                }
              }

              val velocity = tracker.calculateVelocity()
              when (axis) {
                0 -> {
                  // Tap on pill body (outside control buttons) opens Music Mode
                  if (abs(totalX) < touchSlop && abs(totalY) < touchSlop) {
                    haptics.confirm()
                    onOpenMusicMode()
                  }
                }
                1 -> {
                  val triggerNext = (totalX <= -swipeThresholdPx || velocity.x < -340f) && hasNext
                  val triggerPrev = totalX >= swipeThresholdPx || velocity.x > 340f
                  if (triggerNext) {
                    haptics.confirm()
                    onPlayNext()
                  } else if (triggerPrev) {
                    haptics.confirm()
                    onSchedulePrevious()
                  }
                  scope.launch {
                    horizontalSwipeX.animateTo(
                      0f,
                      spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                      ),
                    )
                  }
                }
                2 -> onDragProgressEnd(velocity.y)
              }
            }
          }
          .testTag("floating_music_pill"),
    ) {
      Row(
        modifier = Modifier.fillMaxSize().padding(start = 9.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Left: Rotating circular CD cover / video thumbnail
        Box(
          modifier =
            Modifier.size(56.dp)
              .graphicsLayer { rotationZ = cdAngle }
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primaryContainer)
              .border(
                width = 1.5.dp,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.22f),
                shape = CircleShape,
              ),
          contentAlignment = Alignment.Center,
        ) {
          if (track.thumbnailUrl.isNotBlank()) {
            AsyncImage(
              model = remember(track.thumbnailUrl) { buildTrimmedArtworkRequest(context, track.thumbnailUrl) },
              contentDescription = "Playing cover art for ${track.title}",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Icon(
              imageVector = Icons.Default.MusicNote,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.size(24.dp),
            )
          }
          // Subtle CD spindle center ring
          Box(
            modifier =
              Modifier.size(11.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.88f))
                .border(1.dp, MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.28f), CircleShape),
          )
        }

        // Right: Top marquee details + Bottom 3 controls
        Column(
          modifier = Modifier.weight(1f).fillMaxHeight(),
          verticalArrangement = Arrangement.SpaceBetween,
        ) {
          FadedEdgeMarqueeText(
            text = pillDetails,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 1.dp, end = 4.dp),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = {
                haptics.confirm()
                onSchedulePrevious()
              },
              modifier = Modifier.size(48.dp, 36.dp).testTag("pill_prev_button"),
            ) {
              Icon(
                imageVector = Icons.Default.SkipPrevious,
                contentDescription = "Previous track",
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(24.dp),
              )
            }

            IconButton(
              onClick = {
                haptics.confirm()
                if (isPlaying) onSchedulePause() else onSchedulePlay()
              },
              modifier = Modifier.size(54.dp, 38.dp).testTag("pill_play_pause_button"),
            ) {
              Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause playback" else "Play track",
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(28.dp),
              )
            }

            IconButton(
              onClick = {
                haptics.confirm()
                onPlayNext()
              },
              enabled = hasNext,
              modifier = Modifier.size(48.dp, 36.dp).testTag("pill_next_button"),
            ) {
              Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = "Next track",
                tint =
                  if (hasNext) MaterialTheme.colorScheme.onSecondaryContainer
                  else MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.36f),
                modifier = Modifier.size(24.dp),
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Full-screen Music Mode sheet that smoothly morphs up from / down to the bottom Pill,
 * hosts pull-up Queue Bar, track swipes, video fullscreen gesture, and system bar management.
 */
@Composable
fun MusicModeSheet(
  uiState: SyncWaveUiState,
  morphProgress: Float,
  prewarmedBackdrop: ImageBitmap? = null,
  onSetVideoFullscreen: (Boolean) -> Unit,
  onReportVideoSlotBounds: (Rect) -> Unit,
  onReportHeroExpanded: (Boolean) -> Unit,
  onMorphDragDelta: (Float) -> Unit,
  onMorphDragEnd: (Float) -> Unit,
  onDismissMusicMode: () -> Unit,
  onSchedulePlay: () -> Unit,
  onSchedulePause: () -> Unit,
  onScheduleSeek: (Double) -> Unit,
  onSchedulePrevious: () -> Unit,
  onPlayNext: () -> Unit,
  onPlayQueueItem: (String) -> Unit,
  onMoveQueueTo: (String, Int) -> Unit,
  onRemoveQueueItem: (String) -> Unit,
) {
  val context = LocalContext.current
  val haptics = rememberSyncHaptics()
  val scope = rememberCoroutineScope()
  val density = LocalDensity.current

  val track = uiState.roomSnapshot?.currentTrack
  val snap = uiState.roomSnapshot
  val queue = snap?.queue.orEmpty()
  val hasNextTrack =
    queue.isNotEmpty() ||
      (track != null &&
        snap?.autoplayEnabled == true &&
        (snap.autoplaySuggestion != null || uiState.role == DeviceRole.HOST))
  val isPlaying = track?.isPlaying == true
  val isVideoTrack = track?.isVideo == true

  BackHandler(enabled = morphProgress > 0.1f) {
    onDismissMusicMode()
  }

  val expandProgress = remember { Animatable(0f) }

  LaunchedEffect(expandProgress.value) {
    onReportHeroExpanded(expandProgress.value < 0.45f)
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val containerHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(480f)
    val pMorph = morphProgress.coerceIn(0f, 1f)
    val cornerPx = with(density) { (36f * (1f - pMorph)).dp.toPx() }
    val translateY = (1f - pMorph) * (containerHeightPx - with(density) { 94.dp.toPx() })
    val sheetScaleX = 0.94f + 0.06f * pMorph
    val sheetScaleY = 0.96f + 0.04f * pMorph
    val sheetAlpha = (pMorph * 2.5f).coerceIn(0f, 1f)
    val contentRevealAlpha = ((pMorph - 0.10f) / 0.90f).coerceIn(0f, 1f)

    Box(
      modifier =
        Modifier.fillMaxSize()
          .graphicsLayer {
            translationY = translateY
            scaleX = sheetScaleX
            scaleY = sheetScaleY
            transformOrigin = TransformOrigin(0.5f, 1f)
            alpha = sheetAlpha
            if (cornerPx > 0.5f) {
              shape = RoundedCornerShape(cornerPx)
              clip = true
            }
          }
          .background(Color(0xFF0A1118)),
    ) {
      // 100% opaque pre-warmed blurred artwork/thumbnail backdrop
      BlurredArtworkBackdrop(
        imageUrl = track?.thumbnailUrl,
        prewarmedBitmap = prewarmedBackdrop,
        modifier = Modifier.fillMaxSize(),
      )

      Column(
        modifier =
          Modifier.fillMaxSize()
            .graphicsLayer { alpha = contentRevealAlpha }
            .windowInsetsPadding(
              WindowInsets.safeDrawing.only(
                WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
              )
            )
            .padding(horizontal = 20.dp),
      ) {
        // Minimal Top Bar
        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val closeInt = remember { MutableInteractionSource() }
          Surface(
            onClick = {
              haptics.tap()
              onDismissMusicMode()
            },
            interactionSource = closeInt,
            color = Color.White.copy(alpha = 0.14f),
            shape = CircleShape,
            modifier =
              Modifier.size(48.dp)
                .expressivePressScale(closeInt)
                .testTag("exit_music_mode_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = "Collapse music mode to pill",
                tint = Color.White,
                modifier = Modifier.size(26.dp),
              )
            }
          }

          Surface(
            color = Color.White.copy(alpha = 0.12f),
            shape = CircleShape,
          ) {
            Text(
              text = ClockFormatter.formatWallClockWithMillis(uiState.syncedNowMs),
              fontFamily = JetBrainsMonoFontFamily,
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.9f),
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }

        // Dynamic continuous body for Hero/Mini-Header + Draggable Queue Bar + Pinned Controls
        BoxWithConstraints(
          modifier = Modifier.fillMaxWidth().weight(1f),
        ) {
          val bodyHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(320f)
          val handleHeightPx = with(density) { 48.dp.toPx() }
          val miniHeaderHeightPx = with(density) { 78.dp.toPx() }
          var transportHeightPx by remember { mutableFloatStateOf(with(density) { 156.dp.toPx() }) }

          val p = expandProgress.value.coerceIn(0f, 1f)
          val transportBottomOffsetPx =
            (handleHeightPx * (1f - p)) + (with(density) { 4.dp.toPx() } * p)
          val transportTopY =
            (bodyHeightPx - transportBottomOffsetPx - transportHeightPx).coerceAtLeast(
              miniHeaderHeightPx + handleHeightPx
            )

          val handleStartY = (bodyHeightPx - handleHeightPx).coerceAtLeast(miniHeaderHeightPx)
          val handleEndY = miniHeaderHeightPx
          val handleTravelPx = (handleStartY - handleEndY).coerceAtLeast(120f)
          val currentHandleY = handleStartY + (handleEndY - handleStartY) * p

          val queueTopY = currentHandleY + handleHeightPx
          val queueAreaHeightPx = (transportTopY - queueTopY).coerceAtLeast(0f)

          val expandedHeroAlpha = (1f - (p * 1.85f)).coerceIn(0f, 1f)
          val compactMiniAlpha = ((p - 0.35f) / 0.65f).coerceIn(0f, 1f)

          // 1A. Compact Mini-Header (always composed to avoid mid-drag layout stutter)
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .height(with(density) { miniHeaderHeightPx.toDp() })
                .align(Alignment.TopStart)
                .graphicsLayer {
                  alpha = compactMiniAlpha
                  translationY = (1f - compactMiniAlpha) * -12f
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Box(
              modifier =
                Modifier.size(if (isVideoTrack) 72.dp else 56.dp, 56.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .background(Color.White.copy(alpha = 0.12f))
                  .onGloballyPositioned { coords ->
                    if (isVideoTrack && p >= 0.45f) {
                      onReportVideoSlotBounds(coords.boundsInRoot())
                    }
                  },
              contentAlignment = Alignment.Center,
            ) {
              if (!track?.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                  model = remember(track?.thumbnailUrl) { buildTrimmedArtworkRequest(context, track?.thumbnailUrl) },
                  contentDescription = "Track cover",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize(),
                )
              } else {
                Icon(
                  imageVector = Icons.Default.MusicNote,
                  contentDescription = null,
                  tint = Color.White.copy(alpha = 0.8f),
                )
              }
            }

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
                  track?.artist?.takeIf { it.isNotBlank() }
                    ?: track?.submittedBy?.let { "Added by $it" }
                    ?: "SyncWave",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Normal,
                color = Color.White.copy(alpha = 0.72f),
              )
            }

            if (isVideoTrack && compactMiniAlpha > 0.25f) {
              IconButton(
                onClick = {
                  haptics.confirm()
                  onSetVideoFullscreen(true)
                },
                modifier = Modifier.size(48.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Fullscreen,
                  contentDescription = "Expand video fullscreen",
                  tint = Color.White,
                )
              }
            }
          }

          // 1B. Hero Cover Artwork / Live Video Container with GPU-only fade/scale (zero per-frame relayout)
          run {
            val restingBottomDp = with(density) { (handleHeightPx + transportHeightPx).toDp() }
            val heroHorizontalOffset = remember { Animatable(0f) }
            val horizontalTriggerPx = with(density) { 36.dp.toPx() }
            val maxElasticHeroX = with(density) { 128.dp.toPx() }
            val morphDragDistancePx = with(density) { 185.dp.toPx() }

            Column(
              modifier =
                Modifier.fillMaxSize()
                  .padding(bottom = restingBottomDp)
                  .graphicsLayer {
                    alpha = expandedHeroAlpha
                    val s = 0.90f + 0.10f * expandedHeroAlpha
                    scaleX = s
                    scaleY = s
                    translationY = -p * 28f
                  },
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Spacer(Modifier.weight(0.32f))

              val heroGestureModifier =
                Modifier.graphicsLayer {
                  translationX = heroHorizontalOffset.value
                  rotationZ = (heroHorizontalOffset.value / 34f).coerceIn(-6f, 6f)
                }.pointerInput(track?.videoId, isVideoTrack, hasNextTrack) {
                  val touchSlop = viewConfiguration.touchSlop
                  awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val tracker = VelocityTracker()
                    tracker.addPointerInputChange(down)
                    var totalX = 0f
                    var totalY = 0f
                    var axis = 0 // 0 = undecided, 1 = horiz track swipe, 2 = swipe down (pill)
                    var armedHoriz = false
                    var armedDown = false

                    while (true) {
                      val event = awaitPointerEvent()
                      val change = event.changes.firstOrNull { it.id == down.id } ?: break
                      if (!change.pressed) break
                      tracker.addPointerInputChange(change)
                      val d = change.positionChange()
                      totalX += d.x
                      totalY += d.y

                      if (axis == 0) {
                        if (abs(totalX) > touchSlop && abs(totalX) > abs(totalY) * 1.1f) {
                          axis = 1
                          change.consume()
                        } else if (totalY > touchSlop && abs(totalY) > abs(totalX)) {
                          axis = 2
                          haptics.tap()
                          change.consume()
                        }
                      } else if (axis == 1) {
                        change.consume()
                        val elasticX = maxElasticHeroX * tanh(totalX / maxElasticHeroX)
                        scope.launch { heroHorizontalOffset.snapTo(elasticX) }
                        val nowArmed = abs(totalX) >= horizontalTriggerPx
                        if (nowArmed != armedHoriz) {
                          armedHoriz = nowArmed
                          if (nowArmed) haptics.segmentTick() else haptics.tap()
                        }
                      } else if (axis == 2) {
                        change.consume()
                        onMorphDragDelta(-d.y / morphDragDistancePx)
                        val nowDownArmed = totalY >= with(density) { 28.dp.toPx() }
                        if (nowDownArmed && !armedDown) {
                          armedDown = true
                          haptics.segmentTick()
                        }
                      }
                    }

                    val velocity = tracker.calculateVelocity()
                    when (axis) {
                      1 -> {
                        val triggerNext = (totalX <= -horizontalTriggerPx || velocity.x < -340f) && hasNextTrack
                        val triggerPrev = totalX >= horizontalTriggerPx || velocity.x > 340f
                        if (triggerNext) {
                          haptics.confirm()
                          onPlayNext()
                        } else if (triggerPrev) {
                          haptics.confirm()
                          onSchedulePrevious()
                        }
                        scope.launch {
                          heroHorizontalOffset.animateTo(
                            0f,
                            spring(
                              dampingRatio = Spring.DampingRatioMediumBouncy,
                              stiffness = Spring.StiffnessMediumLow,
                            ),
                          )
                        }
                      }
                      2 -> onMorphDragEnd(velocity.y)
                    }
                  }
                }

              if (isVideoTrack) {
                Box(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .widthIn(max = 420.dp)
                      .aspectRatio(16f / 9f)
                      .clip(RoundedCornerShape(26.dp))
                      .background(Color.Black)
                      .onGloballyPositioned { coords ->
                        if (p < 0.45f) {
                          onReportVideoSlotBounds(coords.boundsInRoot())
                        }
                      },
                ) {
                  // Only show thumbnail during fast initial morph; live WebView plays cleanly on top once settled
                  val thumbFade by animateFloatAsState(
                    targetValue = if (pMorph >= 0.80f) 0f else 1f,
                    animationSpec = tween(durationMillis = 220),
                    label = "video_thumb_handoff",
                  )
                  if (!track?.thumbnailUrl.isNullOrBlank() && thumbFade > 0.01f) {
                    AsyncImage(
                      model = remember(track?.thumbnailUrl) { buildTrimmedArtworkRequest(context, track?.thumbnailUrl) },
                      contentDescription = "Video thumbnail for ${track?.title.orEmpty()}",
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize().graphicsLayer { alpha = thumbFade },
                    )
                  }
                }
              } else {
                AnimatedContent(
                  targetState = track?.videoId to track?.thumbnailUrl,
                  transitionSpec = {
                    fadeIn(tween(260, easing = FastOutSlowInEasing)) togetherWith
                      fadeOut(tween(220, easing = FastOutSlowInEasing))
                  },
                  label = "hero_cover_art_fade",
                ) { (_, thumbUrl) ->
                  Surface(
                    color = Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(28.dp),
                    shadowElevation = 18.dp,
                    modifier =
                      heroGestureModifier
                        .fillMaxWidth(0.86f)
                        .widthIn(max = 330.dp)
                        .aspectRatio(1f)
                        .testTag("music_mode_cover_art"),
                  ) {
                    if (!thumbUrl.isNullOrBlank()) {
                      AsyncImage(
                        model = remember(thumbUrl) { buildTrimmedArtworkRequest(context, thumbUrl) },
                        contentDescription = "Album art for ${track?.title.orEmpty()}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                      )
                    } else {
                      Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                      ) {
                        Icon(
                          imageVector = Icons.Default.MusicNote,
                          contentDescription = null,
                          tint = Color.White.copy(alpha = 0.6f),
                          modifier = Modifier.size(72.dp),
                        )
                      }
                    }
                  }
                }
              }

              Spacer(Modifier.weight(0.48f))

              AnimatedContent(
                targetState = (track?.title ?: "No Track Loaded") to (
                  track?.artist?.takeIf { it.isNotBlank() }
                    ?: track?.submittedBy?.let { "Added by $it" }
                    ?: "Queue or share a track to play"
                ),
                transitionSpec = {
                  fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(180, easing = FastOutSlowInEasing))
                },
                label = "hero_track_meta_fade",
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
              ) { (heroTitle, heroSubtitle) ->
                Column(
                  modifier = Modifier.fillMaxWidth(),
                  verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                  FadedEdgeMarqueeText(
                    text = heroTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                  )
                  FadedEdgeMarqueeText(
                    text = heroSubtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Normal,
                    color = Color.White.copy(alpha = 0.72f),
                  )
                }
              }
            }
          }

          // 2. Scrollable "Continue Playing" Queue Area
          if (queueAreaHeightPx > 12f) {
            val queueAlpha = ((p - 0.15f) / 0.65f).coerceIn(0f, 1f)
            Column(
              modifier =
                Modifier.fillMaxWidth()
                  .height(with(density) { queueAreaHeightPx.toDp() })
                  .offset { IntOffset(0, queueTopY.roundToInt()) }
                  .graphicsLayer { alpha = queueAlpha },
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "Continue Playing",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = Color.White,
                )
                if (queue.size > 1) {
                  Text(
                    text = "Hold 0.5s & drag to reorder",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.56f),
                  )
                }
              }

              if (queue.isEmpty()) {
                val sug = snap?.autoplaySuggestion
                if (snap?.autoplayEnabled == true && sug != null) {
                  Column(
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Text(
                      text = "Autoplay Up Next · ${sug.addedBy.ifBlank { "Room Creator" }}",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.primaryContainer,
                    )
                    MusicModeQueueItemRow(
                      index = 0,
                      item = sug,
                      isDragged = false,
                      allowSwipeRemove = false,
                      onPlay = {
                        haptics.confirm()
                        onPlayNext()
                      },
                      onRemove = {},
                    )
                  }
                } else {
                  Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text =
                        if (snap?.autoplayEnabled == true && track != null)
                          "Finding Room Creator's next suggestion..."
                        else "Queue is empty",
                      style = MaterialTheme.typography.bodyLarge,
                      color = Color.White.copy(alpha = 0.65f),
                    )
                  }
                }
              } else {
                ReorderableQueueLazyColumn(
                  queue = queue,
                  itemSpacing = 6.dp,
                  contentPadding = PaddingValues(bottom = 8.dp),
                  onMoveQueueTo = onMoveQueueTo,
                  modifier = Modifier.fillMaxWidth().weight(1f),
                ) { idx, _, item, isDragged ->
                  MusicModeQueueItemRow(
                    index = idx,
                    item = item,
                    isDragged = isDragged,
                    onPlay = {
                      haptics.confirm()
                      onPlayQueueItem(item.queueItemId)
                    },
                    onRemove = {
                      haptics.tap()
                      onRemoveQueueItem(item.queueItemId)
                    },
                  )
                }
              }
            }
          }

          // 3. Pinned Bottom Transport Controls
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = with(density) { transportBottomOffsetPx.toDp() })
                .onGloballyPositioned { coords ->
                  if (coords.size.height > 0) {
                    transportHeightPx = coords.size.height.toFloat()
                  }
                },
          ) {
            MusicModeTransportSection(
              track = track,
              uiState = uiState,
              isPlaying = isPlaying,
              onSchedulePlay = onSchedulePlay,
              onSchedulePause = onSchedulePause,
              onScheduleSeek = onScheduleSeek,
              onSchedulePrevious = onSchedulePrevious,
              onPlayNext = onPlayNext,
            )
          }

          // 4. Draggable Queue Handle Bar (gentle drag & velocity-aware flick)
          QueueHandleBar(
            onToggle = {
              val target = if (expandProgress.value > 0.5f) 0f else 1f
              haptics.toggle(target > 0.5f)
              scope.launch {
                expandProgress.animateTo(
                  targetValue = target,
                  animationSpec =
                    spring(
                      dampingRatio = 0.84f,
                      stiffness = Spring.StiffnessMediumLow,
                    ),
                )
              }
            },
            onDragDelta = { dy ->
              val next = (expandProgress.value - (dy / (handleTravelPx * 0.68f))).coerceIn(0f, 1f)
              scope.launch { expandProgress.snapTo(next) }
            },
            onDragEnd = { velocityY ->
              val settle =
                when {
                  velocityY < -320f -> 1f
                  velocityY > 320f -> 0f
                  expandProgress.value > 0.24f -> 1f
                  else -> 0f
                }
              haptics.toggle(settle > 0.5f)
              scope.launch {
                expandProgress.animateTo(
                  targetValue = settle,
                  animationSpec =
                    spring(
                      dampingRatio = 0.82f,
                      stiffness = Spring.StiffnessMediumLow,
                    ),
                )
              }
            },
            modifier =
              Modifier.fillMaxWidth()
                .offset { IntOffset(0, currentHandleY.roundToInt()) }
                .zIndex(10f)
                .testTag("music_mode_queue_bar"),
          )
        }
      }
    }
  }
}

@Composable
private fun QueueHandleBar(
  onToggle: () -> Unit,
  onDragDelta: (Float) -> Unit,
  onDragEnd: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .height(48.dp)
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = onToggle,
        )
        .pointerInput(Unit) {
          val touchSlop = viewConfiguration.touchSlop
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val tracker = VelocityTracker()
            tracker.addPointerInputChange(down)
            var totalY = 0f
            var dragging = false
            while (true) {
              val event = awaitPointerEvent()
              val change = event.changes.firstOrNull { it.id == down.id } ?: break
              if (!change.pressed) break
              tracker.addPointerInputChange(change)
              val dy = change.positionChange().y
              totalY += dy
              if (!dragging && abs(totalY) > touchSlop) {
                dragging = true
              }
              if (dragging) {
                change.consume()
                onDragDelta(dy)
              }
            }
            if (dragging) {
              onDragEnd(tracker.calculateVelocity().y)
            }
          }
        },
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = Color.White.copy(alpha = 0.90f),
      shape = CircleShape,
      modifier = Modifier.width(46.dp).height(5.dp),
    ) {}
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MusicModeTransportSection(
  track: TrackInfo?,
  uiState: SyncWaveUiState,
  isPlaying: Boolean,
  onSchedulePlay: () -> Unit,
  onSchedulePause: () -> Unit,
  onScheduleSeek: (Double) -> Unit,
  onSchedulePrevious: () -> Unit,
  onPlayNext: () -> Unit,
  compact: Boolean = false,
) {
  val haptics = rememberSyncHaptics()
  val rawDuration =
    (track?.durationSeconds ?: 0.0).coerceAtLeast(uiState.playerProgress.durationSeconds)
  val duration = rawDuration.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
  val currentPos = uiState.playerProgress.currentTimeSeconds.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
  var isDragging by remember { mutableStateOf(false) }
  var dragPos by remember { mutableFloatStateOf(0f) }
  var lastSeekSec by remember { mutableIntStateOf(-1) }

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
  ) {
    val sliderMax = duration.toFloat().takeIf { it.isFinite() && it > 1f } ?: 1f
    val displayPos =
      if (isDragging) dragPos.toDouble()
      else currentPos.coerceIn(0.0, duration.coerceAtLeast(0.0))
    val remainingSec = (duration - displayPos).coerceAtLeast(0.0)

    Column(modifier = Modifier.fillMaxWidth()) {
      Slider(
        value =
          if (isDragging) dragPos.coerceIn(0f, sliderMax)
          else currentPos.toFloat().coerceIn(0f, sliderMax),
        onValueChange = {
          isDragging = true
          dragPos = it
          val sec = it.toInt()
          if (sec != lastSeekSec) {
            lastSeekSec = sec
            haptics.segmentTick()
          }
        },
        onValueChangeFinished = {
          isDragging = false
          haptics.confirm()
          onScheduleSeek(dragPos.toDouble())
        },
        enabled = track != null && duration > 1.0,
        valueRange = 0f..sliderMax,
        colors =
          SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = Color.White,
            inactiveTrackColor = Color.White.copy(alpha = 0.28f),
          ),
        modifier = Modifier.fillMaxWidth().testTag("music_mode_seek_slider"),
      )

      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = ClockFormatter.formatTrackSeconds(displayPos),
          fontFamily = JetBrainsMonoFontFamily,
          style = MaterialTheme.typography.labelSmall,
          color = Color.White.copy(alpha = 0.68f),
        )
        Text(
          text = if (duration > 0.0) "-${ClockFormatter.formatTrackSeconds(remainingSec)}" else "0:00",
          fontFamily = JetBrainsMonoFontFamily,
          style = MaterialTheme.typography.labelSmall,
          color = Color.White.copy(alpha = 0.68f),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().padding(vertical = if (compact) 2.dp else 6.dp),
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val prevInt = remember { MutableInteractionSource() }
      Surface(
        onClick = {
          haptics.confirm()
          onSchedulePrevious()
        },
        interactionSource = prevInt,
        enabled = track != null,
        color = Color.White.copy(alpha = 0.14f),
        shape = CircleShape,
        modifier =
          Modifier.size(58.dp)
            .expressivePressScale(prevInt)
            .testTag("music_mode_prev_button"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Default.SkipPrevious,
            contentDescription = "Previous song",
            tint = Color.White,
            modifier = Modifier.size(30.dp),
          )
        }
      }

      val centerCorner by
        animateDpAsState(
          targetValue = if (isPlaying) 24.dp else 38.dp,
          animationSpec =
            spring(
              dampingRatio = Spring.DampingRatioMediumBouncy,
              stiffness = Spring.StiffnessMedium,
            ),
          label = "play_pause_morph",
        )
      val playInt = remember { MutableInteractionSource() }
      Surface(
        onClick = {
          haptics.confirm()
          if (isPlaying) onSchedulePause() else onSchedulePlay()
        },
        interactionSource = playInt,
        enabled = track != null,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
        shape = RoundedCornerShape(centerCorner),
        modifier =
          Modifier.size(width = 84.dp, height = 70.dp)
            .expressivePressScale(playInt)
            .testTag("music_mode_play_pause_button"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(38.dp),
          )
        }
      }

      val snap = uiState.roomSnapshot
      val hasNext =
        !snap?.queue.isNullOrEmpty() ||
          (track != null &&
            snap?.autoplayEnabled == true &&
            (snap.autoplaySuggestion != null || uiState.role == DeviceRole.HOST))
      val nextInt = remember { MutableInteractionSource() }
      Surface(
        onClick = {
          haptics.confirm()
          onPlayNext()
        },
        interactionSource = nextInt,
        enabled = hasNext,
        color = Color.White.copy(alpha = 0.14f),
        shape = CircleShape,
        modifier =
          Modifier.size(58.dp)
            .expressivePressScale(nextInt)
            .testTag("music_mode_next_button"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Default.SkipNext,
            contentDescription = "Next song",
            tint =
              if (hasNext) Color.White
              else Color.White.copy(alpha = 0.35f),
            modifier = Modifier.size(30.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun MusicModeQueueItemRow(
  index: Int,
  item: QueueItem,
  isDragged: Boolean,
  allowSwipeRemove: Boolean = true,
  onPlay: () -> Unit,
  onRemove: () -> Unit,
) {
  val context = LocalContext.current
  val density = LocalDensity.current
  val haptics = rememberSyncHaptics()
  val scope = rememberCoroutineScope()

  val rowShape = RoundedCornerShape(16.dp)
  val maxElasticPullPx = with(density) { 104.dp.toPx() }
  val armThresholdPx = with(density) { 40.dp.toPx() }
  val dragOffset = remember(item.queueItemId) { Animatable(0f) }
  var isArmed by remember(item.queueItemId) { mutableStateOf(false) }

  val pullFraction = (dragOffset.value / maxElasticPullPx).coerceIn(0f, 1f)
  val pillVisible = allowSwipeRemove && !isDragged && dragOffset.value > 2f

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .height(IntrinsicSize.Min)
        .clip(rowShape)
        .testTag("music_mode_queue_item_$index"),
  ) {
    if (pillVisible) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .fillMaxHeight()
            .background(
              if (isArmed) MaterialTheme.colorScheme.errorContainer
              else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
            )
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
      ) {
        Surface(
          color =
            if (isArmed) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.error.copy(alpha = 0.28f),
          shape = CircleShape,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Default.DeleteSweep,
              contentDescription = null,
              tint =
                if (isArmed) MaterialTheme.colorScheme.onError
                else MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = if (isArmed) "Release to remove" else "Swipe right to remove",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color =
                if (isArmed) MaterialTheme.colorScheme.onError
                else MaterialTheme.colorScheme.onErrorContainer,
            )
          }
        }
      }
    }

    Surface(
      color =
        if (isDragged) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
        else Color.White.copy(alpha = 0.12f),
      shape = rowShape,
      modifier =
        Modifier.fillMaxWidth()
          .offset { IntOffset(dragOffset.value.roundToInt(), 0) }
          .graphicsLayer {
            scaleX = 1f + 0.04f * pullFraction
            transformOrigin = TransformOrigin(0f, 0.5f)
          }
          .pointerInput(item.queueItemId, isDragged, allowSwipeRemove) {
            if (isDragged || !allowSwipeRemove) return@pointerInput
            val touchSlop = viewConfiguration.touchSlop
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = false)
              val velocityTracker = VelocityTracker()
              var totalX = 0f
              var totalY = 0f
              var lockedHorizontal = false
              var rejectedAsVertical = false
              var armedLocal = false

              while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                val delta = change.positionChange()
                totalX += delta.x
                totalY += delta.y

                if (!lockedHorizontal && !rejectedAsVertical) {
                  if (abs(totalY) > touchSlop && abs(totalY) > abs(totalX)) {
                    rejectedAsVertical = true
                    break
                  }
                  if (totalX > touchSlop * 0.8f && totalX > abs(totalY)) {
                    lockedHorizontal = true
                    velocityTracker.resetTracking()
                    velocityTracker.addPointerInputChange(change)
                    change.consume()
                  }
                } else if (lockedHorizontal) {
                  velocityTracker.addPointerInputChange(change)
                  change.consume()
                  val rawPositive = totalX.coerceAtLeast(0f)
                  val elasticDx = maxElasticPullPx * tanh(rawPositive / (maxElasticPullPx * 0.82f))
                  scope.launch { dragOffset.snapTo(elasticDx) }
                  val nowArmed = elasticDx >= armThresholdPx
                  if (nowArmed != armedLocal) {
                    armedLocal = nowArmed
                    isArmed = nowArmed
                    if (nowArmed) haptics.segmentTick() else haptics.tap()
                  }
                }
              }

              if (lockedHorizontal) {
                val vx = velocityTracker.calculateVelocity().x
                val shouldRemove = isArmed || (dragOffset.value > 24f && vx > 340f)
                isArmed = false
                if (shouldRemove) {
                  if (!armedLocal) haptics.confirm()
                  onRemove()
                }
                scope.launch {
                  dragOffset.animateTo(
                    targetValue = 0f,
                    animationSpec =
                      spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                      ),
                  )
                }
              }
            }
          }
          .clickable(enabled = !isDragged && dragOffset.value < 6f) { onPlay() },
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        AsyncImage(
          model = remember(item.thumbnailUrl) { buildTrimmedArtworkRequest(context, item.thumbnailUrl) },
          contentDescription = "Artwork for ${item.title}",
          contentScale = ContentScale.Crop,
          modifier =
            Modifier.size(46.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(Color.White.copy(alpha = 0.1f)),
        )

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          FadedEdgeMarqueeText(
            text = item.title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color =
              if (isDragged) MaterialTheme.colorScheme.onPrimaryContainer
              else Color.White,
          )
          FadedEdgeMarqueeText(
            text = item.artist.ifBlank { item.addedBy.ifBlank { "Queued" } },
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Normal,
            color =
              if (isDragged) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
              else Color.White.copy(alpha = 0.65f),
          )
        }

        Icon(
          imageVector = Icons.Default.DragHandle,
          contentDescription = "Hold 0.5 seconds and drag to reorder",
          tint =
            if (isDragged) MaterialTheme.colorScheme.onPrimaryContainer
            else Color.White.copy(alpha = 0.58f),
          modifier = Modifier.padding(horizontal = 4.dp).size(22.dp),
        )

        IconButton(
          onClick = onRemove,
          modifier = Modifier.minimumInteractiveComponentSize().size(36.dp),
        ) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Remove track",
            tint =
              if (isDragged) MaterialTheme.colorScheme.onPrimaryContainer
              else Color.White.copy(alpha = 0.6f),
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

/**
 * Positioned above the stationary WebView inside Music Mode for video tracks:
 * captures horizontal track swipes (next/prev), downward collapse to Pill, upward swipe into
 * landscape video fullscreen, and hosts the bottom-right fullscreen toggle button.
 */
@Composable
fun MusicModeVideoOverlayLayer(
  hasNext: Boolean,
  showFullscreenButton: Boolean,
  onEnterFullscreen: () -> Unit,
  onMorphDragDelta: (Float) -> Unit,
  onMorphDragEnd: (Float) -> Unit,
  onSchedulePrevious: () -> Unit,
  onPlayNext: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current
  val haptics = rememberSyncHaptics()
  val scope = rememberCoroutineScope()
  val horizontalTriggerPx = with(density) { 36.dp.toPx() }
  val verticalUpTriggerPx = with(density) { 36.dp.toPx() }
  val morphDragDistancePx = with(density) { 185.dp.toPx() }
  val liftOffsetY = remember { Animatable(0f) }

  Box(
    modifier =
      modifier
        .graphicsLayer {
          translationY = liftOffsetY.value
          val expandBoost = (abs(liftOffsetY.value) / 220f).coerceIn(0f, 0.06f)
          scaleX = 1f + expandBoost
          scaleY = 1f + expandBoost
        }
        .pointerInput(hasNext) {
          val touchSlop = viewConfiguration.touchSlop
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val tracker = VelocityTracker()
            tracker.addPointerInputChange(down)
            var totalX = 0f
            var totalY = 0f
            var axis = 0 // 1 = horiz, 2 = down to pill, 3 = up to fullscreen
            var armedHoriz = false
            var armedDown = false
            var armedUp = false

            while (true) {
              val event = awaitPointerEvent()
              val change = event.changes.firstOrNull { it.id == down.id } ?: break
              if (!change.pressed) break
              tracker.addPointerInputChange(change)
              val d = change.positionChange()
              totalX += d.x
              totalY += d.y

              if (axis == 0) {
                if (abs(totalX) > touchSlop && abs(totalX) > abs(totalY) * 1.1f) {
                  axis = 1
                  change.consume()
                } else if (totalY > touchSlop && abs(totalY) > abs(totalX)) {
                  axis = 2
                  haptics.tap()
                  change.consume()
                } else if (totalY < -touchSlop && abs(totalY) > abs(totalX)) {
                  axis = 3
                  haptics.tap()
                  change.consume()
                }
              } else if (axis == 1) {
                change.consume()
                val nowArmed = abs(totalX) >= horizontalTriggerPx
                if (nowArmed != armedHoriz) {
                  armedHoriz = nowArmed
                  if (nowArmed) haptics.segmentTick() else haptics.tap()
                }
              } else if (axis == 2) {
                change.consume()
                onMorphDragDelta(-d.y / morphDragDistancePx)
                val nowDownArmed = totalY >= with(density) { 28.dp.toPx() }
                if (nowDownArmed && !armedDown) {
                  armedDown = true
                  haptics.segmentTick()
                }
              } else if (axis == 3) {
                change.consume()
                val maxLiftPx = with(density) { 42.dp.toPx() }
                val elasticUp = -maxLiftPx * tanh((-totalY).coerceAtLeast(0f) / maxLiftPx)
                scope.launch { liftOffsetY.snapTo(elasticUp) }
                val nowUpArmed = -totalY >= verticalUpTriggerPx
                if (nowUpArmed != armedUp) {
                  armedUp = nowUpArmed
                  if (nowUpArmed) haptics.segmentTick() else haptics.tap()
                }
              }
            }

            val velocity = tracker.calculateVelocity()
            when (axis) {
              1 -> {
                val triggerNext = (totalX <= -horizontalTriggerPx || velocity.x < -340f) && hasNext
                val triggerPrev = totalX >= horizontalTriggerPx || velocity.x > 340f
                if (triggerNext) {
                  haptics.confirm()
                  onPlayNext()
                } else if (triggerPrev) {
                  haptics.confirm()
                  onSchedulePrevious()
                }
              }
              2 -> onMorphDragEnd(velocity.y)
              3 -> {
                val triggerFs = totalY <= -verticalUpTriggerPx || velocity.y < -340f
                scope.launch {
                  liftOffsetY.animateTo(
                    0f,
                    spring(
                      dampingRatio = Spring.DampingRatioMediumBouncy,
                      stiffness = Spring.StiffnessMedium,
                    ),
                  )
                }
                if (triggerFs) {
                  haptics.confirm()
                  onEnterFullscreen()
                }
              }
            }
          }
        },
  ) {
    AnimatedVisibility(
      visible = showFullscreenButton,
      enter = fadeIn(tween(200)),
      exit = fadeOut(tween(180)),
      modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
    ) {
      val fsInt = remember { MutableInteractionSource() }
      Surface(
        onClick = {
          haptics.confirm()
          onEnterFullscreen()
        },
        interactionSource = fsInt,
        color = Color.Black.copy(alpha = 0.60f),
        shape = CircleShape,
        modifier =
          Modifier.size(48.dp)
            .expressivePressScale(fsInt)
            .testTag("video_fullscreen_button"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Default.Fullscreen,
            contentDescription = "Fullscreen landscape video",
            tint = Color.White,
            modifier = Modifier.size(26.dp),
          )
        }
      }
    }
  }
}

/**
 * Manages orientation + immersive system bars cleanly at root level so landscape WebView fills screen.
 */
@Composable
fun SystemFullscreenOrientationEffect(isVideoFullscreen: Boolean) {
  val context = LocalContext.current
  val view = LocalView.current
  val activity = context as? Activity

  DisposableEffect(isVideoFullscreen) {
    val window = activity?.window
    if (activity != null && window != null) {
      val controller = WindowCompat.getInsetsController(window, view)
      if (isVideoFullscreen) {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        controller.systemBarsBehavior =
          WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
      } else {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        controller.show(WindowInsetsCompat.Type.systemBars())
      }
    }
    onDispose {
      if (activity != null && window != null && isVideoFullscreen) {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
      }
    }
  }
}

/**
 * YouTube-style Landscape Video Fullscreen controls layer over the stationary root WebView:
 * - Swiping DOWN gently (or tapping Minimize button) exits back to the screen it was opened from.
 * - Tapping screen fades in media controls, song details, minimize button, & queue bar over a 50% opacity black scrim.
 * - Controls auto-fade out after 5s of inactivity, or fade out immediately on tapping any blank space.
 */
@Composable
fun LandscapeVideoFullscreenControlsOverlay(
  track: TrackInfo,
  queue: List<QueueItem>,
  uiState: SyncWaveUiState,
  onSchedulePlay: () -> Unit,
  onSchedulePause: () -> Unit,
  onScheduleSeek: (Double) -> Unit,
  onSchedulePrevious: () -> Unit,
  onPlayNext: () -> Unit,
  onPlayQueueItem: (String) -> Unit,
  onMoveQueueTo: (String, Int) -> Unit,
  onRemoveQueueItem: (String) -> Unit,
  onExitFullscreen: () -> Unit,
) {
  val density = LocalDensity.current
  val haptics = rememberSyncHaptics()
  val scope = rememberCoroutineScope()
  var controlsVisible by remember { mutableStateOf(true) }
  var queueExpanded by remember { mutableStateOf(false) }
  var interactionTick by remember { mutableIntStateOf(0) }
  val exitSwipeThresholdPx = with(density) { 38.dp.toPx() }
  val maxDismissDragPx = with(density) { 120.dp.toPx() }
  val dismissOffsetY = remember { Animatable(0f) }

  // Auto-hide after 5 seconds of no activity (unless queue sheet is expanded)
  LaunchedEffect(controlsVisible, interactionTick, queueExpanded) {
    if (controlsVisible && !queueExpanded) {
      delay(5000L)
      controlsVisible = false
    }
  }

  val dismissScale = (1f - (dismissOffsetY.value / (maxDismissDragPx * 7f))).coerceIn(0.92f, 1f)

  val swipeExitModifier =
    Modifier.pointerInput(queueExpanded, controlsVisible) {
      if (queueExpanded) return@pointerInput
      val touchSlop = viewConfiguration.touchSlop
      awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val tracker = VelocityTracker()
        tracker.addPointerInputChange(down)
        var totalY = 0f
        var draggingDown = false
        var armedExit = false

        while (true) {
          val event = awaitPointerEvent()
          val change = event.changes.firstOrNull { it.id == down.id } ?: break
          if (!change.pressed) break
          tracker.addPointerInputChange(change)
          val dy = change.positionChange().y
          totalY += dy
          if (!draggingDown && totalY > touchSlop) {
            draggingDown = true
            haptics.tap()
          }
          if (draggingDown) {
            change.consume()
            val elasticY = maxDismissDragPx * tanh(totalY.coerceAtLeast(0f) / maxDismissDragPx)
            scope.launch { dismissOffsetY.snapTo(elasticY) }
            val nowArmed = totalY >= exitSwipeThresholdPx
            if (nowArmed != armedExit) {
              armedExit = nowArmed
              if (nowArmed) haptics.segmentTick() else haptics.tap()
            }
          }
        }

        if (draggingDown) {
          val vy = tracker.calculateVelocity().y
          if (totalY >= exitSwipeThresholdPx || vy > 340f) {
            haptics.confirm()
            onExitFullscreen()
          } else {
            scope.launch {
              dismissOffsetY.animateTo(
                0f,
                spring(
                  dampingRatio = Spring.DampingRatioMediumBouncy,
                  stiffness = Spring.StiffnessMedium,
                ),
              )
            }
          }
        }
      }
    }

  Box(
    modifier =
      Modifier.fillMaxSize().graphicsLayer {
        translationY = dismissOffsetY.value
        scaleX = dismissScale
        scaleY = dismissScale
      },
  ) {
    // Transparent tap & swipe-down surface when controls are faded out
    if (!controlsVisible) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .then(swipeExitModifier)
            .testTag("landscape_video_tap_surface")
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
            ) {
              haptics.tap()
              controlsVisible = true
              interactionTick++
            },
      )
    }

    AnimatedVisibility(
      visible = controlsVisible,
      enter = fadeIn(tween(260, easing = FastOutSlowInEasing)),
      exit = fadeOut(tween(260, easing = FastOutSlowInEasing)),
      modifier = Modifier.fillMaxSize(),
    ) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .then(swipeExitModifier)
            .background(Color.Black.copy(alpha = 0.50f))
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
            ) {
              if (queueExpanded) {
                queueExpanded = false
                interactionTick++
              } else {
                controlsVisible = false
              }
            }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            FadedEdgeMarqueeText(
              text = track.title,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = Color.White,
            )
            if (track.artist.isNotBlank()) {
              FadedEdgeMarqueeText(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Normal,
                color = Color.White.copy(alpha = 0.78f),
              )
            }
          }

          Surface(
            color = Color.Black.copy(alpha = 0.48f),
            shape = CircleShape,
          ) {
            Text(
              text = ClockFormatter.formatWallClockWithMillis(uiState.syncedNowMs),
              fontFamily = JetBrainsMonoFontFamily,
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        }

        if (!queueExpanded) {
          Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val prevInt = remember { MutableInteractionSource() }
            Surface(
              onClick = {
                interactionTick++
                haptics.confirm()
                onSchedulePrevious()
              },
              interactionSource = prevInt,
              color = Color.Black.copy(alpha = 0.45f),
              shape = CircleShape,
              modifier = Modifier.size(60.dp).expressivePressScale(prevInt),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Default.SkipPrevious,
                  contentDescription = "Previous track",
                  tint = Color.White,
                  modifier = Modifier.size(32.dp),
                )
              }
            }

            val playInt = remember { MutableInteractionSource() }
            Surface(
              onClick = {
                interactionTick++
                haptics.confirm()
                if (track.isPlaying) onSchedulePause() else onSchedulePlay()
              },
              interactionSource = playInt,
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
              shape = RoundedCornerShape(if (track.isPlaying) 22.dp else 36.dp),
              modifier = Modifier.size(76.dp).expressivePressScale(playInt),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (track.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                  contentDescription = if (track.isPlaying) "Pause" else "Play",
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.size(40.dp),
                )
              }
            }

            val snap = uiState.roomSnapshot
            val canNextFs =
              queue.isNotEmpty() ||
                (snap?.autoplayEnabled == true &&
                  (snap.autoplaySuggestion != null || uiState.role == DeviceRole.HOST))
            val nextInt = remember { MutableInteractionSource() }
            Surface(
              onClick = {
                interactionTick++
                haptics.confirm()
                onPlayNext()
              },
              interactionSource = nextInt,
              enabled = canNextFs,
              color = Color.Black.copy(alpha = 0.45f),
              shape = CircleShape,
              modifier = Modifier.size(60.dp).expressivePressScale(nextInt),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Default.SkipNext,
                  contentDescription = "Next track",
                  tint = if (canNextFs) Color.White else Color.White.copy(alpha = 0.35f),
                  modifier = Modifier.size(32.dp),
                )
              }
            }
          }
        }

        Column(
          modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
        ) {
          val safeDur =
            track.durationSeconds
              .coerceAtLeast(uiState.playerProgress.durationSeconds)
              .takeIf { it.isFinite() && it > 1.0 } ?: 1.0
          val currentPos =
            uiState.playerProgress.currentTimeSeconds.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
          var isSeeking by remember { mutableStateOf(false) }
          var seekPos by remember { mutableFloatStateOf(0f) }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = ClockFormatter.formatTrackSeconds(if (isSeeking) seekPos.toDouble() else currentPos),
              fontFamily = JetBrainsMonoFontFamily,
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
            )
            Slider(
              value =
                if (isSeeking) seekPos.coerceIn(0f, safeDur.toFloat())
                else currentPos.toFloat().coerceIn(0f, safeDur.toFloat()),
              onValueChange = {
                interactionTick++
                isSeeking = true
                seekPos = it
              },
              onValueChangeFinished = {
                interactionTick++
                isSeeking = false
                haptics.confirm()
                onScheduleSeek(seekPos.toDouble())
              },
              valueRange = 0f..safeDur.toFloat(),
              colors =
                SliderDefaults.colors(
                  thumbColor = Color.White,
                  activeTrackColor = Color.White,
                  inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                ),
              modifier = Modifier.weight(1f),
            )
            Text(
              text = "-${ClockFormatter.formatTrackSeconds((safeDur - currentPos).coerceAtLeast(0.0))}",
              fontFamily = JetBrainsMonoFontFamily,
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
            )

            val minInt = remember { MutableInteractionSource() }
            IconButton(
              onClick = {
                interactionTick++
                haptics.confirm()
                onExitFullscreen()
              },
              interactionSource = minInt,
              modifier =
                Modifier.size(48.dp)
                  .expressivePressScale(minInt)
                  .testTag("exit_video_fullscreen_button"),
            ) {
              Icon(
                imageVector = Icons.Default.FullscreenExit,
                contentDescription = "Minimize video fullscreen",
                tint = Color.White,
                modifier = Modifier.size(28.dp),
              )
            }
          }

          QueueHandleBar(
            onToggle = {
              interactionTick++
              haptics.toggle(!queueExpanded)
              queueExpanded = !queueExpanded
            },
            onDragDelta = { dy ->
              interactionTick++
              if (dy < -14f && !queueExpanded) {
                haptics.toggle(true)
                queueExpanded = true
              } else if (dy > 14f && queueExpanded) {
                haptics.toggle(false)
                queueExpanded = false
              }
            },
            onDragEnd = { vy ->
              interactionTick++
              if (vy < -300f && !queueExpanded) {
                haptics.toggle(true)
                queueExpanded = true
              } else if (vy > 300f && queueExpanded) {
                haptics.toggle(false)
                queueExpanded = false
              }
            },
            modifier = Modifier.testTag("landscape_queue_bar"),
          )
        }

        AnimatedVisibility(
          visible = queueExpanded,
          enter = fadeIn(tween(220, easing = FastOutSlowInEasing)),
          exit = fadeOut(tween(200, easing = FastOutSlowInEasing)),
          modifier =
            Modifier.align(Alignment.BottomCenter)
              .padding(bottom = 52.dp)
              .fillMaxWidth(0.75f)
              .fillMaxHeight(0.74f),
        ) {
          Surface(
            color = Color(0xE810161F),
            shape = RoundedCornerShape(24.dp),
            modifier =
              Modifier.fillMaxSize().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
              ),
          ) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp)) {
              QueueHandleBar(
                onToggle = {
                  interactionTick++
                  haptics.toggle(false)
                  queueExpanded = false
                },
                onDragDelta = { dy ->
                  if (dy > 16f) {
                    haptics.toggle(false)
                    queueExpanded = false
                  }
                },
                onDragEnd = { vy ->
                  if (vy > 300f) {
                    haptics.toggle(false)
                    queueExpanded = false
                  }
                },
              )
              Text(
                text = "Continue Playing (${queue.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier.padding(bottom = 6.dp),
              )
              if (queue.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                  Text(
                    text = "Queue is empty",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.65f),
                  )
                }
              } else {
                ReorderableQueueLazyColumn(
                  queue = queue,
                  itemSpacing = 6.dp,
                  onMoveQueueTo = onMoveQueueTo,
                  modifier = Modifier.fillMaxSize(),
                ) { idx, _, item, isDragged ->
                  MusicModeQueueItemRow(
                    index = idx,
                    item = item,
                    isDragged = isDragged,
                    onPlay = {
                      interactionTick++
                      haptics.confirm()
                      onPlayQueueItem(item.queueItemId)
                    },
                    onRemove = {
                      interactionTick++
                      haptics.tap()
                      onRemoveQueueItem(item.queueItemId)
                    },
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun BlurredArtworkBackdrop(
  imageUrl: String?,
  prewarmedBitmap: ImageBitmap? = null,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val surfaceTint = MaterialTheme.colorScheme.primaryContainer
  var localBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

  LaunchedEffect(imageUrl, prewarmedBitmap) {
    if (prewarmedBitmap != null) {
      localBitmap = prewarmedBitmap
      return@LaunchedEffect
    }
    if (imageUrl.isNullOrBlank()) {
      localBitmap = null
      return@LaunchedEffect
    }
    localBitmap =
      withContext(Dispatchers.IO) {
        runCatching {
          val loader = ImageLoader(context)
          val req =
            ImageRequest.Builder(context)
              .data(imageUrl)
              .size(128, 128)
              .allowHardware(false)
              .build()
          val res = loader.execute(req) as? SuccessResult ?: return@runCatching null
          val raw = (res.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
          if (raw.isRecycled || raw.width <= 0 || raw.height <= 0) return@runCatching null
          val trimmed = trimLetterboxBars(raw)
          val scaled = Bitmap.createScaledBitmap(trimmed, 64, 64, true)
          boxBlurBitmap(scaled, radius = 6, passes = 2).asImageBitmap()
        }.getOrNull()
      }
  }

  val activeBitmap = prewarmedBitmap ?: localBitmap
  Box(modifier = modifier.background(Color(0xFF0A141E))) {
    AnimatedContent(
      targetState = activeBitmap,
      transitionSpec = {
        fadeIn(tween(550, easing = FastOutSlowInEasing)) togetherWith
          fadeOut(tween(550, easing = FastOutSlowInEasing))
      },
      label = "blurred_cover_backdrop",
    ) { bmp ->
      if (bmp != null) {
        Image(
          bitmap = bmp,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        Box(
          modifier =
            Modifier.fillMaxSize().background(
              Brush.verticalGradient(
                listOf(
                  surfaceTint.copy(alpha = 0.55f),
                  Color(0xFF0A141E),
                )
              )
            )
        )
      }
    }

    Box(
      modifier =
        Modifier.fillMaxSize().background(
          Brush.verticalGradient(
            listOf(
              Color.Black.copy(alpha = 0.28f),
              Color(0xFF061018).copy(alpha = 0.42f),
              Color(0xFF050B12).copy(alpha = 0.62f),
            )
          )
        ),
    )
  }
}

private fun boxBlurBitmap(source: Bitmap, radius: Int, passes: Int): Bitmap {
  val w = source.width
  val h = source.height
  val src = IntArray(w * h)
  val dst = IntArray(w * h)
  source.getPixels(src, 0, w, 0, 0, w, h)
  val div = radius * 2 + 1

  repeat(passes) {
    for (y in 0 until h) {
      var rSum = 0
      var gSum = 0
      var bSum = 0
      val rowOffset = y * w
      for (dx in -radius..radius) {
        val px = src[rowOffset + dx.coerceIn(0, w - 1)]
        rSum += (px shr 16) and 0xFF
        gSum += (px shr 8) and 0xFF
        bSum += px and 0xFF
      }
      for (x in 0 until w) {
        dst[rowOffset + x] =
          (0xFF shl 24) or
            ((rSum / div) shl 16) or
            ((gSum / div) shl 8) or
            (bSum / div)
        val prevPx = src[rowOffset + (x - radius).coerceIn(0, w - 1)]
        val nextPx = src[rowOffset + (x + radius + 1).coerceIn(0, w - 1)]
        rSum += ((nextPx shr 16) and 0xFF) - ((prevPx shr 16) and 0xFF)
        gSum += ((nextPx shr 8) and 0xFF) - ((prevPx shr 8) and 0xFF)
        bSum += (nextPx and 0xFF) - (prevPx and 0xFF)
      }
    }
    for (x in 0 until w) {
      var rSum = 0
      var gSum = 0
      var bSum = 0
      for (dy in -radius..radius) {
        val px = dst[dy.coerceIn(0, h - 1) * w + x]
        rSum += (px shr 16) and 0xFF
        gSum += (px shr 8) and 0xFF
        bSum += px and 0xFF
      }
      for (y in 0 until h) {
        src[y * w + x] =
          (0xFF shl 24) or
            ((rSum / div) shl 16) or
            ((gSum / div) shl 8) or
            (bSum / div)
        val prevPx = dst[(y - radius).coerceIn(0, h - 1) * w + x]
        val nextPx = dst[(y + radius + 1).coerceIn(0, h - 1) * w + x]
        rSum += ((nextPx shr 16) and 0xFF) - ((prevPx shr 16) and 0xFF)
        gSum += ((nextPx shr 8) and 0xFF) - ((prevPx shr 8) and 0xFF)
        bSum += (nextPx and 0xFF) - (prevPx and 0xFF)
      }
    }
  }
  return Bitmap.createBitmap(src, w, h, Bitmap.Config.ARGB_8888)
}
