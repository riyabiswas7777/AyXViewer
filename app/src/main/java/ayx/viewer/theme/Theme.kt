package ayx.viewer.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object AyXColors {
    val Background = Color(0xFF000000)
    val SecondaryBackground = Color(0xFF0B0C0F)
    val Card = Color(0xFF17191E)
    val CardElevated = Color(0xFF20232B)
    val Hairline = Color(0xFF262A34)
    val Accent = Color(0xFFFF315B)
    val AccentSoft = Color(0x2EFF315B)
    val TextPrimary = Color(0xFFF4F6FA)
    val TextSecondary = Color(0xFFA5ABB8)
    val TextMuted = Color(0xFF6B7280)
    val Success = Color(0xFF25D366)
    val Warning = Color(0xFFF5A623)
    val Error = Color(0xFFFF453A)
    val OverlayCircle = Color(0x9914171D)
    val OverlayCirclePressed = Color(0xCC222630)
}

data class ViewerPalette(
    val id: String,
    val name: String,
    val primary: Color,
    val secondary: Color,
    val bg: Color,
    val sheet: Color,
    val card: Color,
)

val AYX_VIEWER_PALETTES = listOf(
    ViewerPalette("mono_oled", "Mono OLED", Color(0xFFFFFFFF), Color(0xFFFF315B), Color(0xFF000000), Color(0xFF0B0C0F), Color(0xFF17191E)),
    ViewerPalette("crimson_noir", "Crimson Noir", Color(0xFFFF315B), Color(0xFF9FA8DA), Color(0xFF000000), Color(0xFF0C0708), Color(0xFF1D1013)),
    ViewerPalette("emerald_pulse", "Emerald Pulse", Color(0xFF25D366), Color(0xFF7DD3FC), Color(0xFF000000), Color(0xFF070C09), Color(0xFF121C16)),
    ViewerPalette("midnight_gold", "Midnight Gold", Color(0xFFF5C542), Color(0xFF9FB3C8), Color(0xFF000000), Color(0xFF0B0A07), Color(0xFF1A160E)),
    ViewerPalette("cyber_mint", "Cyber Mint", Color(0xFF3EE6C8), Color(0xFF82B1FF), Color(0xFF000000), Color(0xFF060C0B), Color(0xFF0E1B19)),
    ViewerPalette("nordic_slate", "Nordic Slate", Color(0xFF88C0D0), Color(0xFFB48EAD), Color(0xFF000000), Color(0xFF0B0F14), Color(0xFF161D25)),
    ViewerPalette("velvet_plum", "Velvet Plum", Color(0xFFE08BFF), Color(0xFFFF9BB4), Color(0xFF000000), Color(0xFF0E0810), Color(0xFF1E1222)),
    ViewerPalette("amber_ember", "Amber Ember", Color(0xFFFB923C), Color(0xFFFDA4AF), Color(0xFF000000), Color(0xFF0E0A06), Color(0xFF20160D)),
    ViewerPalette("arctic_ice", "Arctic Ice", Color(0xFF7DD3FC), Color(0xFFA5B4FC), Color(0xFF000000), Color(0xFF060B10), Color(0xFF0F1922)),
    ViewerPalette("jade_moss", "Jade Moss", Color(0xFF81C784), Color(0xFFBCAAA4), Color(0xFF000000), Color(0xFF070C08), Color(0xFF131D14)),
)

fun paletteFor(id: String): ViewerPalette =
    AYX_VIEWER_PALETTES.firstOrNull { it.id == id } ?: AYX_VIEWER_PALETTES.first()

private val AyXTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = AyXColors.TextPrimary),
    titleLarge = TextStyle(fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = AyXColors.TextPrimary),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = AyXColors.TextPrimary),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = AyXColors.TextPrimary),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Normal, color = AyXColors.TextPrimary),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, color = AyXColors.TextSecondary),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = AyXColors.TextPrimary),
    labelSmall = TextStyle(fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, color = AyXColors.TextSecondary),
)

@Composable
fun AyXViewerTheme(
    amoledTheme: Boolean = true,
    pinkAccent: Boolean = true,
    paletteId: String = "mono_oled",
    content: @Composable () -> Unit,
) {
    val p = paletteFor(paletteId)
    val accent = if (pinkAccent && p.id == "mono_oled") AyXColors.Accent else p.primary
    val bg = if (amoledTheme) p.bg else p.sheet
    val scheme = darkColorScheme(
        primary = accent,
        onPrimary = if (accent == Color.White) Color(0xFF0B0C0F) else Color.White,
        primaryContainer = accent.copy(alpha = 0.18f),
        onPrimaryContainer = accent,
        secondary = p.secondary,
        onSecondary = Color.White,
        background = bg,
        onBackground = AyXColors.TextPrimary,
        surface = p.sheet,
        onSurface = AyXColors.TextPrimary,
        surfaceVariant = p.card,
        onSurfaceVariant = AyXColors.TextSecondary,
        surfaceContainerLowest = p.bg,
        surfaceContainerLow = p.sheet,
        surfaceContainer = p.card,
        surfaceContainerHigh = AyXColors.CardElevated,
        surfaceContainerHighest = AyXColors.CardElevated,
        outline = AyXColors.Hairline,
        outlineVariant = AyXColors.Hairline,
        error = AyXColors.Error,
        onError = Color.White,
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = AyXTypography,
        content = content,
    )
}
