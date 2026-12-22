package com.kazamakaede.moyureader.ui

import android.animation.ValueAnimator
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext

val LocalMotionEnabled = staticCompositionLocalOf { true }

object MoyuMotion {
  val DefaultSpring: SpringSpec<Float> = spring(dampingRatio = 1f, stiffness = 380f)
  val SoftSpring: SpringSpec<Float> = spring(dampingRatio = 0.86f, stiffness = 320f)
  val BouncySpring: SpringSpec<Float> = spring(dampingRatio = 0.82f, stiffness = 380f)
  val PressTween: FiniteAnimationSpec<Float> = tween(110, easing = FastOutSlowInEasing)
  val ReducedTween: FiniteAnimationSpec<Float> = tween(120)
}

@Composable
fun rememberSystemMotionEnabled(): Boolean {
  val context = LocalContext.current
  var enabled by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
  DisposableEffect(context) {
    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
      override fun onChange(selfChange: Boolean) {
        enabled = ValueAnimator.areAnimatorsEnabled()
      }
    }
    context.contentResolver.registerContentObserver(
      Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
      false,
      observer
    )
    onDispose {
      context.contentResolver.unregisterContentObserver(observer)
    }
  }
  return enabled
}

@Composable
fun Modifier.pressScale(
  interactionSource: MutableInteractionSource,
  enabled: Boolean = true,
  pressedScale: Float = 0.96f
): Modifier {
  val motion = LocalMotionEnabled.current
  val pressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (enabled && pressed) pressedScale else 1f,
    animationSpec = when {
      !motion -> snap()
      pressed -> MoyuMotion.PressTween
      else -> MoyuMotion.DefaultSpring
    },
    label = "pressScale"
  )
  return graphicsLayer {
    val value = if (motion) scale else 1f
    scaleX = value
    scaleY = value
  }
}
