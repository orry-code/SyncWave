package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.sync.YouTubeUrlParser
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.Executors
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun QrScannerDialog(
  onQrScanned: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val haptics = rememberSyncHaptics()

  var hasPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    )
  }
  var permissionRequested by remember { mutableStateOf(false) }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasPermission = granted
      permissionRequested = true
      if (granted) haptics.confirm() else haptics.reject()
    }

  LaunchedEffect(Unit) {
    if (!hasPermission && !permissionRequested) {
      permissionRequested = true
      permissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties =
      DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
      ),
  ) {
    Box(
      modifier = Modifier.fillMaxSize().background(Color.Black),
    ) {
      if (hasPermission) {
        QrCameraPreviewStage(
          onDetectedValidInvite = { scanned ->
            haptics.confirm()
            onQrScanned(scanned)
          },
          onDismiss = {
            haptics.tap()
            onDismiss()
          },
        )
      } else {
        // Clean Material 3 Expressive permission rationale view
        MonochromaticLiveBackground(activityLevel = 0.4f) {
          Box(
            modifier =
              Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
          ) {
            Card(
              colors =
                CardDefaults.cardColors(
                  containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
              shape = MaterialTheme.shapes.extraLarge,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
              ) {
                Box(
                  modifier =
                    Modifier.size(64.dp)
                      .clip(MaterialShapes.Cookie9Sided.toShape())
                      .background(MaterialTheme.colorScheme.primaryContainer),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Default.QrCodeScanner,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(30.dp),
                  )
                }
                Text(
                  text = "Camera Access Needed",
                  style = MaterialTheme.typography.headlineSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                  textAlign = TextAlign.Center,
                )
                Text(
                  text = "Grant camera permission to scan the Host phone's SyncWave room QR code.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                )
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  FilledTonalButton(
                    onClick = {
                      haptics.tap()
                      onDismiss()
                    },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f).height(50.dp),
                  ) {
                    Text("Cancel")
                  }
                  Button(
                    onClick = {
                      haptics.tap()
                      permissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    shape = CircleShape,
                    colors =
                      ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                      ),
                    modifier = Modifier.weight(1.3f).height(50.dp),
                  ) {
                    Text("Allow Camera", fontWeight = FontWeight.Bold)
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QrCameraPreviewStage(
  onDetectedValidInvite: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val haptics = rememberSyncHaptics()

  var torchEnabled by remember { mutableStateOf(false) }
  var boundCamera by remember { mutableStateOf<Camera?>(null) }
  var lockedText by remember { mutableStateOf<String?>(null) }

  val executor = remember { Executors.newSingleThreadExecutor() }
  val previewView = remember {
    PreviewView(context).apply {
      scaleType = PreviewView.ScaleType.FILL_CENTER
      implementationMode = PreviewView.ImplementationMode.COMPATIBLE
    }
  }

  LaunchedEffect(lockedText) {
    val result = lockedText ?: return@LaunchedEffect
    delay(220L)
    onDetectedValidInvite(result)
  }

  DisposableEffect(lifecycleOwner) {
    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
    val mainExecutor = ContextCompat.getMainExecutor(context)
    var providerRef: ProcessCameraProvider? = null

    cameraProviderFuture.addListener(
      {
        val cameraProvider = cameraProviderFuture.get()
        providerRef = cameraProvider

        val preview =
          Preview.Builder().build().also {
            it.surfaceProvider = previewView.surfaceProvider
          }

        @Suppress("DEPRECATION")
        val analysis =
          ImageAnalysis.Builder()
            .setTargetResolution(Size(1280, 720))
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
            .build()

        val qrDecoder = QrFrameDecoder()
        analysis.setAnalyzer(executor) { imageProxy ->
          try {
            if (lockedText == null) {
              val decoded = qrDecoder.decode(imageProxy)
              if (!decoded.isNullOrBlank()) {
                val parsed = YouTubeUrlParser.parseInviteInput(decoded)
                if (parsed.hostIp != null || parsed.roomCode != null) {
                  lockedText = decoded
                }
              }
            }
          } finally {
            imageProxy.close()
          }
        }

        runCatching {
          cameraProvider.unbindAll()
          boundCamera =
            cameraProvider.bindToLifecycle(
              lifecycleOwner,
              CameraSelector.DEFAULT_BACK_CAMERA,
              preview,
              analysis,
            )
        }
      },
      mainExecutor,
    )

    onDispose {
      runCatching { providerRef?.unbindAll() }
      executor.shutdown()
    }
  }

  val infinite = rememberInfiniteTransition(label = "qr_scan_beam")
  val beamProgress by
    infinite.animateFloat(
      initialValue = 0.08f,
      targetValue = 0.92f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "scan_beam_y",
    )

  val reticleColor =
    if (lockedText != null) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.92f)
  val beamColor = MaterialTheme.colorScheme.primary

  Box(modifier = Modifier.fillMaxSize()) {
    AndroidView(
      factory = { previewView },
      modifier = Modifier.fillMaxSize(),
    )

    // Dimmed surrounding scrim + M3 Expressive viewfinder reticle
    Canvas(
      modifier =
        Modifier.fillMaxSize().graphicsLayer {
          compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
      val boxSize = (size.minDimension * 0.66f).coerceAtMost(300.dp.toPx())
      val left = (size.width - boxSize) / 2f
      val top = (size.height - boxSize) / 2f
      val right = left + boxSize
      val bottom = top + boxSize
      val r = 28.dp.toPx()

      // Soft translucent framing bands outside viewfinder
      drawRect(Color.Black.copy(alpha = 0.45f))
      drawRoundRect(
        color = Color.Transparent,
        topLeft = Offset(left, top),
        size = androidx.compose.ui.geometry.Size(boxSize, boxSize),
        cornerRadius = CornerRadius(r, r),
        blendMode = androidx.compose.ui.graphics.BlendMode.Clear,
      )

      // Corner brackets
      val stroke = 4.dp.toPx()
      val arm = 36.dp.toPx()
      val bracketPath =
        Path().apply {
          // Top-left
          moveTo(left, top + arm)
          lineTo(left, top + r)
          quadraticTo(left, top, left + r, top)
          lineTo(left + arm, top)
          // Top-right
          moveTo(right - arm, top)
          lineTo(right - r, top)
          quadraticTo(right, top, right, top + r)
          lineTo(right, top + arm)
          // Bottom-right
          moveTo(right, bottom - arm)
          lineTo(right, bottom - r)
          quadraticTo(right, bottom, right - r, bottom)
          lineTo(right - arm, bottom)
          // Bottom-left
          moveTo(left + arm, bottom)
          lineTo(left + r, bottom)
          quadraticTo(left, bottom, left, bottom - r)
          lineTo(left, bottom - arm)
        }
      drawPath(
        path = bracketPath,
        color = reticleColor,
        style = Stroke(width = stroke, cap = StrokeCap.Round),
      )

      if (lockedText == null) {
        val beamY = top + boxSize * beamProgress
        drawLine(
          brush =
            Brush.horizontalGradient(
              colors = listOf(Color.Transparent, beamColor, Color.Transparent),
              startX = left + 16.dp.toPx(),
              endX = right - 16.dp.toPx(),
            ),
          start = Offset(left + 16.dp.toPx(), beamY),
          end = Offset(right - 16.dp.toPx(), beamY),
          strokeWidth = 3.dp.toPx(),
          cap = StrokeCap.Round,
        )
      }
    }

    // Lock confirmation pill
    AnimatedVisibility(
      visible = lockedText != null,
      enter = fadeIn() + scaleIn(initialScale = 0.7f),
      modifier = Modifier.align(Alignment.Center),
    ) {
      Box(
        modifier =
          Modifier.size(72.dp)
            .clip(MaterialShapes.Cookie9Sided.toShape())
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Default.Check,
          contentDescription = "QR code scanned",
          tint = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.size(36.dp),
        )
      }
    }

    // Top controls safely padded below status bar & cutouts
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .align(Alignment.TopCenter)
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FilledTonalIconButton(
        onClick = onDismiss,
        colors =
          IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = Color.Black.copy(alpha = 0.52f),
            contentColor = Color.White,
          ),
        modifier = Modifier.size(48.dp).testTag("qr_scanner_close_button"),
      ) {
        Icon(Icons.Default.Close, contentDescription = "Close scanner")
      }

      Surface(
        color = Color.Black.copy(alpha = 0.52f),
        shape = CircleShape,
      ) {
        Text(
          text = "Scan Room QR",
          style = MaterialTheme.typography.titleMedium,
          color = Color.White,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
      }

      FilledTonalIconButton(
        onClick = {
          haptics.toggle(!torchEnabled)
          val next = !torchEnabled
          torchEnabled = next
          boundCamera?.cameraControl?.enableTorch(next)
        },
        colors =
          IconButtonDefaults.filledTonalIconButtonColors(
            containerColor =
              if (torchEnabled) MaterialTheme.colorScheme.primary
              else Color.Black.copy(alpha = 0.52f),
            contentColor =
              if (torchEnabled) MaterialTheme.colorScheme.onPrimary else Color.White,
          ),
        modifier = Modifier.size(48.dp).testTag("qr_scanner_torch_button"),
      ) {
        Icon(
          imageVector =
            if (torchEnabled) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
          contentDescription = if (torchEnabled) "Turn off flashlight" else "Turn on flashlight",
        )
      }
    }

    // Bottom hint pill safely above navigation bar
    Surface(
      color = Color.Black.copy(alpha = 0.6f),
      shape = CircleShape,
      modifier =
        Modifier.align(Alignment.BottomCenter)
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(bottom = 28.dp, start = 24.dp, end = 24.dp),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Default.QrCodeScanner,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
          text = "Point at the Host phone's SyncWave QR code",
          style = MaterialTheme.typography.bodyMedium,
          color = Color.White,
        )
      }
    }
  }
}

private class QrFrameDecoder {
  private val hints =
    mapOf(
      DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
      DecodeHintType.TRY_HARDER to true,
      DecodeHintType.ALSO_INVERTED to true,
    )
  private val reader = QRCodeReader()

  fun decode(imageProxy: ImageProxy): String? {
    val plane = imageProxy.planes.firstOrNull() ?: return null
    val width = imageProxy.width
    val height = imageProxy.height
    if (width <= 0 || height <= 0) return null

    val rowStride = plane.rowStride
    val buffer = plane.buffer
    val yData = ByteArray(width * height)
    if (rowStride == width) {
      buffer.rewind()
      buffer.get(yData, 0, minOf(yData.size, buffer.remaining()))
    } else {
      val rowBuffer = ByteArray(rowStride)
      buffer.rewind()
      for (row in 0 until height) {
        val toRead = minOf(rowStride, buffer.remaining())
        if (toRead <= 0) break
        buffer.get(rowBuffer, 0, toRead)
        System.arraycopy(rowBuffer, 0, yData, row * width, minOf(width, toRead))
      }
    }

    val source = PlanarYUVLuminanceSource(yData, width, height, 0, 0, width, height, false)
    val bitmap = BinaryBitmap(HybridBinarizer(source))
    return runCatching {
      reader.decode(bitmap, hints).text
    }.getOrNull().also {
      reader.reset()
    }
  }
}
