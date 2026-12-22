package com.kazamakaede.moyureader.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

data class MoyuPalette(
  val isDark: Boolean,
  val background: Color,
  val card: Color,
  val elevated: Color,
  val sheet: Color,
  val fill: Color,
  val fillStrong: Color,
  val segmentTrack: Color,
  val segmentThumb: Color,
  val separator: Color,
  val hairline: Color,
  val label: Color,
  val secondaryLabel: Color,
  val tertiaryLabel: Color,
  val accent: Color,
  val onAccent: Color,
  val paper: Color,
  val paperText: Color,
  val paperSecondary: Color,
  val glass: Color,
  val glassBorder: Color,
  val success: Color,
  val error: Color
)

val LightMoyuPalette = MoyuPalette(
  isDark = false,
  background = Color(0xFFF2F2F7),
  card = Color(0xFFFFFFFF),
  elevated = Color(0xFFFFFFFF),
  sheet = Color(0xFFF9F9FB),
  fill = Color(0xFFE9E9EE),
  fillStrong = Color(0xFFD5D5DC),
  segmentTrack = Color(0xFFE3E3E8),
  segmentThumb = Color(0xFFFFFFFF),
  separator = Color(0xFFD8D8DE),
  hairline = Color(0xFFE5E5EA),
  label = Color(0xFF1C1C1E),
  secondaryLabel = Color(0xFF6C6C70),
  tertiaryLabel = Color(0xFFAEAEB2),
  accent = Color(0xFF007AFF),
  onAccent = Color(0xFFFFFFFF),
  paper = Color(0xFFFAF7F0),
  paperText = Color(0xFF26221C),
  paperSecondary = Color(0xFF7D756A),
  glass = Color(0xF2FFFFFF),
  glassBorder = Color(0x14000000),
  success = Color(0xFF34C759),
  error = Color(0xFFFF3B30)
)

val DarkMoyuPalette = MoyuPalette(
  isDark = true,
  background = Color(0xFF000000),
  card = Color(0xFF1C1C1E),
  elevated = Color(0xFF2C2C2E),
  sheet = Color(0xFF1C1C1E),
  fill = Color(0xFF2C2C2E),
  fillStrong = Color(0xFF3A3A3C),
  segmentTrack = Color(0xFF2C2C2E),
  segmentThumb = Color(0xFF636366),
  separator = Color(0xFF38383A),
  hairline = Color(0xFF2C2C2E),
  label = Color(0xFFF5F5F7),
  secondaryLabel = Color(0xFF98989D),
  tertiaryLabel = Color(0xFF636366),
  accent = Color(0xFF0A84FF),
  onAccent = Color(0xFFFFFFFF),
  paper = Color(0xFF121212),
  paperText = Color(0xFFE7E2D9),
  paperSecondary = Color(0xFF989188),
  glass = Color(0xE61C1C1E),
  glassBorder = Color(0x1FFFFFFF),
  success = Color(0xFF30D158),
  error = Color(0xFFFF453A)
)

val LocalMoyuPalette = staticCompositionLocalOf { LightMoyuPalette }

val MoyuTypography = Typography(
  displaySmall = TextStyle(
    fontSize = 34.sp,
    lineHeight = 40.sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = (-0.6).sp
  ),
  headlineMedium = TextStyle(
    fontSize = 28.sp,
    lineHeight = 34.sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = (-0.4).sp
  ),
  titleLarge = TextStyle(
    fontSize = 22.sp,
    lineHeight = 28.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = (-0.3).sp
  ),
  titleMedium = TextStyle(
    fontSize = 17.sp,
    lineHeight = 22.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = (-0.1).sp
  ),
  bodyLarge = TextStyle(
    fontSize = 17.sp,
    lineHeight = 25.sp,
    fontWeight = FontWeight.Normal
  ),
  bodyMedium = TextStyle(
    fontSize = 15.sp,
    lineHeight = 21.sp,
    fontWeight = FontWeight.Normal
  ),
  bodySmall = TextStyle(
    fontSize = 13.sp,
    lineHeight = 18.sp,
    fontWeight = FontWeight.Normal
  ),
  labelLarge = TextStyle(
    fontSize = 15.sp,
    lineHeight = 20.sp,
    fontWeight = FontWeight.SemiBold
  ),
  labelMedium = TextStyle(
    fontSize = 13.sp,
    lineHeight = 16.sp,
    fontWeight = FontWeight.Medium
  ),
  labelSmall = TextStyle(
    fontSize = 11.sp,
    lineHeight = 13.sp,
    fontWeight = FontWeight.Medium,
    letterSpacing = 0.3.sp
  )
)

@Composable
fun MoyuTheme(themeMode: String, content: @Composable () -> Unit) {
  val systemDark = isSystemInDarkTheme()
  val dark = when (themeMode) {
    "dark" -> true
    "light" -> false
    else -> systemDark
  }
  val palette = if (dark) DarkMoyuPalette else LightMoyuPalette
  val motionEnabled = rememberSystemMotionEnabled()
  val colorScheme = if (dark) {
    darkColorScheme(
      primary = palette.accent,
      onPrimary = palette.onAccent,
      background = palette.background,
      surface = palette.card,
      surfaceVariant = palette.fill,
      onBackground = palette.label,
      onSurface = palette.label,
      onSurfaceVariant = palette.secondaryLabel,
      outline = palette.separator,
      error = palette.error
    )
  } else {
    lightColorScheme(
      primary = palette.accent,
      onPrimary = palette.onAccent,
      background = palette.background,
      surface = palette.card,
      surfaceVariant = palette.fill,
      onBackground = palette.label,
      onSurface = palette.label,
      onSurfaceVariant = palette.secondaryLabel,
      outline = palette.separator,
      error = palette.error
    )
  }
  CompositionLocalProvider(
    LocalMoyuPalette provides palette,
    LocalMotionEnabled provides motionEnabled
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = MoyuTypography,
      content = content
    )
  }
}
