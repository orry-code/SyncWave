package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.sync.QueueItem
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Shared reorder state holder managing live midpoint swapping, 0.5s long-press activation,
 * pixel height tracking, and commit-on-drop semantics.
 */
class QueueReorderController(
  private val spacingPx: Float,
  private val haptics: SyncHaptics? = null,
  private val onCommitMove: (queueItemId: String, toIndex: Int) -> Unit,
  private val onDragActiveChanged: (Boolean) -> Unit,
) {
  val localQueue = mutableStateListOf<QueueItem>()
  val itemHeights = mutableStateMapOf<String, Float>()

  var draggedItemId by mutableStateOf<String?>(null)
    private set

  var dragOffsetY by mutableFloatStateOf(0f)
    private set

  private var initialIndex = -1

  fun syncExternalQueue(external: List<QueueItem>) {
    val activeId = draggedItemId
    if (activeId != null) {
      if (external.none { it.queueItemId == activeId }) {
        cancelDrag()
      } else {
        return
      }
    }
    val currentIds = localQueue.map { it.queueItemId }
    val nextIds = external.map { it.queueItemId }
    if (currentIds != nextIds || localQueue.size != external.size) {
      localQueue.clear()
      localQueue.addAll(external)
    } else {
      // Refresh metadata in place without disturbing animations
      external.forEachIndexed { idx, item ->
        if (localQueue[idx] != item) {
          localQueue[idx] = item
        }
      }
    }
  }

  fun beginDrag(itemId: String) {
    val idx = localQueue.indexOfFirst { it.queueItemId == itemId }
    if (idx < 0) return
    draggedItemId = itemId
    dragOffsetY = 0f
    initialIndex = idx
    haptics?.confirm()
    onDragActiveChanged(true)
  }

  fun updateDrag(deltaY: Float) {
    val activeId = draggedItemId ?: return
    dragOffsetY += deltaY
    var currentIdx = localQueue.indexOfFirst { it.queueItemId == activeId }
    if (currentIdx < 0) return

    // Swap downwards if center crosses lower sibling midpoint
    while (currentIdx < localQueue.lastIndex) {
      val nextItem = localQueue[currentIdx + 1]
      val nextHeight = (itemHeights[nextItem.queueItemId] ?: 140f) + spacingPx
      val threshold = nextHeight * 0.52f
      if (dragOffsetY > threshold) {
        val moved = localQueue.removeAt(currentIdx)
        localQueue.add(currentIdx + 1, moved)
        dragOffsetY -= nextHeight
        currentIdx += 1
        haptics?.segmentTick()
      } else {
        break
      }
    }

    // Swap upwards if center crosses upper sibling midpoint
    while (currentIdx > 0) {
      val prevItem = localQueue[currentIdx - 1]
      val prevHeight = (itemHeights[prevItem.queueItemId] ?: 140f) + spacingPx
      val threshold = -prevHeight * 0.52f
      if (dragOffsetY < threshold) {
        val moved = localQueue.removeAt(currentIdx)
        localQueue.add(currentIdx - 1, moved)
        dragOffsetY += prevHeight
        currentIdx -= 1
        haptics?.segmentTick()
      } else {
        break
      }
    }
  }

  fun finishDrag() {
    val activeId = draggedItemId ?: return
    val finalIdx = localQueue.indexOfFirst { it.queueItemId == activeId }
    draggedItemId = null
    dragOffsetY = 0f
    onDragActiveChanged(false)
    if (finalIdx >= 0 && finalIdx != initialIndex) {
      haptics?.confirm()
      onCommitMove(activeId, finalIdx)
    }
    initialIndex = -1
  }

  fun cancelDrag() {
    if (draggedItemId == null) return
    draggedItemId = null
    dragOffsetY = 0f
    initialIndex = -1
    onDragActiveChanged(false)
  }
}

@Composable
fun rememberQueueReorderController(
  queue: List<QueueItem>,
  itemSpacing: Dp,
  onMoveQueueTo: (queueItemId: String, toIndex: Int) -> Unit,
  onDragActiveChanged: (Boolean) -> Unit = {},
): QueueReorderController {
  val density = LocalDensity.current
  val spacingPx = with(density) { itemSpacing.toPx() }
  val haptics = rememberSyncHaptics()
  val commitState by rememberUpdatedState(onMoveQueueTo)
  val dragActiveState by rememberUpdatedState(onDragActiveChanged)

  val controller =
    remember(spacingPx, haptics) {
      QueueReorderController(
        spacingPx = spacingPx,
        haptics = haptics,
        onCommitMove = { id, idx -> commitState(id, idx) },
        onDragActiveChanged = { active -> dragActiveState(active) },
      )
    }

  LaunchedEffect(queue, controller.draggedItemId) {
    controller.syncExternalQueue(queue)
  }

  return controller
}

/**
 * Modifier adding exact 0.5-second hold-to-drag detection on the queue row,
 * live vertical translation, spring lift scale, and smooth sibling index swap offset animation.
 */
@Composable
fun Modifier.holdToReorderItem(
  itemId: String,
  currentIndex: Int,
  controller: QueueReorderController,
  spacingPx: Float,
  holdDurationMs: Long = 500L,
): Modifier {
  val touchSlop = LocalViewConfiguration.current.touchSlop
  val isDragged = controller.draggedItemId == itemId
  val anyDragged = controller.draggedItemId != null

  // Track smooth spring offset when a sibling swap shifts this row's index
  var lastIndex by remember(itemId) { mutableIntStateOf(currentIndex) }
  val siblingAnimOffset = remember(itemId) { Animatable(0f) }

  LaunchedEffect(currentIndex, isDragged) {
    val diff = lastIndex - currentIndex
    if (!isDragged && diff != 0) {
      val avgHeight = (controller.itemHeights[itemId] ?: 140f) + spacingPx
      siblingAnimOffset.snapTo(siblingAnimOffset.value + diff * avgHeight)
      siblingAnimOffset.animateTo(
        targetValue = 0f,
        animationSpec =
          spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMediumLow,
          ),
      )
    } else if (isDragged) {
      siblingAnimOffset.snapTo(0f)
    }
    lastIndex = currentIndex
  }

  val scale by
    animateFloatAsState(
      targetValue =
        when {
          isDragged -> 1.035f
          anyDragged -> 0.985f
          else -> 1f
        },
      animationSpec =
        spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessMedium,
        ),
      label = "reorder_item_scale",
    )

  val elevationPx =
    with(LocalDensity.current) {
      animateDpAsState(
        targetValue = if (isDragged) 14.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "reorder_item_elev",
      ).value.toPx()
    }

  return this.onGloballyPositioned { coords ->
      controller.itemHeights[itemId] = coords.size.height.toFloat()
    }
    .zIndex(if (isDragged) 20f else 0f)
    .graphicsLayer {
      translationY = if (isDragged) controller.dragOffsetY else siblingAnimOffset.value
      scaleX = scale
      scaleY = scale
      shadowElevation = elevationPx
    }
    .pointerInput(itemId) {
      awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        // Wait 500ms while pointer remains stationary inside touchSlop
        val abortedBeforeHold =
          withTimeoutOrNull(holdDurationMs) {
            while (true) {
              val event = awaitPointerEvent(PointerEventPass.Main)
              val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
              if (!change.pressed) return@withTimeoutOrNull true
              if ((change.position - down.position).getDistance() > touchSlop) {
                return@withTimeoutOrNull true
              }
            }
            @Suppress("UNREACHABLE_CODE")
            true
          }

        if (abortedBeforeHold == true) {
          // Released or scrolled normally before 0.5s hold elapsed
          return@awaitEachGesture
        }

        // Exact 0.5s hold completed -> engage drag mode and intercept in Initial pass
        controller.beginDrag(itemId)
        try {
          while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
              change.consume()
              break
            }
            val dy = change.positionChange().y
            change.consume()
            if (dy != 0f) {
              controller.updateDrag(dy)
            }
          }
          controller.finishDrag()
        } catch (_: Exception) {
          controller.cancelDrag()
        }
      }
    }
}

/**
 * Non-lazy reorderable queue Column for embedding inside scrollable Room screens.
 */
@Composable
fun ReorderableQueueColumn(
  queue: List<QueueItem>,
  itemSpacing: Dp = 4.dp,
  onMoveQueueTo: (queueItemId: String, toIndex: Int) -> Unit,
  onDragActiveChanged: (Boolean) -> Unit = {},
  modifier: Modifier = Modifier,
  itemContent: @Composable (index: Int, totalCount: Int, item: QueueItem, isDragged: Boolean, dragModifier: Modifier) -> Unit,
) {
  val density = LocalDensity.current
  val spacingPx = with(density) { itemSpacing.toPx() }
  val controller =
    rememberQueueReorderController(
      queue = queue,
      itemSpacing = itemSpacing,
      onMoveQueueTo = onMoveQueueTo,
      onDragActiveChanged = onDragActiveChanged,
    )

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(itemSpacing),
  ) {
    val total = controller.localQueue.size
    controller.localQueue.forEachIndexed { idx, item ->
      key(item.queueItemId) {
        val isDragged = controller.draggedItemId == item.queueItemId
        val dragMod =
          Modifier.holdToReorderItem(
            itemId = item.queueItemId,
            currentIndex = idx,
            controller = controller,
            spacingPx = spacingPx,
          )
        Box(modifier = dragMod) {
          itemContent(idx, total, item, isDragged, Modifier)
        }
      }
    }
  }
}

/**
 * LazyColumn reorderable queue for expanded Music Mode bottom drawer with nested scrolling disabled
 * while an item is actively being dragged.
 */
@Composable
fun ReorderableQueueLazyColumn(
  queue: List<QueueItem>,
  itemSpacing: Dp = 4.dp,
  contentPadding: PaddingValues = PaddingValues(vertical = 4.dp),
  onMoveQueueTo: (queueItemId: String, toIndex: Int) -> Unit,
  onDragActiveChanged: (Boolean) -> Unit = {},
  modifier: Modifier = Modifier,
  itemContent: @Composable (index: Int, totalCount: Int, item: QueueItem, isDragged: Boolean) -> Unit,
) {
  val density = LocalDensity.current
  val spacingPx = with(density) { itemSpacing.toPx() }
  val listState = rememberLazyListState()
  val controller =
    rememberQueueReorderController(
      queue = queue,
      itemSpacing = itemSpacing,
      onMoveQueueTo = onMoveQueueTo,
      onDragActiveChanged = onDragActiveChanged,
    )

  val total = controller.localQueue.size
  LazyColumn(
    state = listState,
    userScrollEnabled = controller.draggedItemId == null,
    contentPadding = contentPadding,
    verticalArrangement = Arrangement.spacedBy(itemSpacing),
    modifier = modifier.fillMaxWidth(),
  ) {
    itemsIndexed(
      items = controller.localQueue,
      key = { _, item -> item.queueItemId },
    ) { idx, item ->
      val isDragged = controller.draggedItemId == item.queueItemId
      val dragMod =
        Modifier.holdToReorderItem(
          itemId = item.queueItemId,
          currentIndex = idx,
          controller = controller,
          spacingPx = spacingPx,
        )
      Box(modifier = dragMod) {
        itemContent(idx, total, item, isDragged)
      }
    }
  }
}
