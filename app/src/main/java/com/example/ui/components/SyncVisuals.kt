package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.network.AppUpdateInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object ClockFormatter {
  private val timeWithCentisFormat = SimpleDateFormat("hh:mm:ss.SS a", Locale.US)
  private val timeShortFormat = SimpleDateFormat("hh:mm:ss a", Locale.US)

  fun formatWallClockWithMillis(epochMs: Long): String {
    return synchronized(timeWithCentisFormat) {
      timeWithCentisFormat.format(Date(epochMs))
    }
  }

  fun formatWallClockShort(epochMs: Long): String {
    return synchronized(timeShortFormat) {
      timeShortFormat.format(Date(epochMs))
    }
  }

  fun formatTrackSeconds(seconds: Double): String {
    val total = seconds.toInt().coerceAtLeast(0)
    val mins = total / 60
    val secs = total % 60
    return String.format(Locale.US, "%d:%02d", mins, secs)
  }

  fun formatSignedMs(ms: Long): String {
    return if (ms >= 0) "+${ms}ms" else "${ms}ms"
  }
}

/**
 * Material 3 Expressive segmented list corner geometry:
 * outer corners are 22.dp while shared inner corners are 6.dp.
 */
fun segmentedListItemShape(index: Int, totalCount: Int): Shape {
  val outer = 22.dp
  val inner = 6.dp
  return when {
    totalCount <= 1 -> RoundedCornerShape(outer)
    index == 0 ->
      RoundedCornerShape(
        topStart = outer,
        topEnd = outer,
        bottomStart = inner,
        bottomEnd = inner,
      )
    index == totalCount - 1 ->
      RoundedCornerShape(
        topStart = inner,
        topEnd = inner,
        bottomStart = outer,
        bottomEnd = outer,
      )
    else -> RoundedCornerShape(inner)
  }
}

/**
 * Live monochromatic ambient gradient driven strictly by the phone's system color scheme.
 * Drifts smoothly and subtly responds to active playback/countdown intensity.
 */
@Composable
fun MonochromaticLiveBackground(
  activityLevel: Float = 0.35f,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val isDark = isSystemInDarkTheme()
  val colorScheme = MaterialTheme.colorScheme
  val baseLow = colorScheme.surfaceContainerLowest
  val baseMid = colorScheme.surface
  val baseHigh = colorScheme.surfaceContainerHigh
  val monoAccent = colorScheme.primary
  val monoContainer = colorScheme.primaryContainer

  val animatedIntensity by
    animateFloatAsState(
      targetValue = activityLevel.coerceIn(0.15f, 1f),
      animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
      label = "mono_bg_intensity",
    )

  val infinite = rememberInfiniteTransition(label = "mono_gradient_drift")
  val driftAngle by
    infinite.animateFloat(
      initialValue = 0f,
      targetValue = (2f * PI).toFloat(),
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 16000, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "drift_angle",
    )
  val pulse by
    infinite.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 5200, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "breathe_pulse",
    )

  Box(modifier = modifier.fillMaxSize()) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height

      // 1. Base monochromatic tonal vertical sweep
      val topTone = lerp(baseLow, monoContainer, if (isDark) 0.14f else 0.18f)
      val midTone = baseMid
      val bottomTone = lerp(baseLow, baseHigh, 0.55f)
      drawRect(
        brush =
          Brush.verticalGradient(
            colors = listOf(topTone, midTone, bottomTone),
          )
      )

      // 2. Primary drifting monochromatic light pool (top-left -> center-right sweep)
      val orb1Center =
        Offset(
          x = w * (0.30f + 0.32f * cos(driftAngle)),
          y = h * (0.20f + 0.14f * sin(driftAngle * 1.2f)),
        )
      val orb1Alpha =
        (if (isDark) 0.13f else 0.12f) * (0.72f + 0.28f * pulse) * (0.65f + 0.55f * animatedIntensity)
      drawRect(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                monoAccent.copy(alpha = orb1Alpha.coerceIn(0.04f, 0.24f)),
                monoContainer.copy(alpha = (orb1Alpha * 0.45f).coerceIn(0.02f, 0.12f)),
                Color.Transparent,
              ),
            center = orb1Center,
            radius = (w.coerceAtLeast(h) * 0.78f),
          )
      )

      // 3. Secondary counter-drifting monochromatic tone near bottom
      val orb2Center =
        Offset(
          x = w * (0.72f - 0.30f * sin(driftAngle * 0.8f)),
          y = h * (0.78f + 0.10f * cos(driftAngle)),
        )
      val orb2Alpha =
        (if (isDark) 0.11f else 0.10f) * (0.8f + 0.2f * (1f - pulse)) * (0.6f + 0.5f * animatedIntensity)
      drawRect(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                monoContainer.copy(alpha = orb2Alpha.coerceIn(0.03f, 0.22f)),
                monoAccent.copy(alpha = (orb2Alpha * 0.28f).coerceIn(0.01f, 0.09f)),
                Color.Transparent,
              ),
            center = orb2Center,
            radius = (w.coerceAtLeast(h) * 0.72f),
          )
      )
    }

    content()
  }
}

@Composable
fun UpdateAvailableBanner(
  update: AppUpdateInfo,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val clipboard = LocalClipboardManager.current
  val haptics = rememberSyncHaptics()

  Surface(
    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
    shape = MaterialTheme.shapes.large,
    modifier = modifier.fillMaxWidth().testTag("update_available_banner"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Surface(
        color = MaterialTheme.colorScheme.primary,
        shape = CircleShape,
        modifier = Modifier.size(36.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Default.SystemUpdate,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(18.dp),
          )
        }
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Update v${update.latestVersion} available",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
          text = "Published on GitHub Releases",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
        )
      }
      Button(
        onClick = {
          haptics.confirm()
          val opened =
            runCatching {
              val intent =
                Intent(Intent.ACTION_VIEW, Uri.parse(update.preferredOpenUrl)).apply {
                  addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
              context.startActivity(intent)
            }.isSuccess
          if (!opened) {
            clipboard.setText(AnnotatedString(update.preferredOpenUrl))
          }
        },
        shape = CircleShape,
        modifier = Modifier.height(40.dp).testTag("banner_download_update_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.OpenInNew,
          contentDescription = null,
          modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text("Get", fontWeight = FontWeight.Bold)
      }
      IconButton(
        onClick = {
          haptics.tap()
          onDismiss()
        },
        modifier = Modifier.size(40.dp).testTag("dismiss_update_banner_button"),
      ) {
        Icon(
          imageVector = Icons.Default.Close,
          contentDescription = "Dismiss update banner",
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

