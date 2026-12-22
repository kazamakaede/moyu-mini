package com.kazamakaede.moyureader.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kazamakaede.moyureader.ui.LocalMotionEnabled
import com.kazamakaede.moyureader.ui.LocalMoyuPalette
import com.kazamakaede.moyureader.ui.MoyuMotion
import com.kazamakaede.moyureader.ui.MoyuPalette
import com.kazamakaede.moyureader.ui.pressScale
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

fun Modifier.glassSurface(palette: MoyuPalette, shape: Shape): Modifier =
  this
    .clip(shape)
    .background(palette.glass)
    .border(1.dp, palette.glassBorder, shape)

@Composable
fun MoyuCard(
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit
) {
  val palette = LocalMoyuPalette.current
  val shape = RoundedCornerShape(22.dp)
  Column(
    modifier = modifier
      .clip(shape)
      .background(palette.card)
      .border(1.dp, palette.hairline, shape),
    content = content
  )
}

@Composable
fun MoyuCircleButton(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  size: Dp = 44.dp,
  haptic: Boolean = true
) {
  val palette = LocalMoyuPalette.current
  val interaction = remember { MutableInteractionSource() }
  val hapticFeedback = LocalHapticFeedback.current
  Box(
    modifier = modifier
      .size(size)
      .pressScale(interaction, enabled)
      .shadow(if (palette.isDark) 0.dp else 3.dp, CircleShape, clip = false)
      .clip(CircleShape)
      .background(palette.glass)
      .border(1.dp, palette.glassBorder, CircleShape)
      .clickable(
        interactionSource = interaction,
        indication = null,
        enabled = enabled
      ) {
        if (haptic) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
      },
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = if (enabled) palette.label else palette.tertiaryLabel,
      modifier = Modifier.size(size * 0.46f)
    )
  }
}

@Composable
fun MoyuCircleTextButton(
  label: String,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  size: Dp = 44.dp,
  haptic: Boolean = true
) {
  val palette = LocalMoyuPalette.current
  val interaction = remember { MutableInteractionSource() }
  val hapticFeedback = LocalHapticFeedback.current
  Box(
    modifier = modifier
      .size(size)
      .pressScale(interaction, enabled)
      .shadow(if (palette.isDark) 0.dp else 3.dp, CircleShape, clip = false)
      .clip(CircleShape)
      .background(palette.glass)
      .border(1.dp, palette.glassBorder, CircleShape)
      .clickable(
        interactionSource = interaction,
        indication = null,
        enabled = enabled
      ) {
        if (haptic) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
      },
    contentAlignment = Alignment.Center
  ) {
    Text(
      text = label,
      color = if (enabled) palette.label else palette.tertiaryLabel,
      style = MaterialTheme.typography.labelLarge.copy(
        fontWeight = FontWeight.SemiBold,
        fontSize = MaterialTheme.typography.labelLarge.fontSize
      ),
      maxLines = 1
    )
  }
}

@Composable
fun MoyuPrimaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  loading: Boolean = false
) {
  val palette = LocalMoyuPalette.current
  val interaction = remember { MutableInteractionSource() }
  val haptic = LocalHapticFeedback.current
  val active = enabled && !loading
  Box(
    modifier = modifier
      .height(48.dp)
      .pressScale(interaction, active)
      .clip(CircleShape)
      .background(if (enabled) palette.accent else palette.fillStrong)
      .clickable(
        interactionSource = interaction,
        indication = null,
        enabled = active
      ) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
      },
    contentAlignment = Alignment.Center
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      if (loading) {
        CircularProgressIndicator(
          modifier = Modifier.size(16.dp),
          color = palette.onAccent,
          strokeWidth = 2.dp
        )
      }
      Text(
        text = text,
        color = if (enabled) palette.onAccent else palette.secondaryLabel,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1
      )
    }
  }
}

@Composable
fun MoyuSecondaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  loading: Boolean = false
) {
  val palette = LocalMoyuPalette.current
  val interaction = remember { MutableInteractionSource() }
  val haptic = LocalHapticFeedback.current
  val active = enabled && !loading
  Row(
    modifier = modifier
      .height(48.dp)
      .pressScale(interaction, active)
      .clip(CircleShape)
      .background(palette.fill)
      .border(1.dp, palette.hairline, CircleShape)
      .clickable(
        interactionSource = interaction,
        indication = null,
        enabled = active
      ) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
      }
      .padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center
  ) {
    if (loading) {
      CircularProgressIndicator(
        modifier = Modifier.size(14.dp),
        color = palette.accent,
        strokeWidth = 2.dp
      )
      Spacer(Modifier.width(6.dp))
    }
    Text(
      text = text,
      color = if (enabled) palette.label else palette.tertiaryLabel,
      style = MaterialTheme.typography.labelLarge,
      maxLines = 1
    )
  }
}

@Composable
fun SegmentedControl(
  options: List<String>,
  selectedIndex: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalMoyuPalette.current
  val motion = LocalMotionEnabled.current
  val haptic = LocalHapticFeedback.current
  val interactions = remember(options.size) { List(options.size) { MutableInteractionSource() } }
  val shape = RoundedCornerShape(11.dp)
  BoxWithConstraints(
    modifier = modifier
      .height(36.dp)
      .clip(shape)
      .background(palette.segmentTrack)
  ) {
    val count = options.size.coerceAtLeast(1)
    val pillWidth = ((maxWidth - 6.dp) / count.toFloat()).coerceAtLeast(0.dp)
    val offsetX by animateDpAsState(
      targetValue = 3.dp + pillWidth * selectedIndex.coerceIn(0, count - 1).toFloat(),
      animationSpec = if (motion) spring(dampingRatio = 1f, stiffness = 380f) else tween(120),
      label = "segmentPill"
    )
    Box(
      Modifier
        .offset(x = offsetX)
        .padding(vertical = 3.dp)
        .width(pillWidth)
        .fillMaxHeight()
        .shadow(if (palette.isDark) 0.dp else 2.dp, RoundedCornerShape(8.dp))
        .clip(RoundedCornerShape(8.dp))
        .background(palette.segmentThumb)
    )
    Row(
      Modifier
        .fillMaxWidth()
        .fillMaxHeight()
        .padding(3.dp)
    ) {
      options.forEachIndexed { index, label ->
        val selected = index == selectedIndex
        val textColor by animateColorAsState(
          targetValue = if (selected) palette.label else palette.secondaryLabel,
          animationSpec = tween(160),
          label = "segmentText"
        )
        Box(
          Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .clickable(
              interactionSource = interactions[index],
              indication = null
            ) {
              if (!selected) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelect(index)
              }
            },
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = label,
            color = textColor,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

@Composable
fun MoyuSlider(
  value: Float,
  onValueChange: (Float) -> Unit,
  valueRange: ClosedFloatingPointRange<Float>,
  modifier: Modifier = Modifier,
  steps: Int = 0
) {
  val palette = LocalMoyuPalette.current
  val currentOnChange by rememberUpdatedState(onValueChange)
  val density = LocalDensity.current
  val thumbRadiusPx = with(density) { 14.dp.toPx() }
  var widthPx by remember { mutableIntStateOf(0) }
  Box(
    modifier = modifier
      .height(40.dp)
      .fillMaxWidth()
      .onSizeChanged { widthPx = it.width }
      .pointerInput(widthPx, valueRange, steps) {
        val travel = (widthPx - thumbRadiusPx * 2).coerceAtLeast(1f)
        fun updateFromX(x: Float) {
          val fraction = ((x - thumbRadiusPx) / travel).coerceIn(0f, 1f)
          val span = valueRange.endInclusive - valueRange.start
          var next = valueRange.start + fraction * span
          if (steps > 0) {
            val step = span / steps
            next = valueRange.start + ((next - valueRange.start) / step).roundToInt()
              .coerceIn(0, steps) * step
          }
          currentOnChange(next.coerceIn(valueRange.start, valueRange.endInclusive))
        }
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          updateFromX(down.position.x)
          down.consume()
          drag(down.id) { change ->
            updateFromX(change.position.x)
            change.consume()
          }
        }
      }
  ) {
    Canvas(Modifier.matchParentSize()) {
      val fraction = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start))
        .coerceIn(0f, 1f)
      val cy = size.height / 2f
      val trackHeight = 5.dp.toPx()
      val trackRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
      val left = thumbRadiusPx
      val travel = (size.width - thumbRadiusPx * 2).coerceAtLeast(1f)
      val thumbX = left + fraction * travel
      drawRoundRect(
        color = palette.fillStrong,
        topLeft = Offset(left, cy - trackHeight / 2f),
        size = Size(travel, trackHeight),
        cornerRadius = trackRadius
      )
      if (thumbX > left) {
        drawRoundRect(
          color = palette.accent,
          topLeft = Offset(left, cy - trackHeight / 2f),
          size = Size(thumbX - left, trackHeight),
          cornerRadius = trackRadius
        )
      }
      drawCircle(
        color = Color.Black.copy(alpha = 0.14f),
        radius = thumbRadiusPx,
        center = Offset(thumbX, cy + 1.dp.toPx())
      )
      drawCircle(
        color = Color.White,
        radius = thumbRadiusPx - 1.dp.toPx(),
        center = Offset(thumbX, cy)
      )
    }
  }
}

@Composable
fun ThinProgressBar(
  progress: Float,
  modifier: Modifier = Modifier,
  height: Dp = 3.dp
) {
  val palette = LocalMoyuPalette.current
  val motion = LocalMotionEnabled.current
  val animated by animateFloatAsState(
    targetValue = progress.coerceIn(0f, 1f),
    animationSpec = if (motion) MoyuMotion.DefaultSpring else tween(120),
    label = "thinProgress"
  )
  Box(
    modifier = modifier
      .height(height)
      .clip(CircleShape)
      .background(palette.fillStrong)
  ) {
    Box(
      Modifier
        .fillMaxHeight()
        .fillMaxWidth(animated)
        .clip(CircleShape)
        .background(palette.accent)
    )
  }
}

@Composable
fun MoyuSpinner(
  modifier: Modifier = Modifier,
  size: Dp = 22.dp,
  color: Color = LocalMoyuPalette.current.accent
) {
  CircularProgressIndicator(
    modifier = modifier.size(size),
    color = color,
    strokeWidth = 2.dp
  )
}

@Composable
fun FloatingToast(
  message: String?,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  isError: Boolean = false
) {
  val palette = LocalMoyuPalette.current
  val motion = LocalMotionEnabled.current
  var displayed by remember { mutableStateOf("") }
  var visible by remember { mutableStateOf(false) }
  val currentDismiss by rememberUpdatedState(onDismiss)
  LaunchedEffect(message) {
    if (!message.isNullOrBlank()) {
      displayed = message
      visible = true
      delay(3200)
      visible = false
      currentDismiss()
    } else {
      visible = false
    }
  }
  val enter = if (motion) {
    fadeIn(tween(180)) +
      slideInVertically(
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 360f)
      ) { it / 3 } +
      scaleIn(
        initialScale = 0.96f,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 360f)
      )
  } else {
    fadeIn(tween(120))
  }
  val exit = if (motion) {
    fadeOut(tween(140)) + slideOutVertically(tween(140)) { it / 4 }
  } else {
    fadeOut(tween(100))
  }
  AnimatedVisibility(
    visible = visible,
    modifier = modifier,
    enter = enter,
    exit = exit
  ) {
    val interaction = remember { MutableInteractionSource() }
    Row(
      modifier = Modifier
        .widthIn(max = 320.dp)
        .pressScale(interaction)
        .shadow(if (palette.isDark) 0.dp else 8.dp, CircleShape, clip = false)
        .clip(CircleShape)
        .background(palette.elevated)
        .border(1.dp, palette.separator.copy(alpha = 0.7f), CircleShape)
        .clickable(
          interactionSource = interaction,
          indication = null
        ) {
          visible = false
          currentDismiss()
        }
        .padding(horizontal = 16.dp, vertical = 11.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        Modifier
          .size(8.dp)
          .clip(CircleShape)
          .background(if (isError) palette.error else palette.accent)
      )
      Spacer(Modifier.width(9.dp))
      Text(
        text = displayed,
        style = MaterialTheme.typography.bodyMedium,
        color = palette.label,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}
