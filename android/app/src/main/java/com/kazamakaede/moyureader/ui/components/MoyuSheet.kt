package com.kazamakaede.moyureader.ui.components

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.kazamakaede.moyureader.ui.LocalMotionEnabled
import com.kazamakaede.moyureader.ui.LocalMoyuPalette
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun MoyuSheet(
  visible: Boolean,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  animateSize: Boolean = true,
  content: @Composable ColumnScope.() -> Unit
) {
  val palette = LocalMoyuPalette.current
  val motion = LocalMotionEnabled.current
  val context = LocalContext.current
  val density = LocalDensity.current
  val configuration = LocalConfiguration.current
  val currentOnDismiss by rememberUpdatedState(onDismiss)
  val scope = rememberCoroutineScope()
  var rendered by remember { mutableStateOf(visible) }
  var heightPx by remember { mutableIntStateOf(0) }
  var rootHeightPx by remember { mutableIntStateOf(0) }
  val fullHeightPx = remember(
    configuration.orientation,
    configuration.screenWidthDp,
    configuration.screenHeightDp
  ) {
    fullScreenHeightPx(context)
  }
  val imeBottomPx = WindowInsets.ime.getBottom(density)
  val bottomInsetPx = if (fullHeightPx > 0) {
    (rootHeightPx + imeBottomPx - fullHeightPx).coerceAtLeast(0)
  } else {
    imeBottomPx
  }
  val bottomInsetDp = with(density) { bottomInsetPx.toDp() }
  val progress = remember { Animatable(0f) }
  val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

  LaunchedEffect(visible) {
    if (visible) {
      rendered = true
      if (heightPx <= 0) snapshotFlow { heightPx }.first { it > 0 }
      if (!motion) {
        progress.snapTo(1f)
      } else {
        if (progress.value > 1f) progress.snapTo(1f)
        progress.animateTo(
          targetValue = 1f,
          animationSpec = spring(dampingRatio = 0.86f, stiffness = 320f)
        )
      }
    } else if (rendered) {
      if (motion && heightPx > 0) {
        progress.animateTo(
          targetValue = 0f,
          animationSpec = spring(dampingRatio = 1f, stiffness = 420f)
        )
      } else {
        progress.snapTo(0f)
      }
      rendered = false
    }
  }

  if (!rendered) return

  BackHandler {
    if (visible) currentOnDismiss()
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .onSizeChanged { rootHeightPx = it.height }
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(bottom = bottomInsetDp)
    ) {
    Box(
      Modifier
        .fillMaxSize()
        .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
        .background(Color.Black.copy(alpha = 0.30f))
        .pointerInput(Unit) {
          detectTapGestures { currentOnDismiss() }
        }
    )
    Box(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .pointerInput(Unit) {
          awaitPointerEventScope {
            while (true) {
              awaitPointerEvent()
            }
          }
        }
        .graphicsLayer {
          val measured = heightPx > 0
          val shown = progress.value.coerceIn(0f, 1f)
          translationY = if (measured) (1f - shown) * heightPx else 0f
          alpha = if (measured) 1f else 0f
        }
        .shadow(22.dp, shape, clip = false)
        .clip(shape)
        .background(palette.sheet)
        .border(1.dp, palette.glassBorder, shape)
        .then(
          if (animateSize) {
            Modifier.animateContentSize(
              animationSpec = if (motion) spring(dampingRatio = 1f, stiffness = 420f) else snap(),
              alignment = Alignment.TopStart
            )
          } else {
            Modifier
          }
        )
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .onSizeChanged { heightPx = it.height }
          .navigationBarsPadding()
          .padding(horizontal = 20.dp)
          .padding(bottom = 18.dp)
      ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(28.dp)
          .pointerInput(motion) {
            val tracker = VelocityTracker()
            detectVerticalDragGestures(
              onDragStart = { tracker.resetTracking() },
              onVerticalDrag = { change, dragAmount ->
                change.consume()
                tracker.addPosition(change.uptimeMillis, change.position)
                val height = heightPx.coerceAtLeast(1)
                val raw = progress.value - dragAmount / height
                val next = raw.coerceIn(0f, 1f)
                scope.launch {
                  if (motion) {
                    progress.snapTo(next)
                  } else {
                    progress.snapTo(if (next < 0.85f) 0f else 1f)
                  }
                }
              },
              onDragEnd = {
                val velocity = tracker.calculateVelocity().y
                scope.launch {
                  if (!motion) {
                    if (progress.value < 0.85f) {
                      progress.snapTo(0f)
                      currentOnDismiss()
                    } else {
                      progress.snapTo(1f)
                    }
                    return@launch
                  }
                  val height = heightPx.coerceAtLeast(1)
                  val current = progress.value
                  val projectedDrop = if (velocity > 0f) projectVelocity(velocity) else 0f
                  val projected = current - projectedDrop / height
                  val shouldDismiss =
                    velocity > 1100f || projected < 0.5f || current < 0.55f
                  val settleVelocity = (-velocity / height).coerceAtMost(0f)
                  if (shouldDismiss) {
                    progress.animateTo(
                      targetValue = 0f,
                      initialVelocity = settleVelocity,
                      animationSpec = spring(dampingRatio = 0.9f, stiffness = 320f)
                    )
                    currentOnDismiss()
                  } else {
                    progress.animateTo(
                      targetValue = 1f,
                      initialVelocity = settleVelocity,
                      animationSpec = spring(dampingRatio = 1f, stiffness = 360f)
                    )
                  }
                }
              },
              onDragCancel = {
                scope.launch {
                  if (motion) {
                    progress.animateTo(
                      targetValue = 1f,
                      animationSpec = spring(dampingRatio = 1f, stiffness = 360f)
                    )
                  } else {
                    progress.snapTo(1f)
                  }
                }
              }
            )
          },
        contentAlignment = Alignment.Center
      ) {
        Box(
          Modifier
            .width(36.dp)
            .height(5.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(palette.label.copy(alpha = 0.22f))
        )
      }
      Spacer(Modifier.height(4.dp))
      content()
      }
    }
    }
  }
}

private fun fullScreenHeightPx(context: Context): Int {
  val windowManager = context.getSystemService(WindowManager::class.java) ?: return 0
  val realMetrics = DisplayMetrics()
  @Suppress("DEPRECATION")
  windowManager.defaultDisplay.getRealMetrics(realMetrics)
  val maximumHeight = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
    windowManager.maximumWindowMetrics.bounds.height()
  } else {
    0
  }
  return maxOf(maximumHeight, realMetrics.heightPixels)
}

private fun projectVelocity(
  velocityPxPerSec: Float,
  decelerationRate: Float = 0.998f
): Float {
  return (velocityPxPerSec / 1000f) * decelerationRate / (1f - decelerationRate)
}
