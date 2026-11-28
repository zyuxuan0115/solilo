package cc.kate0115.solilo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import cc.kate0115.solilo.model.ThemePreference

@Immutable
data class SoliloExtendedColors(
  val primaryButtonBg: Color,
  val primaryButtonFg: Color,
  val primaryButtonBorder: Color,
  val subtleSurface: Color,
  val border: Color,
  val muted: Color,
)

val LocalSoliloColors = staticCompositionLocalOf {
  SoliloExtendedColors(
    primaryButtonBg = SakuraBtnBgLight,
    primaryButtonFg = SakuraBtnFgLight,
    primaryButtonBorder = SakuraBtnBorderLight,
    subtleSurface = PaperSubtleLight,
    border = BorderLight,
    muted = MutedLight,
  )
}

private val LightColorScheme = lightColorScheme(
  primary = DustyRoseAccentLight,
  onPrimary = Color.White,
  primaryContainer = SakuraBtnBgLight,
  onPrimaryContainer = SakuraBtnFgLight,
  secondary = DustyRoseAccentLight,
  background = PaperBgLight,
  onBackground = InkLight,
  surface = PaperSurfaceLight,
  onSurface = InkLight,
  surfaceVariant = PaperSubtleLight,
  onSurfaceVariant = MutedLight,
  outline = BorderLight,
  error = DangerLight,
  onError = Color.White,
)

private val DarkColorScheme = darkColorScheme(
  primary = SageAccentDark,
  onPrimary = SageBtnFgDark,
  primaryContainer = NightSubtleDark,
  onPrimaryContainer = InkDark,
  secondary = SageAccentDark,
  background = NightBgDark,
  onBackground = InkDark,
  surface = NightSurfaceDark,
  onSurface = InkDark,
  surfaceVariant = NightSubtleDark,
  onSurfaceVariant = MutedDark,
  outline = BorderDark,
  error = DangerDark,
  onError = NightBgDark,
)

@Composable
fun SoliloTheme(
  themePreference: ThemePreference = ThemePreference.SYSTEM,
  content: @Composable () -> Unit,
) {
  val isDark = when (themePreference) {
    ThemePreference.SYSTEM -> isSystemInDarkTheme()
    ThemePreference.LIGHT -> false
    ThemePreference.DARK -> true
  }

  val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
  val extendedColors = if (isDark) {
    SoliloExtendedColors(
      primaryButtonBg = SageAccentDark,
      primaryButtonFg = SageBtnFgDark,
      primaryButtonBorder = Color.Transparent,
      subtleSurface = NightSubtleDark,
      border = BorderDark,
      muted = MutedDark,
    )
  } else {
    SoliloExtendedColors(
      primaryButtonBg = SakuraBtnBgLight,
      primaryButtonFg = SakuraBtnFgLight,
      primaryButtonBorder = SakuraBtnBorderLight,
      subtleSurface = PaperSubtleLight,
      border = BorderLight,
      muted = MutedLight,
    )
  }

  CompositionLocalProvider(LocalSoliloColors provides extendedColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      content = content,
    )
  }
}
