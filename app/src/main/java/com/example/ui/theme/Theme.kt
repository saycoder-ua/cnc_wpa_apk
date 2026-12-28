package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class CncExtraColors(
  val isDark: Boolean,
  val cardBorder: Color,
  val runningBg: Color,
  val pausedBg: Color,
  val alarmBg: Color,
  val setupBg: Color,
  val idleBg: Color,
)

val LocalCncColors =
  staticCompositionLocalOf {
    CncExtraColors(
      isDark = true,
      cardBorder = SteelBorder,
      runningBg = StatusRunningBgDark,
      pausedBg = StatusPausedBgDark,
      alarmBg = StatusAlarmBgDark,
      setupBg = StatusSetupBgDark,
      idleBg = StatusIdleBgDark,
    )
  }

private val CncDarkColorScheme =
  darkColorScheme(
    primary = CyanPrimary,
    onPrimary = CyanOnPrimary,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CyanOnContainer,
    secondary = StatusSetup,
    onSecondary = Color(0xFF0E1030),
    background = ObsidianBg,
    onBackground = TextLightPrimary,
    surface = SlateSurface,
    onSurface = TextLightPrimary,
    surfaceVariant = SteelCardHigh,
    onSurfaceVariant = TextLightSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SteelCard,
    surfaceContainerHigh = SteelCardHigh,
    surfaceContainerHighest = Color(0xFF273447),
    outline = SteelBorder,
    outlineVariant = Color(0xFF1E2A3A),
    error = StatusAlarm,
    onError = Color.White,
    errorContainer = StatusAlarmBgDark,
    onErrorContainer = Color(0xFFFECACA),
  )

private val CncLightColorScheme =
  lightColorScheme(
    primary = BluePrimaryLight,
    onPrimary = Color.White,
    primaryContainer = BlueContainerLight,
    onPrimaryContainer = BlueOnContainerLight,
    secondary = Color(0xFF4F46E5),
    onSecondary = Color.White,
    background = LightBg,
    onBackground = TextDarkPrimary,
    surface = LightSurface,
    onSurface = TextDarkPrimary,
    surfaceVariant = LightCardHigh,
    onSurfaceVariant = TextDarkSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = LightCard,
    surfaceContainerHigh = LightCardHigh,
    surfaceContainerHighest = Color(0xFFCBD5E1),
    outline = LightBorder,
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = StatusAlarmBgLight,
    onErrorContainer = Color(0xFF991B1B),
  )

private val CncShapes =
  Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
  )

@Composable
fun CncTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
  val colorScheme = if (darkTheme) CncDarkColorScheme else CncLightColorScheme
  val extra =
    if (darkTheme) {
      CncExtraColors(
        isDark = true,
        cardBorder = SteelBorder,
        runningBg = StatusRunningBgDark,
        pausedBg = StatusPausedBgDark,
        alarmBg = StatusAlarmBgDark,
        setupBg = StatusSetupBgDark,
        idleBg = StatusIdleBgDark,
      )
    } else {
      CncExtraColors(
        isDark = false,
        cardBorder = LightBorder,
        runningBg = StatusRunningBgLight,
        pausedBg = StatusPausedBgLight,
        alarmBg = StatusAlarmBgLight,
        setupBg = StatusSetupBgLight,
        idleBg = StatusIdleBgLight,
      )
    }

  CompositionLocalProvider(LocalCncColors provides extra) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = CncTypography,
      shapes = CncShapes,
      content = content,
    )
  }
}
