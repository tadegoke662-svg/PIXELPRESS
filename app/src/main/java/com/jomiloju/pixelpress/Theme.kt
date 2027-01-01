package com.jomiloju.pixelpress

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object Palette {
    val Background = Color(0xFF0E0F12)
    val Surface = Color(0xFF17191E)
    val SurfaceRaised = Color(0xFF20232A)
    val Paper = Color(0xFFF4F4F1)
    val Text = Color(0xFFF4F4F1)
    val TextSecondary = Color(0xFF9EA2AD)
    val Border = Color(0xFF2C3038)
    val Accent = Color(0xFF98A2FF)
    val Success = Color(0xFF7CC7A0)
    val Error = Color(0xFFF0857D)
}

private fun style(size: Int, line: Int, weight: FontWeight, spacing: Double = 0.0) = TextStyle(
    fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = spacing.sp
)

private val AppType = Typography(
    displayMedium = style(48, 52, FontWeight.SemiBold, -1.0),
    titleLarge = style(18, 24, FontWeight.ExtraBold, 0.5),
    titleMedium = style(18, 24, FontWeight.SemiBold),
    bodyLarge = style(15, 22, FontWeight.Medium),
    bodySmall = style(13, 18, FontWeight.Normal)
)

@Composable
fun PixelPressTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.Accent,
            onPrimary = Palette.Background,
            background = Palette.Background,
            onBackground = Palette.Text,
            surface = Palette.Surface,
            onSurface = Palette.Text,
            onSurfaceVariant = Palette.TextSecondary,
            surfaceContainer = Palette.SurfaceRaised,
            surfaceContainerHigh = Palette.SurfaceRaised,
            outline = Palette.Border,
            error = Palette.Error
        ),
        typography = AppType,
        content = content
    )
}
