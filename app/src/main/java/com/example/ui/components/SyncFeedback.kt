package com.example.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView

@Stable
class SyncHaptics(private val view: View) {
  fun tap() {
    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
  }

  fun tick() {
    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
  }

  fun segmentTick() {
    val constant =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
      } else {
        HapticFeedbackConstants.CLOCK_TICK
      }
    view.performHapticFeedback(constant)
  }

  fun toggle(checked: Boolean) {
    val constant =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        if (checked) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
      } else {
        HapticFeedbackConstants.CONTEXT_CLICK
      }
    view.performHapticFeedback(constant)
  }

  fun confirm() {
    val constant =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.CONFIRM
      } else {
        HapticFeedbackConstants.CONTEXT_CLICK
      }
    view.performHapticFeedback(constant)
  }

  fun reject() {
    val constant =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.REJECT
      } else {
        HapticFeedbackConstants.LONG_PRESS
      }
    view.performHapticFeedback(constant)
  }
}

@Composable
fun rememberSyncHaptics(): SyncHaptics {
  val view = LocalView.current
  return remember(view) { SyncHaptics(view) }
}

/**
 * Adds Material 3 Expressive spring-physics scale compression on press while preserving native ripple.
 */
fun Modifier.expressivePressScale(
  interactionSource: InteractionSource,
  pressedScale: Float = 0.965f,
): Modifier = composed {
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by
    animateFloatAsState(
      targetValue = if (isPressed) pressedScale else 1f,
      animationSpec =
        spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessHigh,
        ),
      label = "expressive_press_scale",
    )
  this.graphicsLayer {
    scaleX = scale
    scaleY = scale
  }
}
