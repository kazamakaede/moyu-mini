package com.kazamakaede.moyureader.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kazamakaede.moyureader.ui.LocalMoyuPalette

private val supportsBlur: Boolean
  get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

fun Modifier.moyuFrostedSource(
  layer: GraphicsLayer,
  background: Color,
  invalidate: () -> Unit
): Modifier =
  if (!supportsBlur) {
    this
  } else {
    drawWithContent {
      invalidate()
      layer.record {
        drawRect(background)
        this@drawWithContent.drawContent()
      }
      drawLayer(layer)
    }
  }

@Composable
fun MoyuFrostedHeader(
  sourceLayer: GraphicsLayer,
  blurLayer: GraphicsLayer,
  onHeightChanged: (Int) -> Unit,
  invalidate: () -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit
) {
  val palette = LocalMoyuPalette.current
  val density = LocalDensity.current
  val blurRadiusPx = with(density) { 16.dp.toPx() }
  var heightPx by remember { mutableIntStateOf(0) }
  Box(
    modifier = modifier
      .fillMaxWidth()
      .onSizeChanged {
        heightPx = it.height
        onHeightChanged(it.height)
      }
      .clipToBounds()
  ) {
    if (supportsBlur) {
      Box(
        modifier = Modifier
          .matchParentSize()
          .drawBehind {
            invalidate()
            val width = size.width.toInt().coerceAtLeast(1)
            val layerHeight = (heightPx + blurRadiusPx * 2f).toInt().coerceAtLeast(1)
            blurLayer.renderEffect = BlurEffect(blurRadiusPx, blurRadiusPx, TileMode.Clamp)
            blurLayer.record(
              density = this,
              layoutDirection = layoutDirection,
              size = IntSize(width, layerHeight)
            ) {
              drawLayer(sourceLayer)
            }
            drawLayer(blurLayer)
          }
      )
    }
    Box(
      modifier = Modifier
        .matchParentSize()
        .background(palette.background.copy(alpha = if (supportsBlur) 0.72f else 0.86f))
    )
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
    ) {
      content()
    }
  }
}
