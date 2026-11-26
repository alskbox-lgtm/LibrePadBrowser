package org.librepad.browser.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val WolfNavyBg = Color(0xFF0B1320)
val WolfSurface = Color(0xFF111D30)
val WolfSurfaceVariant = Color(0xFF192942)
val WolfCyan = Color(0xFF38BDF8)
val WolfCyanDeep = Color(0xFF0284C7)
val GeminiViolet = Color(0xFFA78BFA)
val GeminiVioletContainer = Color(0xFF2E1F5E)
val ShieldEmerald = Color(0xFF34D399)
val PrivatePurple = Color(0xFFC084FC)

private val LibrePadDarkColors = darkColorScheme(
    primary = WolfCyan,
    onPrimary = Color(0xFF041E2B),
    primaryContainer = Color(0xFF0C3B59),
    onPrimaryContainer = Color(0xFFD6F1FF),
    secondary = GeminiViolet,
    onSecondary = Color(0xFF1F1047),
    secondaryContainer = GeminiVioletContainer,
    onSecondaryContainer = Color(0xFFEDE9FE),
    tertiary = ShieldEmerald,
    background = WolfNavyBg,
    onBackground = Color(0xFFE2E8F0),
    surface = WolfSurface,
    onSurface = Color(0xFFE2E8F0),
    surfaceVariant = WolfSurfaceVariant,
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF2C4263)
)

@Composable
fun LibrePadTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LibrePadDarkColors,
        content = content
    )
}
