package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Size
import coil.transform.Transformation
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Strips solid near-black horizontal letterbox and vertical pillarbox bars (e.g. baked into
 * YouTube's 4:3 hqdefault.jpg thumbnails) while preserving genuinely dark album artwork.
 */
object LetterboxTrimTransformation : Transformation {
  override val cacheKey: String = "syncwave_letterbox_trim_v1"

  override suspend fun transform(input: Bitmap, size: Size): Bitmap {
    return trimLetterboxBars(input)
  }
}

fun trimLetterboxBars(source: Bitmap): Bitmap {
  if (source.isRecycled || source.width < 24 || source.height < 24) return source
  return runCatching {
    val safeBmp =
      if (source.config == Bitmap.Config.HARDWARE || source.config == null) {
        source.copy(Bitmap.Config.ARGB_8888, false)
      } else {
        source
      }
    val w = safeBmp.width
    val h = safeBmp.height
    val pixels = IntArray(w * h)
    safeBmp.getPixels(pixels, 0, w, 0, 0, w, h)

    fun isDarkBorderPixel(px: Int): Boolean {
      val r = (px shr 16) and 0xFF
      val g = (px shr 8) and 0xFF
      val b = px and 0xFF
      val maxC = max(r, max(g, b))
      val minC = min(r, min(g, b))
      return maxC <= 24 && (maxC - minC) <= 18
    }

    fun isRowBlack(y: Int): Boolean {
      val offset = y * w
      val step = (w / 32).coerceAtLeast(1)
      var total = 0
      var dark = 0
      var x = 0
      while (x < w) {
        total++
        if (isDarkBorderPixel(pixels[offset + x])) dark++
        x += step
      }
      return total > 0 && (dark.toFloat() / total.toFloat()) >= 0.92f
    }

    fun isColBlack(x: Int, yStart: Int, yEnd: Int): Boolean {
      val span = (yEnd - yStart).coerceAtLeast(1)
      val step = (span / 32).coerceAtLeast(1)
      var total = 0
      var dark = 0
      var y = yStart
      while (y < yEnd) {
        total++
        if (isDarkBorderPixel(pixels[y * w + x])) dark++
        y += step
      }
      return total > 0 && (dark.toFloat() / total.toFloat()) >= 0.92f
    }

    val maxTrimY = (h * 0.24f).toInt()
    var top = 0
    while (top < maxTrimY && isRowBlack(top)) top++
    var bottom = h
    while (h - bottom < maxTrimY && bottom > top + (h * 0.52f).toInt() && isRowBlack(bottom - 1)) {
      bottom--
    }

    val trimmedH = bottom - top
    val maxTrimX = (w * 0.26f).toInt()
    var left = 0
    while (left < maxTrimX && isColBlack(left, top, bottom)) left++
    var right = w
    while (w - right < maxTrimX && right > left + (w * 0.48f).toInt() && isColBlack(right - 1, top, bottom)) {
      right--
    }

    val newW = right - left
    val newH = trimmedH
    if ((top + (h - bottom) < 4 && left + (w - right) < 4) || newW < 16 || newH < 16) {
      safeBmp
    } else {
      Bitmap.createBitmap(safeBmp, left, top, newW, newH)
    }
  }.getOrDefault(source)
}

fun buildTrimmedArtworkRequest(context: Context, url: String?): ImageRequest? {
  if (url.isNullOrBlank()) return null
  return ImageRequest.Builder(context)
    .data(url)
    .transformations(LetterboxTrimTransformation)
    .crossfade(true)
    .build()
}

@Composable
fun rememberArtworkAspectRatio(
  imageUrl: String?,
  isVideo: Boolean,
): Float {
  val context = LocalContext.current
  val defaultRatio = if (isVideo) 16f / 9f else 1f
  var ratio by remember(imageUrl, isVideo) { mutableFloatStateOf(defaultRatio) }

  LaunchedEffect(imageUrl, isVideo) {
    if (imageUrl.isNullOrBlank()) {
      ratio = 16f / 9f
      return@LaunchedEffect
    }
    if (isVideo) {
      val measured =
        withContext(Dispatchers.IO) {
          runCatching {
            val loader = ImageLoader(context)
            val req =
              ImageRequest.Builder(context)
                .data(imageUrl)
                .size(160, 160)
                .allowHardware(false)
                .build()
            val res = loader.execute(req) as? SuccessResult ?: return@runCatching null
            val raw = (res.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
            val trimmed = trimLetterboxBars(raw)
            if (trimmed.width > 0 && trimmed.height > 0) {
              (trimmed.width.toFloat() / trimmed.height.toFloat()).coerceIn(0.75f, 2.0f)
            } else null
          }.getOrNull()
        }
      ratio = measured?.takeIf { it >= 1.25f || it <= 0.85f } ?: (16f / 9f)
    } else {
      val measured =
        withContext(Dispatchers.IO) {
          runCatching {
            val loader = ImageLoader(context)
            val req =
              ImageRequest.Builder(context)
                .data(imageUrl)
                .size(160, 160)
                .allowHardware(false)
                .build()
            val res = loader.execute(req) as? SuccessResult ?: return@runCatching null
            val raw = (res.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
            val trimmed = trimLetterboxBars(raw)
            if (trimmed.width > 0 && trimmed.height > 0) {
              (trimmed.width.toFloat() / trimmed.height.toFloat()).coerceIn(0.78f, 1.85f)
            } else null
          }.getOrNull()
        }
      ratio = measured ?: 1f
    }
  }
  return ratio
}

@Composable
fun rememberPrewarmedBlurredArtwork(imageUrl: String?): ImageBitmap? {
  val context = LocalContext.current
  var blurredBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

  LaunchedEffect(imageUrl) {
    if (imageUrl.isNullOrBlank()) {
      blurredBitmap = null
      return@LaunchedEffect
    }
    blurredBitmap =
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
          boxBlurBitmapShared(scaled, radius = 6, passes = 2).asImageBitmap()
        }.getOrNull()
      }
  }
  return blurredBitmap
}

private fun boxBlurBitmapShared(source: Bitmap, radius: Int, passes: Int): Bitmap {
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FadedEdgeMarqueeText(
  text: String,
  color: Color,
  style: TextStyle = LocalTextStyle.current,
  fontWeight: FontWeight = FontWeight.SemiBold,
  textAlign: TextAlign? = null,
  modifier: Modifier = Modifier,
) {
  var boxWidthPx by remember { mutableIntStateOf(0) }
  var fullTextWidthPx by remember(text) { mutableIntStateOf(0) }
  var clippedOverflow by remember(text, boxWidthPx) { mutableStateOf(false) }
  val isOverflowing = clippedOverflow || (boxWidthPx > 0 && fullTextWidthPx > boxWidthPx + 2)

  val widthModifier = if (textAlign == TextAlign.Center) Modifier.fillMaxWidth() else Modifier

  Box(
    modifier =
      modifier
        .then(widthModifier)
        .onSizeChanged { boxWidthPx = it.width }
        .clipToBounds()
        .then(
          if (isOverflowing) {
            Modifier
              .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
              .drawWithContent {
                drawContent()
                val fadePx = 18.dp.toPx().coerceAtMost(size.width * 0.16f)
                val startFrac = (fadePx / size.width.coerceAtLeast(1f)).coerceIn(0f, 0.22f)
                val endFrac = (1f - startFrac).coerceIn(0.78f, 1f)
                drawRect(
                  brush =
                    Brush.horizontalGradient(
                      0f to Color.Transparent,
                      startFrac to Color.Black,
                      endFrac to Color.Black,
                      1f to Color.Transparent,
                    ),
                  blendMode = BlendMode.DstIn,
                )
              }
              .basicMarquee(
                iterations = Int.MAX_VALUE,
                initialDelayMillis = 750,
                repeatDelayMillis = 900,
                velocity = 34.dp,
              )
          } else {
            Modifier
          }
        ),
  ) {
    Text(
      text = text,
      color = color,
      style = style,
      fontWeight = fontWeight,
      textAlign = textAlign,
      maxLines = 1,
      softWrap = false,
      overflow = TextOverflow.Clip,
      onTextLayout = { layoutResult ->
        fullTextWidthPx = max(fullTextWidthPx, layoutResult.size.width)
        if (layoutResult.hasVisualOverflow || layoutResult.didOverflowWidth) {
          clippedOverflow = true
        }
      },
      modifier = widthModifier,
    )
  }
}
