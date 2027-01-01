package com.simhasage.shape.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Green = Color(0xFF1C5F5B)       // buttons
val LightGreen = Color(0xFF7FD1C4)  // text and chart lines
val Muscle = Color(0xFFF0602F)      // only for the working muscle
val Cream = Color(0xFFF4F1EA)       // behind the pictures, and main text
val Night = Color(0xFF0F1514)
val Panel = Color(0xFF1A2321)
val PanelHigh = Color(0xFF26322F)
val Soft = Color(0xFFB4BFBB)        // second text
val Line = Color(0xFF35423F)

private fun style(size: Int, line: Int, weight: FontWeight) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

@Composable
fun ShapeTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Green, onPrimary = Color.White,
        secondary = LightGreen, onSecondary = Night,
        secondaryContainer = Green, onSecondaryContainer = Color.White,
        primaryContainer = Green, onPrimaryContainer = Color.White,
        tertiaryContainer = Green, onTertiaryContainer = Color.White,
        background = Night, onBackground = Cream,
        surface = Night, onSurface = Cream, onSurfaceVariant = Soft,
        surfaceContainerLowest = Night, surfaceContainerLow = Panel, surfaceContainer = Panel,
        surfaceContainerHigh = PanelHigh, surfaceContainerHighest = PanelHigh, surfaceVariant = PanelHigh,
        outline = Soft, outlineVariant = Line,
        error = Cream, onError = Night, // no red warnings in this app
    ),
    shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp)),
    typography = Typography(
        headlineLarge = style(34, 40, FontWeight.Bold),
        headlineMedium = style(28, 34, FontWeight.Bold),
        titleLarge = style(23, 29, FontWeight.Bold),
        titleMedium = style(20, 26, FontWeight.SemiBold),
        bodyLarge = style(20, 28, FontWeight.Normal),
        bodyMedium = style(18, 25, FontWeight.Normal),
        bodySmall = style(16, 21, FontWeight.Normal),
        labelLarge = style(20, 24, FontWeight.Bold),
        labelMedium = style(15, 18, FontWeight.Medium),
    ),
    content = { CompositionLocalProvider(LocalContentColor provides Cream, content = content) },
)
