package com.kazamakaede.moyureader.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kazamakaede.moyureader.ui.LocalMotionEnabled
import com.kazamakaede.moyureader.ui.LocalMoyuPalette
import com.kazamakaede.moyureader.ui.pressScale

val MoyuTabBarHeight: Dp = 58.dp
val MoyuTabBarBottomPadding: Dp = MoyuTabBarHeight + 20.dp

private data class TabSpec(val key: String, val label: String, val icon: ImageVector)

@Composable
fun MoyuTabBar(
  selected: String,
  onSelect: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalMoyuPalette.current
  val motion = LocalMotionEnabled.current
  val haptic = LocalHapticFeedback.current
  val tabs = remember {
    listOf(
      TabSpec("library", "书架", MoyuIcons.Shelf),
      TabSpec("store", "书城", MoyuIcons.Store)
    )
  }
  val interactions = remember { tabs.map { MutableInteractionSource() } }
  val selectedIndex = tabs.indexOfFirst { it.key == selected }.coerceAtLeast(0)

  val glassTop = if (palette.isDark) {
    Color(0xFF2C2C2E).copy(alpha = 0.86f)
  } else {
    Color.White.copy(alpha = 0.86f)
  }
  val glassBottom = if (palette.isDark) {
    Color(0xFF1C1C1E).copy(alpha = 0.82f)
  } else {
    Color.White.copy(alpha = 0.66f)
  }
  val dockBorder = if (palette.isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.80f)
  val pillColor = if (palette.isDark) Color.White.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.94f)
  val pillBorder = if (palette.isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.90f)

  Box(
    modifier = modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .padding(start = 26.dp, end = 26.dp, bottom = 10.dp)
  ) {
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxWidth()
        .height(MoyuTabBarHeight)
        .shadow(
          elevation = if (palette.isDark) 0.dp else 14.dp,
          shape = CircleShape,
          clip = false
        )
        .clip(CircleShape)
        .background(Brush.verticalGradient(listOf(glassTop, glassBottom)))
        .border(1.dp, dockBorder, CircleShape)
    ) {
      val pillWidth = ((maxWidth - 10.dp) / tabs.size.toFloat()).coerceAtLeast(0.dp)
      val pillOffset by animateDpAsState(
        targetValue = 5.dp + pillWidth * selectedIndex,
        animationSpec = if (motion) {
          spring(dampingRatio = 0.86f, stiffness = 340f)
        } else {
          tween(120)
        },
        label = "tabDockPill"
      )
      Box(
        modifier = Modifier
          .offset(x = pillOffset)
          .padding(vertical = 5.dp)
          .width(pillWidth)
          .fillMaxHeight()
          .shadow(if (palette.isDark) 0.dp else 3.dp, CircleShape, clip = false)
          .clip(CircleShape)
          .background(pillColor)
          .border(1.dp, pillBorder, CircleShape)
      )
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(5.dp)
      ) {
        tabs.forEachIndexed { index, tab ->
          val active = index == selectedIndex
          val color by animateColorAsState(
            targetValue = if (active) palette.accent else palette.secondaryLabel,
            animationSpec = tween(160),
            label = "tabColor"
          )
          val interaction = interactions[index]
          Column(
            modifier = Modifier
              .weight(1f)
              .fillMaxHeight()
              .pressScale(interaction)
              .clickable(
                interactionSource = interaction,
                indication = null
              ) {
                if (!active) {
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onSelect(tab.key)
                }
              },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
          ) {
            Icon(
              imageVector = tab.icon,
              contentDescription = tab.label,
              tint = color,
              modifier = Modifier.size(23.dp)
            )
            Spacer(Modifier.height(2.dp))
            Text(
              text = tab.label,
              style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                lineHeight = 12.sp,
                letterSpacing = 0.2.sp
              ),
              color = color,
              fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
              maxLines = 1
            )
          }
        }
      }
    }
  }
}
