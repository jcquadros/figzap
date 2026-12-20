package com.figzap.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val WaGreen = Color(0xFF25D366)
val WaTeal = Color(0xFF128C7E)
val WaDark = Color(0xFF075E54)
val WaLight = Color(0xFFDCF8C6)

private val LightColors = lightColorScheme(
    primary = WaTeal,
    onPrimary = Color.White,
    primaryContainer = WaLight,
    onPrimaryContainer = WaDark,
    secondary = WaGreen,
    onSecondary = Color(0xFF00210E),
    secondaryContainer = Color(0xFFC8F5D9),
    onSecondaryContainer = WaDark,
    background = Color(0xFFF3F8F5),
    onBackground = Color(0xFF111B21),
    surface = Color.White,
    onSurface = Color(0xFF111B21),
    surfaceVariant = Color(0xFFE7F1EC),
    onSurfaceVariant = Color(0xFF54656F),
    outline = Color(0xFFB7C7BE),
    error = Color(0xFFD93F3F),
)

private val DarkColors = darkColorScheme(
    primary = WaGreen,
    onPrimary = Color(0xFF003919),
    primaryContainer = Color(0xFF005C4B),
    onPrimaryContainer = WaLight,
    secondary = WaGreen,
    onSecondary = Color(0xFF003919),
    secondaryContainer = Color(0xFF103529),
    onSecondaryContainer = WaLight,
    background = Color(0xFF0B141A),
    onBackground = Color(0xFFE9EDEF),
    surface = Color(0xFF111B21),
    onSurface = Color(0xFFE9EDEF),
    surfaceVariant = Color(0xFF1F2C34),
    onSurfaceVariant = Color(0xFF8696A0),
    outline = Color(0xFF34444D),
)

@Composable
fun FigZapTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp),
        ),
        content = content,
    )
}

/** Fundo xadrez para mostrar transparência. */
fun Modifier.checkerboard(light: Color, dark: Color, cell: Float = 24f): Modifier = drawBehind {
    drawRect(light)
    var y = 0
    while (y * cell < size.height) {
        var x = 0
        while (x * cell < size.width) {
            if ((x + y) % 2 == 0) {
                drawRect(dark, topLeft = Offset(x * cell, y * cell), size = Size(cell, cell))
            }
            x++
        }
        y++
    }
}
