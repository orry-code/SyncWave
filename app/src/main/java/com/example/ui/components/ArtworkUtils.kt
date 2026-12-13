package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.request.ImageRequest
import coil.size.Size
import coil.transform.Transformation
import kotlin.math.max
import kotlin.math.min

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
