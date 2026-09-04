package com.azurgames.pulsefind.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Sampled from the provided app icon and mockup — PulseFind is dark-only by
// design (matches the "radar in the dark" visual identity), so there is no
// light color scheme.
val PulseBackground = Color(0xFF0C131C)
val PulseSurface = Color(0xFF121B26)
val PulseSurfaceVariant = Color(0xFF17222E)
val PulseGreen = Color(0xFF1FD8A6)
val PulseGreenBright = Color(0xFF18E84D)
val PulseBlue = Color(0xFF36D5F4)
val PulseAmber = Color(0xFFE8B93A)
val PulseRed = Color(0xFFE85C4A)
val PulseTextPrimary = Color(0xFFF2F7F8)
val PulseTextSecondary = Color(0xFF8FA3AE)

private val PulseColorScheme = darkColorScheme(
    primary = PulseGreen,
    secondary = PulseBlue,
    tertiary = PulseAmber,
    background = PulseBackground,
    surface = PulseSurface,
    surfaceVariant = PulseSurfaceVariant,
    onPrimary = Color(0xFF00281E),
    onBackground = PulseTextPrimary,
    onSurface = PulseTextPrimary,
    onSurfaceVariant = PulseTextSecondary,
    error = PulseRed,
)

@Composable
fun PulseFindTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PulseColorScheme,
        typography = PulseTypography,
        content = content,
    )
}
