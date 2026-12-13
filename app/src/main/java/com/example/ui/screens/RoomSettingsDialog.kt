package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.sync.AppUpdateNotifier
import com.example.sync.DeviceRole
import com.example.ui.components.ClockFormatter
import com.example.ui.components.FadedEdgeMarqueeText
import com.example.ui.components.expressivePressScale
import com.example.ui.components.rememberSyncHaptics
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.SyncWaveUiState
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.delay

private const val SYNCWAVE_GITHUB_REPO_URL = "https://github.com/orry-code/SyncWave"
private const val SYNCWAVE_SHARE_TEXT =
  "Download SyncWave APK and sync music across phones on GitHub:\n$SYNCWAVE_GITHUB_REPO_URL"

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RoomSettingsDialog(
  uiState: SyncWaveUiState,
  onDelayChange: (Double) -> Unit,
  onAdjustManualOffset: (Long) -> Unit,
  onResetManualOffset: () -> Unit,
  onScreenSaverVisibilitySecondsChange: (Int) -> Unit,
  onToggleAutoplay: (Boolean) -> Unit,
  onOpenScreenSaver: () -> Unit,
  onTriggerNtpResync: () -> Unit,
  onUnlockSpeakers: () -> Unit,
  onShowQr: () -> Unit,
  onCheckForUpdates: () -> Unit,
  onNotificationPermissionChanged: (Boolean) -> Unit,
  onLeaveRoom: () -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val clipboard = LocalClipboardManager.current
  val haptics = rememberSyncHaptics()
  val isHost = uiState.role == DeviceRole.HOST
  val autoplayEnabled = uiState.roomSnapshot?.autoplayEnabled ?: true
  val delaySeconds = uiState.roomSnapshot?.delaySeconds ?: 5.0
  var lastHapticDelay by remember { mutableDoubleStateOf(delaySeconds) }
  var lastHapticVisibility by remember { mutableIntStateOf(uiState.screenSaverVisibilitySeconds) }
  var lastHapticOffset by remember { mutableIntStateOf(uiState.manualOffsetMs.toInt()) }
  var shareStatusMessage by remember { mutableStateOf<String?>(null) }
  var hasNotifPermission by remember {
    mutableStateOf(AppUpdateNotifier.hasNotificationPermission(context))
  }
  val notifPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasNotifPermission = granted
      onNotificationPermissionChanged(granted)
    }

  LaunchedEffect(shareStatusMessage) {
    if (shareStatusMessage != null) {
      delay(2500L)
      shareStatusMessage = null
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Card(
      colors =
        CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
      shape = MaterialTheme.shapes.extraLarge,
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 24.dp)
          .widthIn(max = 520.dp)
          .heightIn(max = 640.dp)
          .testTag("room_settings_dialog"),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        // Fixed Header
        Row(
          modifier =
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Room & Sync Settings",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            FadedEdgeMarqueeText(
              text = "Room ${uiState.roomCode} · ${uiState.displayName.ifBlank { "My Phone" }}",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Normal,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = {
              haptics.tap()
              onDismiss()
            },
            modifier = Modifier.size(48.dp).testTag("close_settings_dialog_button"),
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Close settings",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        // Scrollable Settings Body
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .weight(1f, fill = false)
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 18.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          // 1. Music Play / Pause Delay Time (Schedule Lead Time)
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Box(
                    modifier =
                      Modifier.size(38.dp)
                        .clip(MaterialShapes.Clover4Leaf.toShape())
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.Default.Schedule,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onSecondaryContainer,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    FadedEdgeMarqueeText(
                      text = "Play / Pause Delay Time",
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.SemiBold,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    FadedEdgeMarqueeText(
                      text =
                        if (isHost) "Lead buffer before synced play or pause (1s – 15s)"
                        else "Synced from Host room lead time",
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = FontWeight.Normal,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                  color = MaterialTheme.colorScheme.secondaryContainer,
                  shape = CircleShape,
                ) {
                  Text(
                    text = String.format("%.1fs", delaySeconds),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                  )
                }
              }

              if (isHost) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  val minusInt = remember { MutableInteractionSource() }
                  FilledTonalIconButton(
                    onClick = {
                      haptics.tick()
                      onDelayChange((delaySeconds - 0.5).coerceAtLeast(1.0))
                    },
                    interactionSource = minusInt,
                    enabled = delaySeconds > 1.0,
                    colors =
                      IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                      ),
                    modifier =
                      Modifier.size(48.dp)
                        .expressivePressScale(minusInt)
                        .testTag("dialog_delay_minus"),
                  ) {
                    Icon(Icons.Default.Remove, contentDescription = "Decrease delay by 0.5 seconds")
                  }

                  Slider(
                    value = delaySeconds.toFloat(),
                    onValueChange = { raw ->
                      val stepped = (round(raw * 2f) / 2f).toDouble().coerceIn(1.0, 15.0)
                      if (stepped != lastHapticDelay) {
                        lastHapticDelay = stepped
                        haptics.segmentTick()
                      }
                      onDelayChange(stepped)
                    },
                    valueRange = 1f..15f,
                    steps = 27,
                    colors =
                      SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                      ),
                    modifier = Modifier.weight(1f).testTag("dialog_delay_slider"),
                  )

                  val plusInt = remember { MutableInteractionSource() }
                  FilledTonalIconButton(
                    onClick = {
                      haptics.tick()
                      onDelayChange((delaySeconds + 0.5).coerceAtMost(15.0))
                    },
                    interactionSource = plusInt,
                    enabled = delaySeconds < 15.0,
                    colors =
                      IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                      ),
                    modifier =
                      Modifier.size(48.dp)
                        .expressivePressScale(plusInt)
                        .testTag("dialog_delay_plus"),
                  ) {
                    Icon(Icons.Default.Add, contentDescription = "Increase delay by 0.5 seconds")
                  }
                }
              }
            }
          }

          // 2. Bluetooth / Acoustic Offset Fixer
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Box(
                    modifier =
                      Modifier.size(38.dp)
                        .clip(MaterialShapes.Cookie9Sided.toShape())
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.Default.Tune,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onPrimaryContainer,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    FadedEdgeMarqueeText(
                      text = "Bluetooth Offset Fixer",
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.SemiBold,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    FadedEdgeMarqueeText(
                      text = "Dial out Bluetooth / wireless speaker delay (±500ms)",
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = FontWeight.Normal,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                if (uiState.manualOffsetMs != 0L) {
                  TextButton(
                    onClick = {
                      haptics.tap()
                      onResetManualOffset()
                    },
                    modifier = Modifier.testTag("dialog_offset_reset"),
                  ) {
                    Text("Reset")
                  }
                }
              }

              Slider(
                value = uiState.manualOffsetMs.toFloat(),
                onValueChange = { raw ->
                  val snapped = ((raw / 5f).roundToInt() * 5).coerceIn(-500, 500)
                  if (snapped != lastHapticOffset) {
                    lastHapticOffset = snapped
                    haptics.segmentTick()
                    val delta = snapped.toLong() - uiState.manualOffsetMs
                    if (delta != 0L) onAdjustManualOffset(delta)
                  }
                },
                valueRange = -500f..500f,
                colors =
                  SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                  ),
                modifier = Modifier.fillMaxWidth().testTag("dialog_offset_slider"),
              )

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                val minusInt = remember { MutableInteractionSource() }
                FilledTonalButton(
                  onClick = {
                    haptics.tick()
                    onAdjustManualOffset(-5L)
                  },
                  interactionSource = minusInt,
                  shape = ButtonGroupDefaults.connectedLeadingButtonShapes().shape,
                  modifier =
                    Modifier.weight(1f)
                      .height(48.dp)
                      .expressivePressScale(minusInt)
                      .testTag("dialog_offset_minus"),
                ) {
                  Text("-5ms", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                }

                Surface(
                  color = MaterialTheme.colorScheme.primaryContainer,
                  shape = ButtonGroupDefaults.connectedMiddleButtonShapes().shape,
                  modifier = Modifier.weight(1.15f).height(48.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(
                      text = ClockFormatter.formatSignedMs(uiState.manualOffsetMs),
                      fontFamily = JetBrainsMonoFontFamily,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                  }
                }

                val plusInt = remember { MutableInteractionSource() }
                FilledTonalButton(
                  onClick = {
                    haptics.tick()
                    onAdjustManualOffset(5L)
                  },
                  interactionSource = plusInt,
                  shape = ButtonGroupDefaults.connectedTrailingButtonShapes().shape,
                  modifier =
                    Modifier.weight(1f)
                      .height(48.dp)
                      .expressivePressScale(plusInt)
                      .testTag("dialog_offset_plus"),
                ) {
                  Text("+5ms", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                }
              }
            }
          }

          // 3. Screen Saver Visibility Time (Clock & Controls Auto-Hide Timeout)
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Box(
                    modifier =
                      Modifier.size(38.dp)
                        .clip(MaterialShapes.SoftBurst.toShape())
                        .background(MaterialTheme.colorScheme.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.Default.Bedtime,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onTertiaryContainer,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    FadedEdgeMarqueeText(
                      text = "Screen Saver Visibility Time",
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.SemiBold,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    FadedEdgeMarqueeText(
                      text = "Auto-fade clock & media controls after inactivity",
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = FontWeight.Normal,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                  color = MaterialTheme.colorScheme.tertiaryContainer,
                  shape = CircleShape,
                ) {
                  Text(
                    text = "${uiState.screenSaverVisibilitySeconds}s",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                  )
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                val minusVis = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                  onClick = {
                    haptics.tick()
                    onScreenSaverVisibilitySecondsChange(uiState.screenSaverVisibilitySeconds - 1)
                  },
                  interactionSource = minusVis,
                  enabled = uiState.screenSaverVisibilitySeconds > 2,
                  colors =
                    IconButtonDefaults.filledTonalIconButtonColors(
                      containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                      contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                  modifier =
                    Modifier.size(48.dp)
                      .expressivePressScale(minusVis)
                      .testTag("dialog_screensaver_time_minus"),
                ) {
                  Icon(Icons.Default.Remove, contentDescription = "Decrease screen saver visibility by 1 second")
                }

                Slider(
                  value = uiState.screenSaverVisibilitySeconds.toFloat(),
                  onValueChange = { raw ->
                    val stepped = raw.roundToLong().toInt().coerceIn(2, 30)
                    if (stepped != lastHapticVisibility) {
                      lastHapticVisibility = stepped
                      haptics.segmentTick()
                      onScreenSaverVisibilitySecondsChange(stepped)
                    }
                  },
                  valueRange = 2f..30f,
                  steps = 27,
                  colors =
                    SliderDefaults.colors(
                      thumbColor = MaterialTheme.colorScheme.tertiary,
                      activeTrackColor = MaterialTheme.colorScheme.tertiary,
                      inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
                  modifier = Modifier.weight(1f).testTag("dialog_screensaver_time_slider"),
                )

                val plusVis = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                  onClick = {
                    haptics.tick()
                    onScreenSaverVisibilitySecondsChange(uiState.screenSaverVisibilitySeconds + 1)
                  },
                  interactionSource = plusVis,
                  enabled = uiState.screenSaverVisibilitySeconds < 30,
                  colors =
                    IconButtonDefaults.filledTonalIconButtonColors(
                      containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                      contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                  modifier =
                    Modifier.size(48.dp)
                      .expressivePressScale(plusVis)
                      .testTag("dialog_screensaver_time_plus"),
                ) {
                  Icon(Icons.Default.Add, contentDescription = "Increase screen saver visibility by 1 second")
                }
              }

              FilledTonalButton(
                onClick = {
                  haptics.confirm()
                  onDismiss()
                  onOpenScreenSaver()
                },
                shape = CircleShape,
                colors =
                  ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                  ),
                modifier = Modifier.fillMaxWidth().height(48.dp),
              ) {
                Icon(Icons.Default.Bedtime, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Start Screen Saver Now", fontWeight = FontWeight.SemiBold)
              }
            }
          }

          // 4. NTP Clock Sync, Speaker Status & Room Utilities ("etc.")
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Clock & Speaker Health",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  FadedEdgeMarqueeText(
                    text =
                      "NTP Offset ${ClockFormatter.formatSignedMs(uiState.clockOffsetMs)} · RTT ${uiState.rttMs}ms",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalIconButton(
                  onClick = {
                    haptics.confirm()
                    onTriggerNtpResync()
                  },
                  colors =
                    IconButtonDefaults.filledTonalIconButtonColors(
                      containerColor = MaterialTheme.colorScheme.primaryContainer,
                      contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                  modifier = Modifier.size(48.dp).testTag("dialog_ntp_resync_button"),
                ) {
                  Icon(Icons.Default.Refresh, contentDescription = "Resync NTP clock")
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Surface(
                  color =
                    if (uiState.isAudioUnlocked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    else MaterialTheme.colorScheme.tertiaryContainer,
                  shape = CircleShape,
                  modifier = Modifier.weight(1f),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Icon(
                      imageVector = if (uiState.isAudioUnlocked) Icons.Default.LockOpen else Icons.Default.Lock,
                      contentDescription = null,
                      tint =
                        if (uiState.isAudioUnlocked) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onTertiaryContainer,
                      modifier = Modifier.size(16.dp),
                    )
                    FadedEdgeMarqueeText(
                      text = if (uiState.isAudioUnlocked) "Audio Ready" else "Audio Locked",
                      style = MaterialTheme.typography.labelMedium,
                      color =
                        if (uiState.isAudioUnlocked) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                  }
                }

                Surface(
                  color = MaterialTheme.colorScheme.surfaceContainerHigh,
                  shape = CircleShape,
                  modifier = Modifier.weight(1f),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Default.ScreenLockPortrait,
                      contentDescription = null,
                      tint =
                        if (uiState.isWakeLockActive) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(16.dp),
                    )
                    FadedEdgeMarqueeText(
                      text = if (uiState.isWakeLockActive) "Wake Lock On" else "Wake Lock Off",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                  }
                }
              }

              if (!uiState.isAudioUnlocked) {
                Button(
                  onClick = {
                    haptics.confirm()
                    onUnlockSpeakers()
                  },
                  shape = CircleShape,
                  modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                  Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text("Unlock Speakers Now", fontWeight = FontWeight.Bold)
                }
              }

              // Continuous YouTube Autoplay preference
              Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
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
                      style = MaterialTheme.typography.titleSmall,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    FadedEdgeMarqueeText(
                      text =
                        if (isHost) "Continue with your YT suggestions after queue ends"
                        else "Follows Room Creator's suggestions after queue ends",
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
                      modifier = Modifier.testTag("dialog_autoplay_switch"),
                    )
                  } else {
                    Surface(
                      color =
                        if (autoplayEnabled) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHighest,
                      shape = CircleShape,
                    ) {
                      Text(
                        text = if (autoplayEnabled) "On" else "Off",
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

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                FilledTonalButton(
                  onClick = {
                    haptics.tap()
                    onDismiss()
                    onShowQr()
                  },
                  shape = CircleShape,
                  modifier = Modifier.weight(1f).height(48.dp),
                ) {
                  Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Room QR")
                }

                FilledTonalButton(
                  onClick = {
                    haptics.tap()
                    onDismiss()
                    onLeaveRoom()
                  },
                  shape = CircleShape,
                  colors =
                    ButtonDefaults.filledTonalButtonColors(
                      containerColor = MaterialTheme.colorScheme.errorContainer,
                      contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                  modifier = Modifier.weight(1f).height(48.dp),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  Text("Leave Room")
                }
              }
            }
          }

          // 5. Updates (GitHub Releases Checker & APK Download)
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth().testTag("updates_section"),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Box(
                    modifier =
                      Modifier.size(38.dp)
                        .clip(MaterialShapes.Sunny.toShape())
                        .background(
                          if (uiState.availableUpdate != null) MaterialTheme.colorScheme.primaryContainer
                          else MaterialTheme.colorScheme.secondaryContainer
                        ),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.Default.SystemUpdate,
                      contentDescription = null,
                      tint =
                        if (uiState.availableUpdate != null) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSecondaryContainer,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    FadedEdgeMarqueeText(
                      text = "Updates",
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.SemiBold,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    FadedEdgeMarqueeText(
                      text =
                        uiState.updateStatusText
                          ?: "Current version v${uiState.currentAppVersion} · Checks GitHub",
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = FontWeight.Normal,
                      color =
                        if (uiState.availableUpdate != null) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                  color = MaterialTheme.colorScheme.surfaceContainerHigh,
                  shape = CircleShape,
                ) {
                  Text(
                    text = "v${uiState.currentAppVersion}",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                  )
                }
              }

              uiState.availableUpdate?.let { update ->
                Surface(
                  color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                  shape = MaterialTheme.shapes.medium,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text(
                      text = "${update.releaseTitle} (v${update.latestVersion})",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    if (update.releaseNotes.isNotBlank()) {
                      Text(
                        text = update.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.86f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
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
                          shareStatusMessage = "Download link copied to clipboard"
                        }
                      },
                      shape = CircleShape,
                      modifier =
                        Modifier.fillMaxWidth()
                          .height(48.dp)
                          .testTag("download_update_button"),
                    ) {
                      Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(Modifier.width(8.dp))
                      Text(
                        text =
                          if (update.apkDownloadUrl != null) "Download v${update.latestVersion} APK"
                          else "Open v${update.latestVersion} Release",
                        fontWeight = FontWeight.Bold,
                      )
                    }
                  }
                }
              }

              FilledTonalButton(
                onClick = {
                  haptics.tap()
                  onCheckForUpdates()
                },
                enabled = !uiState.isCheckingForUpdates,
                shape = CircleShape,
                modifier =
                  Modifier.fillMaxWidth()
                    .height(48.dp)
                    .testTag("check_updates_button"),
              ) {
                if (uiState.isCheckingForUpdates) {
                  LoadingIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                  Spacer(Modifier.width(8.dp))
                  Text("Checking GitHub...", fontWeight = FontWeight.SemiBold)
                } else {
                  Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(8.dp))
                  Text("Check for Updates", fontWeight = FontWeight.SemiBold)
                }
              }

              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                FilledTonalButton(
                  onClick = {
                    haptics.tap()
                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                  },
                  shape = CircleShape,
                  colors =
                    ButtonDefaults.filledTonalButtonColors(
                      containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                      contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    ),
                  modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(8.dp))
                  Text("Enable Update Notifications", fontWeight = FontWeight.SemiBold)
                }
              }
            }
          }

          // 6. Share App (GitHub Repo & APK Download Link)
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth().testTag("share_app_section"),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Box(
                  modifier =
                    Modifier.size(38.dp)
                      .clip(MaterialShapes.Pill.toShape())
                      .background(MaterialTheme.colorScheme.primaryContainer),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp),
                  )
                }
                Column(modifier = Modifier.weight(1f)) {
                  FadedEdgeMarqueeText(
                    text = "Share App",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  FadedEdgeMarqueeText(
                    text = "Send the GitHub repo & APK download link to friends",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
              ) {
                FadedEdgeMarqueeText(
                  text = SYNCWAVE_GITHUB_REPO_URL,
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                  fontWeight = FontWeight.Normal,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
              }

              val shareInteraction = remember { MutableInteractionSource() }
              Button(
                onClick = {
                  haptics.confirm()
                  val launched =
                    runCatching {
                      val sendIntent =
                        Intent(Intent.ACTION_SEND).apply {
                          type = "text/plain"
                          putExtra(Intent.EXTRA_SUBJECT, "SyncWave")
                          putExtra(Intent.EXTRA_TEXT, SYNCWAVE_SHARE_TEXT)
                        }
                      val chooser =
                        Intent.createChooser(sendIntent, "Share SyncWave").apply {
                          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                      context.startActivity(chooser)
                    }.isSuccess
                  if (!launched) {
                    clipboard.setText(AnnotatedString(SYNCWAVE_GITHUB_REPO_URL))
                    shareStatusMessage = "GitHub link copied to clipboard"
                  }
                },
                interactionSource = shareInteraction,
                shape = CircleShape,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                  ),
                modifier =
                  Modifier.fillMaxWidth()
                    .height(48.dp)
                    .expressivePressScale(shareInteraction)
                    .testTag("share_app_button"),
              ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Share App", fontWeight = FontWeight.Bold)
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                val copyInteraction = remember { MutableInteractionSource() }
                FilledTonalButton(
                  onClick = {
                    haptics.tap()
                    clipboard.setText(AnnotatedString(SYNCWAVE_GITHUB_REPO_URL))
                    shareStatusMessage = "GitHub link copied to clipboard"
                  },
                  interactionSource = copyInteraction,
                  shape = CircleShape,
                  modifier =
                    Modifier.weight(1f)
                      .height(48.dp)
                      .expressivePressScale(copyInteraction)
                      .testTag("copy_app_link_button"),
                ) {
                  Icon(
                    imageVector =
                      if (shareStatusMessage != null) Icons.Default.Check else Icons.Default.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  FadedEdgeMarqueeText(
                    text = if (shareStatusMessage != null) "Copied" else "Copy Link",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = LocalContentColor.current,
                  )
                }

                val openRepoInteraction = remember { MutableInteractionSource() }
                FilledTonalButton(
                  onClick = {
                    haptics.tap()
                    val opened =
                      runCatching {
                        val browserIntent =
                          Intent(Intent.ACTION_VIEW, Uri.parse(SYNCWAVE_GITHUB_REPO_URL)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                          }
                        context.startActivity(browserIntent)
                      }.isSuccess
                    if (!opened) {
                      clipboard.setText(AnnotatedString(SYNCWAVE_GITHUB_REPO_URL))
                      shareStatusMessage = "GitHub link copied to clipboard"
                    }
                  },
                  interactionSource = openRepoInteraction,
                  shape = CircleShape,
                  colors =
                    ButtonDefaults.filledTonalButtonColors(
                      containerColor = MaterialTheme.colorScheme.secondaryContainer,
                      contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                  modifier =
                    Modifier.weight(1.25f)
                      .height(48.dp)
                      .expressivePressScale(openRepoInteraction)
                      .testTag("open_github_repo_button"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  FadedEdgeMarqueeText(
                    text = "Open GitHub Repo",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = LocalContentColor.current,
                  )
                }
              }

              AnimatedVisibility(
                visible = shareStatusMessage != null,
                enter = fadeIn(),
                exit = fadeOut(),
              ) {
                shareStatusMessage?.let { status ->
                  Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().testTag("share_app_status_banner"),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp),
                      )
                      Text(
                        text = status,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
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
  }
}
