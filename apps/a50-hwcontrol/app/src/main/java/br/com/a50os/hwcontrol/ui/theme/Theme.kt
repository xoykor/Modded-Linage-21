package br.com.a50os.hwcontrol.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgAmoled = Color(0xFF0A0D12)
val CardDark = Color(0xFF141A24)
val CardElevated = Color(0xFF1C2432)
val AccentCyan = Color(0xFF38BDF8)
val AccentEmerald = Color(0xFF34D399)
val AccentAmber = Color(0xFFFBBF24)
val AccentCoral = Color(0xFFF87171)
val AccentPurple = Color(0xFFA78BFA)
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)

private val A50ColorScheme = darkColorScheme(
    primary = AccentCyan,
    onPrimary = Color(0xFF04131C),
    secondary = AccentEmerald,
    onSecondary = Color(0xFF041C12),
    tertiary = AccentPurple,
    background = BgAmoled,
    onBackground = TextPrimary,
    surface = CardDark,
    onSurface = TextPrimary,
    surfaceVariant = CardElevated,
    onSurfaceVariant = TextSecondary,
    error = AccentCoral,
    onError = Color(0xFF1C0404)
)

@Composable
fun A50HwControlTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = A50ColorScheme,
        content = content
    )
}
