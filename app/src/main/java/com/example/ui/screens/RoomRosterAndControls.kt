package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sync.DeviceReadiness
import com.example.sync.DeviceRole
import com.example.sync.RoomMember
import com.example.ui.components.ClockFormatter
import com.example.ui.components.FadedEdgeMarqueeText
import com.example.ui.components.expressivePressScale
import com.example.ui.components.rememberSyncHaptics
import com.example.ui.components.segmentedListItemShape
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.round

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RoomRosterAndControls(
  members: List<RoomMember>,
  isHost: Boolean,
  delaySeconds: Double,
  manualOffsetMs: Long,
  localClockOffsetMs: Long,
  localRttMs: Long,
  onDelayChange: (Double) -> Unit,
  onAdjustManualOffset: (Long) -> Unit,
  onResetManualOffset: () -> Unit,
  onTriggerNtpResync: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptics = rememberSyncHaptics()
  var lastHapticDelay by remember { mutableDoubleStateOf(delaySeconds) }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Connected Devices Readiness Roster (Segmented M3 Expressive List)
    Card(
      colors =
        CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.86f)
        ),
      shape = MaterialTheme.shapes.large,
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
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Connected Devices (${members.size})",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            FadedEdgeMarqueeText(
              text =
                "Offset ${ClockFormatter.formatSignedMs(localClockOffsetMs)} · RTT ${localRttMs}ms",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
              fontWeight = FontWeight.Normal,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          val resyncInteraction = remember { MutableInteractionSource() }
          FilledTonalIconButton(
            onClick = {
              haptics.confirm()
              onTriggerNtpResync()
            },
            interactionSource = resyncInteraction,
            colors =
              IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
              ),
            modifier =
              Modifier.size(48.dp)
                .expressivePressScale(resyncInteraction)
                .testTag("resync_clock_button"),
          ) {
            Icon(
              imageVector = Icons.Default.Refresh,
              contentDescription = "Run 5-ping NTP clock resync",
            )
          }
        }

        if (members.isEmpty()) {
          Text(
            text = "Connecting to room clock...",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            members.forEachIndexed { index, member ->
              RosterMemberRow(
                index = index,
                totalCount = members.size,
                member = member,
              )
            }
          }
        }
      }
    }

    // Lead-Time Delay Control (1.0s - 15.0s, 0.5s increments)
    Card(
      colors =
        CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.86f)
        ),
      shape = MaterialTheme.shapes.large,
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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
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
            Column {
              Text(
                text = "Schedule Lead Time",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text =
                  if (isHost) "Host buffer window (1s – 15s)"
                  else "Synced from Host room lead time",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = CircleShape,
          ) {
            Text(
              text = String.format("%.1fs", delaySeconds),
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            )
          }
        }

        if (isHost) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            val minusInteraction = remember { MutableInteractionSource() }
            FilledTonalIconButton(
              onClick = {
                haptics.tick()
                onDelayChange((delaySeconds - 0.5).coerceAtLeast(1.0))
              },
              interactionSource = minusInteraction,
              enabled = delaySeconds > 1.0,
              colors =
                IconButtonDefaults.filledTonalIconButtonColors(
                  containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                  contentColor = MaterialTheme.colorScheme.onSurface,
                ),
              modifier =
                Modifier.size(48.dp)
                  .expressivePressScale(minusInteraction)
                  .testTag("delay_minus_button"),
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
              modifier = Modifier.weight(1f).testTag("delay_slider"),
            )

            val plusInteraction = remember { MutableInteractionSource() }
            FilledTonalIconButton(
              onClick = {
                haptics.tick()
                onDelayChange((delaySeconds + 0.5).coerceAtMost(15.0))
              },
              interactionSource = plusInteraction,
              enabled = delaySeconds < 15.0,
              colors =
                IconButtonDefaults.filledTonalIconButtonColors(
                  containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                  contentColor = MaterialTheme.colorScheme.onSurface,
                ),
              modifier =
                Modifier.size(48.dp)
                  .expressivePressScale(plusInteraction)
                  .testTag("delay_plus_button"),
            ) {
              Icon(Icons.Default.Add, contentDescription = "Increase delay by 0.5 seconds")
            }
          }
        }
      }
    }

    // Per-Phone Acoustic Fine-Tune (±5ms Connected Expressive Group)
    Card(
      colors =
        CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.86f)
        ),
      shape = MaterialTheme.shapes.large,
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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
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
            Column {
              Text(
                text = "Acoustic Fine-Tune",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Dial out Bluetooth / speaker latency",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          if (manualOffsetMs != 0L) {
            TextButton(
              onClick = {
                haptics.tap()
                onResetManualOffset()
              },
              modifier = Modifier.testTag("nudge_reset_button"),
            ) {
              Text("Reset")
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val nudgeMinusInt = remember { MutableInteractionSource() }
          FilledTonalButton(
            onClick = {
              haptics.tick()
              onAdjustManualOffset(-5L)
            },
            interactionSource = nudgeMinusInt,
            shape = ButtonGroupDefaults.connectedLeadingButtonShapes().shape,
            modifier =
              Modifier.weight(1f)
                .height(52.dp)
                .expressivePressScale(nudgeMinusInt)
                .testTag("nudge_minus_button"),
          ) {
            Text(
              text = "-5ms",
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.Bold,
            )
          }

          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = ButtonGroupDefaults.connectedMiddleButtonShapes().shape,
            modifier = Modifier.weight(1.15f).height(52.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = ClockFormatter.formatSignedMs(manualOffsetMs),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }

          val nudgePlusInt = remember { MutableInteractionSource() }
          FilledTonalButton(
            onClick = {
              haptics.tick()
              onAdjustManualOffset(5L)
            },
            interactionSource = nudgePlusInt,
            shape = ButtonGroupDefaults.connectedTrailingButtonShapes().shape,
            modifier =
              Modifier.weight(1f)
                .height(52.dp)
                .expressivePressScale(nudgePlusInt)
                .testTag("nudge_plus_button"),
          ) {
            Text(
              text = "+5ms",
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RosterMemberRow(
  index: Int,
  totalCount: Int,
  member: RoomMember,
) {
  val (statusLabel, statusColor, statusBg) =
    when (member.readiness) {
      DeviceReadiness.READY ->
        Triple(
          "Ready",
          MaterialTheme.colorScheme.onPrimaryContainer,
          MaterialTheme.colorScheme.primaryContainer,
        )
      DeviceReadiness.BUFFERING ->
        Triple(
          "Buffering",
          MaterialTheme.colorScheme.onTertiaryContainer,
          MaterialTheme.colorScheme.tertiaryContainer,
        )
      DeviceReadiness.LOCKED ->
        Triple(
          "Locked",
          MaterialTheme.colorScheme.onTertiaryContainer,
          MaterialTheme.colorScheme.tertiaryContainer,
        )
      DeviceReadiness.ERROR ->
        Triple(
          "Error",
          MaterialTheme.colorScheme.onErrorContainer,
          MaterialTheme.colorScheme.errorContainer,
        )
    }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f),
    shape = segmentedListItemShape(index, totalCount),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.weight(1f),
      ) {
        Box(
          modifier =
            Modifier.size(14.dp)
              .clip(MaterialShapes.Clover4Leaf.toShape())
              .background(statusBg),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier = Modifier.size(6.dp).clip(CircleShape).background(statusColor)
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            FadedEdgeMarqueeText(
              text = member.displayName,
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f, fill = false),
            )
            Surface(
              color =
                if (member.role == DeviceRole.HOST) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.secondaryContainer,
              shape = CircleShape,
            ) {
              Text(
                text = member.role.name,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color =
                  if (member.role == DeviceRole.HOST) MaterialTheme.colorScheme.onPrimaryContainer
                  else MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              )
            }
          }
          FadedEdgeMarqueeText(
            text =
              "Offset ${ClockFormatter.formatSignedMs(member.clockOffsetMs)} · RTT ${member.rttMs}ms",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(Modifier.width(8.dp))

      Surface(
        color = statusBg,
        shape = CircleShape,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Default.GraphicEq,
            contentDescription = null,
            tint = statusColor,
            modifier = Modifier.size(12.dp),
          )
          Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelMedium,
            color = statusColor,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}
