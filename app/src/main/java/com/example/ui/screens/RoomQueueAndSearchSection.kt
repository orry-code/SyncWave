package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.network.MusicSearchFilter
import com.example.sync.MusicSearchResult
import com.example.sync.MusicSearchResultType
import com.example.sync.QueueItem
import com.example.ui.components.ClockFormatter
import com.example.ui.components.FadedEdgeMarqueeText
import com.example.ui.components.ReorderableQueueColumn
import com.example.ui.components.buildTrimmedArtworkRequest
import com.example.ui.components.expressivePressScale
import com.example.ui.components.rememberSyncHaptics
import com.example.ui.components.segmentedListItemShape
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RoomQueueCard(
  queue: List<QueueItem>,
  isHost: Boolean,
  autoplayEnabled: Boolean,
  autoplaySuggestion: QueueItem?,
  hasCurrentTrack: Boolean,
  onToggleAutoplay: (Boolean) -> Unit,
  onPlayNext: () -> Unit,
  onPlayQueueItem: (String) -> Unit,
  onMoveQueueTo: (String, Int) -> Unit,
  onDragActiveChanged: (Boolean) -> Unit = {},
  onRemoveItem: (String) -> Unit,
  onClearQueue: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptics = rememberSyncHaptics()
  val context = LocalContext.current

  Card(
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.86f)
      ),
    shape = MaterialTheme.shapes.large,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = CircleShape,
          ) {
            Icon(
              imageVector = Icons.Default.QueueMusic,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(8.dp).size(18.dp),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Up Next",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            val subText =
              if (queue.size > 1) "${queue.size} tracks · Swipe right to remove · Hold to reorder"
              else if (queue.size == 1) "1 track queued · Swipe right to remove"
              else "0 tracks queued"
            FadedEdgeMarqueeText(
              text = subText,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Normal,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        if (queue.isNotEmpty() || (autoplayEnabled && autoplaySuggestion != null)) {
          val nextInteraction = remember { MutableInteractionSource() }
          FilledTonalButton(
            onClick = {
              haptics.confirm()
              onPlayNext()
            },
            interactionSource = nextInteraction,
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            modifier =
              Modifier.height(48.dp)
                .expressivePressScale(nextInteraction)
                .testTag("queue_play_next_button"),
          ) {
            Icon(
              imageVector = Icons.Default.SkipNext,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("Next", fontWeight = FontWeight.Bold)
          }
        }
      }

      if (queue.isNotEmpty()) {
        val clearInteraction = remember { MutableInteractionSource() }
        FilledTonalButton(
          onClick = {
            haptics.confirm()
            onClearQueue()
          },
          interactionSource = clearInteraction,
          shape = CircleShape,
          colors =
            ButtonDefaults.filledTonalButtonColors(
              containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
              contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ),
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
          modifier =
            Modifier.fillMaxWidth()
              .height(48.dp)
              .expressivePressScale(clearInteraction)
              .testTag("clear_queue_button"),
        ) {
          Icon(
            imageVector = Icons.Default.DeleteSweep,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = "Delete all",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      // Autoplay Priority Bar (Host-authoritative YouTube suggestion after queue ends)
      Surface(
        color =
          if (autoplayEnabled) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
          else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Default.AllInclusive,
            contentDescription = null,
            tint =
              if (autoplayEnabled) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "YouTube Autoplay",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            FadedEdgeMarqueeText(
              text =
                if (!autoplayEnabled) "Off · Stops after last track"
                else if (queue.isNotEmpty()) "Queue plays first · Seeds from last track"
                else "Prioritizes Room Creator's Up Next",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Normal,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (isHost) {
            Switch(
              checked = autoplayEnabled,
              onCheckedChange = { enabled ->
                haptics.toggle(enabled)
                onToggleAutoplay(enabled)
              },
              modifier = Modifier.testTag("autoplay_toggle_switch"),
            )
          } else {
            Surface(
              color =
                if (autoplayEnabled) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHighest,
              shape = CircleShape,
            ) {
              Text(
                text = if (autoplayEnabled) "Creator On" else "Creator Off",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color =
                  if (autoplayEnabled) MaterialTheme.colorScheme.onPrimaryContainer
                  else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
          }
        }
      }

      var lastNonEmptyQueue by remember { mutableStateOf(queue) }
      if (queue.isNotEmpty()) {
        lastNonEmptyQueue = queue
      }

      AnimatedContent(
        targetState = queue.isEmpty(),
        transitionSpec = {
          fadeIn(tween(220, easing = FastOutSlowInEasing)) togetherWith
            fadeOut(tween(180, easing = FastOutSlowInEasing))
        },
        label = "queue_content_fade",
      ) { isEmpty ->
        if (isEmpty) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.MusicNote,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(28.dp),
                )
                Text(
                  text = "Queue is empty",
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "Queued songs always play ahead of YouTube Autoplay.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            if (autoplayEnabled && hasCurrentTrack) {
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                shape = MaterialTheme.shapes.medium,
                modifier =
                  Modifier.fillMaxWidth()
                    .testTag("autoplay_suggestion_card")
                    .clickable(enabled = autoplaySuggestion != null) {
                      haptics.confirm()
                      onPlayNext()
                    },
              ) {
                if (autoplaySuggestion != null) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    AsyncImage(
                      model =
                        remember(autoplaySuggestion.thumbnailUrl) {
                          buildTrimmedArtworkRequest(context, autoplaySuggestion.thumbnailUrl)
                        },
                      contentDescription = "Autoplay suggestion artwork for ${autoplaySuggestion.title}",
                      contentScale = ContentScale.Crop,
                      modifier =
                        Modifier.size(46.dp)
                          .clip(RoundedCornerShape(14.dp))
                          .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    )
                    Column(
                      modifier = Modifier.weight(1f),
                      verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                      Text(
                        text = "AUTOPLAY UP NEXT",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                      )
                      FadedEdgeMarqueeText(
                        text = autoplaySuggestion.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                      )
                      val sugMeta = buildString {
                        if (autoplaySuggestion.artist.isNotBlank()) {
                          append(autoplaySuggestion.artist)
                          append(" · ")
                        }
                        append(autoplaySuggestion.addedBy.ifBlank { "Room Creator" })
                      }
                      FadedEdgeMarqueeText(
                        text = sugMeta,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    FilledTonalButton(
                      onClick = {
                        haptics.confirm()
                        onPlayNext()
                      },
                      shape = CircleShape,
                      modifier = Modifier.height(44.dp).testTag("autoplay_play_now_button"),
                    ) {
                      Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                      )
                      Spacer(Modifier.width(4.dp))
                      Text("Play")
                    }
                  }
                } else {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    LoadingIndicator(
                      color = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(22.dp),
                    )
                    FadedEdgeMarqueeText(
                      text = "Finding Room Creator's next YouTube suggestion...",
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.Medium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        } else {
          val displayQueue = if (queue.isNotEmpty()) queue else lastNonEmptyQueue
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ReorderableQueueColumn(
              queue = displayQueue,
              itemSpacing = 3.dp,
              onMoveQueueTo = onMoveQueueTo,
              onDragActiveChanged = onDragActiveChanged,
            ) { index, totalCount, item, isDragged, _ ->
              QueueItemRow(
                index = index,
                totalCount = totalCount,
                item = item,
                isDragged = isDragged,
                onPlayNow = {
                  if (queue.isNotEmpty()) {
                    haptics.confirm()
                    onPlayQueueItem(item.queueItemId)
                  }
                },
                onRemove = {
                  if (queue.isNotEmpty()) {
                    haptics.tap()
                    onRemoveItem(item.queueItemId)
                  }
                },
              )
            }
            val tailTitle = displayQueue.lastOrNull()?.title
            if (autoplayEnabled && tailTitle != null) {
              Surface(
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth(),
              ) {
                FadedEdgeMarqueeText(
                  text = "Autoplay will continue from \"$tailTitle\" after the queue finishes",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Normal,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun QueueItemRow(
  index: Int,
  totalCount: Int,
  item: QueueItem,
  isDragged: Boolean,
  onPlayNow: () -> Unit,
  onRemove: () -> Unit,
) {
  val context = LocalContext.current
  val density = LocalDensity.current
  val haptics = rememberSyncHaptics()
  val scope = rememberCoroutineScope()

  val rowShape =
    if (isDragged) RoundedCornerShape(20.dp) else segmentedListItemShape(index, totalCount)
  val maxElasticPullPx = with(density) { 108.dp.toPx() }
  val armThresholdPx = with(density) { 42.dp.toPx() }
  val dragOffset = remember(item.queueItemId) { Animatable(0f) }
  var isArmed by remember(item.queueItemId) { mutableStateOf(false) }

  val pullFraction = (dragOffset.value / maxElasticPullPx).coerceIn(0f, 1f)
  val pillVisible = !isDragged && dragOffset.value > 2f

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .height(IntrinsicSize.Min)
        .clip(rowShape)
        .testTag("queue_item_$index"),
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
          modifier =
            Modifier.graphicsLayer {
              val stretch = 0.88f + 0.22f * pullFraction
              scaleX = stretch
              scaleY = 1f - 0.05f * pullFraction
              transformOrigin = TransformOrigin(0f, 0.5f)
            },
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Default.DeleteSweep,
              contentDescription = null,
              tint =
                if (isArmed) MaterialTheme.colorScheme.onError
                else MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = if (isArmed) "Release to remove" else "Swipe right to remove",
              style = MaterialTheme.typography.labelLarge,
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
        if (isDragged) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.96f)
        else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
      shape = rowShape,
      modifier =
        Modifier.fillMaxWidth()
          .offset { IntOffset(dragOffset.value.roundToInt(), 0) }
          .graphicsLayer {
            scaleX = 1f + 0.04f * pullFraction
            transformOrigin = TransformOrigin(0f, 0.5f)
          }
          .pointerInput(item.queueItemId, isDragged) {
            if (isDragged) return@pointerInput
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
          .clickable(enabled = !isDragged && dragOffset.value < 6f) { onPlayNow() },
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "${index + 1}",
          fontFamily = JetBrainsMonoFontFamily,
          style = MaterialTheme.typography.labelSmall,
          color =
            if (isDragged) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.width(18.dp),
        )

        AsyncImage(
          model = remember(item.thumbnailUrl) { buildTrimmedArtworkRequest(context, item.thumbnailUrl) },
          contentDescription = "Thumbnail for ${item.title}",
          contentScale = ContentScale.Crop,
          modifier =
            Modifier.size(46.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(MaterialTheme.colorScheme.surfaceContainerHighest),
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
              else MaterialTheme.colorScheme.onSurface,
          )
          val meta = buildString {
            if (item.artist.isNotBlank()) append(item.artist)
            if (item.durationSeconds > 0) {
              if (isNotEmpty()) append(" · ")
              append(ClockFormatter.formatTrackSeconds(item.durationSeconds))
            }
            if (item.addedBy.isNotBlank()) {
              if (isNotEmpty()) append(" · ")
              append(item.addedBy)
            }
          }
          FadedEdgeMarqueeText(
            text = meta.ifBlank { item.videoId },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Normal,
            color =
              if (isDragged) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Icon(
            imageVector = Icons.Default.DragHandle,
            contentDescription = "Hold 0.5 seconds and drag to reorder",
            tint =
              if (isDragged) MaterialTheme.colorScheme.onPrimaryContainer
              else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            modifier = Modifier.padding(horizontal = 6.dp).size(20.dp),
          )
          IconButton(
            onClick = onRemove,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .size(38.dp)
                .testTag("queue_remove_$index"),
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Remove from queue",
              tint =
                if (isDragged) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun YouTubeMusicSearchCard(
  query: String,
  selectedFilter: MusicSearchFilter,
  results: List<MusicSearchResult>,
  isSearching: Boolean,
  addingResultId: String?,
  onQueryChange: (String) -> Unit,
  onFilterChange: (MusicSearchFilter) -> Unit,
  onSearchSubmit: () -> Unit,
  onAddToQueue: (MusicSearchResult) -> Unit,
  onPlayNow: (MusicSearchResult) -> Unit,
  modifier: Modifier = Modifier,
) {
  val keyboardController = LocalSoftwareKeyboardController.current
  val haptics = rememberSyncHaptics()

  Card(
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.86f)
      ),
    shape = MaterialTheme.shapes.large,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "YouTube Music",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = query,
          onValueChange = onQueryChange,
          singleLine = true,
          placeholder = { Text("Search songs, albums, playlists...") },
          leadingIcon = {
            Icon(
              imageVector = Icons.Default.Search,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
          },
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
          keyboardActions =
            KeyboardActions(
              onSearch = {
                haptics.tap()
                keyboardController?.hide()
                onSearchSubmit()
              }
            ),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = MaterialTheme.colorScheme.primary,
              unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
              focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
              unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.62f),
            ),
          shape = CircleShape,
          modifier = Modifier.weight(1f).testTag("ytm_search_input"),
        )

        val searchBtnInteraction = remember { MutableInteractionSource() }
        Button(
          onClick = {
            haptics.tap()
            keyboardController?.hide()
            onSearchSubmit()
          },
          interactionSource = searchBtnInteraction,
          enabled = query.isNotBlank() && !isSearching,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          shape = CircleShape,
          modifier =
            Modifier.height(54.dp)
              .expressivePressScale(searchBtnInteraction)
              .testTag("ytm_search_button"),
        ) {
          if (isSearching) {
            LoadingIndicator(
              color = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.size(24.dp),
            )
          } else {
            Text("Search", fontWeight = FontWeight.Bold)
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
      ) {
        val filters = MusicSearchFilter.entries
        filters.forEachIndexed { idx, filter ->
          val shapes =
            when (idx) {
              0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
              filters.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
              else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
          ToggleButton(
            checked = selectedFilter == filter,
            onCheckedChange = {
              haptics.toggle(true)
              onFilterChange(filter)
            },
            shapes = shapes,
            colors =
              ToggleButtonDefaults.toggleButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f),
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
              ),
            modifier = Modifier.height(44.dp).testTag("ytm_filter_${filter.name.lowercase()}"),
          ) {
            Text(filter.label, fontWeight = FontWeight.SemiBold)
          }
        }
      }

      val searchStateKey =
        when {
          isSearching && results.isEmpty() -> 0
          results.isEmpty() -> 1
          else -> 2
        }
      AnimatedContent(
        targetState = searchStateKey,
        transitionSpec = {
          fadeIn(tween(220, easing = FastOutSlowInEasing)) togetherWith
            fadeOut(tween(170, easing = FastOutSlowInEasing))
        },
        label = "ytm_search_state_fade",
      ) { stateKey ->
        when (stateKey) {
          0 -> {
            Box(
              modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
              contentAlignment = Alignment.Center,
            ) {
              LoadingIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp),
              )
            }
          }
          1 -> {
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = "Search any song, album, or playlist on YouTube Music to queue it for everyone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
              )
            }
          }
          else -> {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
              results.forEachIndexed { idx, item ->
                SearchResultRow(
                  index = idx,
                  totalCount = results.size,
                  item = item,
                  isAdding = addingResultId == item.id,
                  onAddToQueue = {
                    haptics.confirm()
                    onAddToQueue(item)
                  },
                  onPlayNow = {
                    haptics.confirm()
                    onPlayNow(item)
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SearchResultRow(
  index: Int,
  totalCount: Int,
  item: MusicSearchResult,
  isAdding: Boolean,
  onAddToQueue: () -> Unit,
  onPlayNow: () -> Unit,
) {
  val context = LocalContext.current
  val density = LocalDensity.current
  val haptics = rememberSyncHaptics()
  val scope = rememberCoroutineScope()

  val isCollection =
    item.type == MusicSearchResultType.ALBUM || item.type == MusicSearchResultType.PLAYLIST

  val rowShape = segmentedListItemShape(index, totalCount)
  val maxElasticPullPx = with(density) { 104.dp.toPx() }
  val armThresholdPx = with(density) { 38.dp.toPx() }
  val dragOffset = remember(item.id) { Animatable(0f) }
  var isArmed by remember(item.id) { mutableStateOf(false) }

  val pullFraction = (dragOffset.value / maxElasticPullPx).coerceIn(0f, 1f)
  val pillVisible = dragOffset.value > 2f

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .height(IntrinsicSize.Min)
        .clip(rowShape)
        .testTag("search_result_row_$index"),
  ) {
    // Stretched rubber-band M3 Expressive queue cue revealed underneath as user gently drags right
    if (pillVisible) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .fillMaxHeight()
            .background(
              if (isArmed) MaterialTheme.colorScheme.primaryContainer
              else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
            )
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
      ) {
        Surface(
          color =
            if (isArmed) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f),
          shape = CircleShape,
          modifier =
            Modifier.graphicsLayer {
              val stretch = 0.88f + 0.24f * pullFraction
              scaleX = stretch
              scaleY = 1f - 0.05f * pullFraction
              transformOrigin = TransformOrigin(0f, 0.5f)
            },
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = if (isArmed) Icons.Default.Check else Icons.Default.Add,
              contentDescription = null,
              tint =
                if (isArmed) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text =
                when {
                  isArmed && isCollection -> "Release to queue all"
                  isArmed -> "Release to queue"
                  else -> "Swipe right to queue"
                },
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color =
                if (isArmed) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSecondaryContainer,
            )
          }
        }
      }
    }

    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f),
      shape = rowShape,
      modifier =
        Modifier.fillMaxWidth()
          .offset { IntOffset(dragOffset.value.roundToInt(), 0) }
          .graphicsLayer {
            // Subtle horizontal elastic elongation anchored on the left edge
            scaleX = 1f + 0.045f * pullFraction
            transformOrigin = TransformOrigin(0f, 0.5f)
          }
          .pointerInput(item.id, isAdding) {
            if (isAdding) return@pointerInput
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
                  // Rubber-band non-linear elastic displacement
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
                val shouldQueue = isArmed || (dragOffset.value > 22f && vx > 320f)
                isArmed = false
                if (shouldQueue) {
                  if (!armedLocal) haptics.segmentTick()
                  onAddToQueue()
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
          .clickable(enabled = dragOffset.value < 6f) { onPlayNow() },
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier.size(48.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(MaterialTheme.colorScheme.surfaceContainerHighest),
          contentAlignment = Alignment.Center,
        ) {
          if (item.thumbnailUrl.isNotBlank()) {
            AsyncImage(
              model = remember(item.thumbnailUrl) { buildTrimmedArtworkRequest(context, item.thumbnailUrl) },
              contentDescription = "Artwork for ${item.title}",
              contentScale = ContentScale.Crop,
              modifier = Modifier.size(48.dp),
            )
          } else {
            Icon(
              imageVector = if (isCollection) Icons.Default.Album else Icons.Default.MusicNote,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
            )
          }
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          FadedEdgeMarqueeText(
            text = item.title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Surface(
              color =
                if (isCollection) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.primaryContainer,
              shape = CircleShape,
            ) {
              Text(
                text = item.type.name,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color =
                  if (isCollection) MaterialTheme.colorScheme.onSecondaryContainer
                  else MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
              )
            }
            FadedEdgeMarqueeText(
              text = item.subtitle,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Normal,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.weight(1f),
            )
          }
        }

        if (isAdding) {
          LoadingIndicator(
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(30.dp),
          )
        } else {
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(
              onClick = onPlayNow,
              modifier = Modifier.size(44.dp),
            ) {
              Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = "Play now",
                tint = MaterialTheme.colorScheme.onSurface,
              )
            }
            val addInt = remember { MutableInteractionSource() }
            FilledTonalButton(
              onClick = onAddToQueue,
              interactionSource = addInt,
              shape = CircleShape,
              colors =
                ButtonDefaults.filledTonalButtonColors(
                  containerColor = MaterialTheme.colorScheme.primaryContainer,
                  contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
              modifier =
                Modifier.height(44.dp)
                  .expressivePressScale(addInt)
                  .testTag("search_queue_button_$index"),
            ) {
              Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text(
                text = if (isCollection) "All" else "Queue",
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }
    }
  }
}
