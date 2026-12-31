package com.example.securemail.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Same near-black, soft-periwinkle visual language as the WorldClock reference,
// extended with mint (verified / receipt) and amber (trust-on-first-use) accents.
val Ink = Color(0xFF101216)
val Card = Color(0xFF1A1E25)
val Control = Color(0xFF252B36)
val Foreground = Color(0xFFF0F2F7)
val Muted = Color(0xFF959DAC)
val Accent = Color(0xFFBFD2FF)
val Outline = Color(0xFF2A303B)
val OutlineVariant = Color(0xFF222831)
val DeepPanel = Color(0xFF13171D)
val Success = Color(0xFF7CE0B6)
val SuccessContainer = Color(0xFF14362C)
val Amber = Color(0xFFF2C879)
val AmberContainer = Color(0xFF3A2D16)
val Danger = Color(0xFFFFB4AB)

private val SecureMailColorScheme = darkColorScheme(
  primary = Accent,
  onPrimary = Ink,
  primaryContainer = Control,
  onPrimaryContainer = Accent,
  secondary = Accent,
  onSecondary = Ink,
  secondaryContainer = Control,
  onSecondaryContainer = Accent,
  tertiary = Success,
  onTertiary = Ink,
  tertiaryContainer = SuccessContainer,
  onTertiaryContainer = Success,
  background = Ink,
  onBackground = Foreground,
  surface = Card,
  onSurface = Foreground,
  surfaceVariant = Control,
  onSurfaceVariant = Muted,
  surfaceContainerLowest = Ink,
  surfaceContainerLow = Ink,
  surfaceContainer = Card,
  surfaceContainerHigh = Control,
  surfaceContainerHighest = Control,
  outline = Outline,
  outlineVariant = OutlineVariant,
  scrim = Color.Black,
  error = Danger,
  onError = Color(0xFF690005),
  errorContainer = Color(0xFF3B1717),
  onErrorContainer = Danger,
)

@Composable
fun SecureMailTheme(content: @Composable () -> Unit) {
  MaterialTheme(colorScheme = SecureMailColorScheme, content = content)
}
