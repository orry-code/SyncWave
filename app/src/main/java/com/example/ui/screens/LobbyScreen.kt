package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sync.DiscoveredRoom
import com.example.ui.components.FadedEdgeMarqueeText
import com.example.ui.components.MonochromaticLiveBackground
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.UpdateAvailableBanner
import com.example.ui.components.expressivePressScale
import com.example.ui.components.rememberSyncHaptics
import com.example.ui.components.segmentedListItemShape
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.SyncWaveUiState

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LobbyScreen(
  uiState: SyncWaveUiState,
  onDisplayNameChange: (String) -> Unit,
  onCreateRoom: () -> Unit,
  onJoinWithInput: (String) -> Unit,
  onJoinDiscovered: (DiscoveredRoom) -> Unit,
  onDismissError: () -> Unit,
  onDismissUpdateBanner: () -> Unit,
) {
  var joinInput by rememberSaveable { mutableStateOf("") }
  var showQrScanner by rememberSaveable { mutableStateOf(false) }
  val clipboard = LocalClipboardManager.current
  val haptics = rememberSyncHaptics()

  LaunchedEffect(uiState.errorMessage) {
    if (uiState.errorMessage != null) {
      haptics.reject()
    }
  }

  val rotationTransition = rememberInfiniteTransition(label = "badge_spin")
  val badgeRotation by
    rotationTransition.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 22000, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "cookie_rotation",
    )

  MonochromaticLiveBackground(activityLevel = 0.28f) {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .widthIn(max = 600.dp)
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 20.dp, vertical = 20.dp),
          verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
          // Clean, minimal Material 3 Expressive typographic header
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = "SyncWave",
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Multi-speaker YouTube Music sync",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Spacer(Modifier.width(12.dp))
            Box(
              modifier =
                Modifier.size(56.dp)
                  .rotate(badgeRotation)
                  .clip(MaterialShapes.Cookie9Sided.toShape())
                  .background(MaterialTheme.colorScheme.primaryContainer),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.GraphicEq,
                contentDescription = "SyncWave audio emblem",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(26.dp).rotate(-badgeRotation),
              )
            }
          }

          AnimatedVisibility(
            visible = uiState.errorMessage != null,
            enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) + expandVertically(),
            exit = fadeOut(tween(180, easing = FastOutSlowInEasing)) + shrinkVertically(),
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
                  text = "$err  (Tap to dismiss)",
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  style = MaterialTheme.typography.bodyMedium,
                  modifier = Modifier.padding(16.dp),
                )
              }
            }
          }

          val activeUpdate =
            uiState.availableUpdate?.takeIf { it.latestVersion != uiState.dismissedUpdateVersion }
          AnimatedVisibility(
            visible = activeUpdate != null,
            enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) + expandVertically(),
            exit = fadeOut(tween(180, easing = FastOutSlowInEasing)) + shrinkVertically(),
          ) {
            activeUpdate?.let { update ->
              UpdateAvailableBanner(
                update = update,
                onDismiss = onDismissUpdateBanner,
              )
            }
          }

          // Clean Speaker Name Input
          OutlinedTextField(
            value = uiState.displayName,
            onValueChange = onDisplayNameChange,
            singleLine = true,
            label = { Text("Speaker name") },
            leadingIcon = {
              Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
            },
            placeholder = { Text("e.g. Living Room Phone") },
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.78f),
              ),
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().testTag("display_name_input"),
          )

          // Parent Phone (Host) Card
          val createInteraction = remember { MutableInteractionSource() }
          Card(
            colors =
              CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
              ),
            shape = MaterialTheme.shapes.extraLarge,
          ) {
            Column(
              modifier = Modifier.padding(22.dp),
              verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                Box(
                  modifier =
                    Modifier.size(48.dp)
                      .clip(MaterialShapes.SoftBurst.toShape())
                      .background(MaterialTheme.colorScheme.primary),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Default.Podcasts,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp),
                  )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = "Host a Room",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                  Text(
                    text = "Master NTP clock & playback queue",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                  )
                }
              }

              Button(
                onClick = {
                  haptics.confirm()
                  onCreateRoom()
                },
                interactionSource = createInteraction,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                  ),
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .height(56.dp)
                    .expressivePressScale(createInteraction)
                    .testTag("create_room_button"),
              ) {
                Text(
                  text = "Create Listening Room",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(10.dp))
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                  contentDescription = null,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }

          // Buddy Phone (Guest) Card with direct QR Scan + Code/Link + Nearby Wi-Fi
          val scanInteraction = remember { MutableInteractionSource() }
          val joinInteraction = remember { MutableInteractionSource() }
          Card(
            colors =
              CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.86f)
              ),
            shape = MaterialTheme.shapes.extraLarge,
          ) {
            Column(
              modifier = Modifier.padding(22.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                Box(
                  modifier =
                    Modifier.size(48.dp)
                      .clip(MaterialShapes.Clover4Leaf.toShape())
                      .background(MaterialTheme.colorScheme.secondaryContainer),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Default.GroupAdd,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(22.dp),
                  )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = "Join a Room",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = "Scan Host QR code or enter room code",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              // Direct In-App QR Scanner CTA
              FilledTonalButton(
                onClick = {
                  haptics.tap()
                  showQrScanner = true
                },
                interactionSource = scanInteraction,
                shape = CircleShape,
                colors =
                  ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                  ),
                modifier =
                  Modifier.fillMaxWidth()
                    .height(54.dp)
                    .expressivePressScale(scanInteraction)
                    .testTag("scan_qr_button"),
              ) {
                Icon(
                  imageVector = Icons.Default.QrCodeScanner,
                  contentDescription = null,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                  text = "Scan Room QR Code",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
              }

              OutlinedTextField(
                value = joinInput,
                onValueChange = { joinInput = it },
                singleLine = true,
                placeholder = { Text("Room code (e.g. 7K4M) or link") },
                trailingIcon = {
                  IconButton(
                    onClick = {
                      haptics.tap()
                      val clip = clipboard.getText()?.text
                      if (!clip.isNullOrBlank()) joinInput = clip
                    },
                    modifier = Modifier.testTag("paste_invite_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Default.ContentPaste,
                      contentDescription = "Paste invite link",
                      tint = MaterialTheme.colorScheme.primary,
                    )
                  }
                },
                colors =
                  OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.62f),
                  ),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().testTag("join_code_input"),
              )

              FilledTonalButton(
                onClick = {
                  haptics.confirm()
                  onJoinWithInput(joinInput)
                },
                interactionSource = joinInteraction,
                enabled = joinInput.isNotBlank(),
                shape = CircleShape,
                colors =
                  ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                  ),
                modifier =
                  Modifier.fillMaxWidth()
                    .height(52.dp)
                    .expressivePressScale(joinInteraction)
                    .testTag("join_room_button"),
              ) {
                Text(
                  text = "Join with Code",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
              }

              AnimatedVisibility(
                visible = uiState.discoveredRooms.isNotEmpty(),
                enter = fadeIn(tween(260, easing = FastOutSlowInEasing)) + expandVertically(),
                exit = fadeOut(tween(180, easing = FastOutSlowInEasing)) + shrinkVertically(),
              ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Spacer(Modifier.height(2.dp))
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Default.Wifi,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(16.dp),
                    )
                    Text(
                      text = "Nearby on Wi-Fi",
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }

                  Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    uiState.discoveredRooms.forEachIndexed { index, room ->
                      Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                        shape = segmentedListItemShape(index, uiState.discoveredRooms.size),
                        modifier =
                          Modifier.fillMaxWidth()
                            .clickable {
                              haptics.confirm()
                              onJoinDiscovered(room)
                            }
                            .testTag("discovered_room_${room.roomCode}"),
                      ) {
                        Row(
                          modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                          Column(modifier = Modifier.weight(1f)) {
                            FadedEdgeMarqueeText(
                              text = room.hostName,
                              style = MaterialTheme.typography.titleMedium,
                              fontWeight = FontWeight.SemiBold,
                              color = MaterialTheme.colorScheme.onSurface,
                            )
                            FadedEdgeMarqueeText(
                              text = "${room.hostIp}:${room.wsPort}",
                              style = MaterialTheme.typography.labelSmall,
                              fontWeight = FontWeight.Normal,
                              color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                          }
                          Spacer(Modifier.width(10.dp))
                          Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape,
                          ) {
                            Text(
                              text = room.roomCode,
                              fontFamily = JetBrainsMonoFontFamily,
                              fontWeight = FontWeight.Bold,
                              color = MaterialTheme.colorScheme.onPrimaryContainer,
                              modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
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
    }
  }

  if (showQrScanner) {
    QrScannerDialog(
      onQrScanned = { scanned ->
        showQrScanner = false
        onJoinWithInput(scanned)
      },
      onDismiss = { showQrScanner = false },
    )
  }
}
