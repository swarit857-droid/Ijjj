package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Ultra-Refined Darkroom Studio Palette
val ObsidianBg = Color(0xFF08090C)
val ObsidianSurface = Color(0xFF101218)
val ObsidianSurfaceHigh = Color(0xFF181B23)
val ObsidianSurfaceHighest = Color(0xFF222631)
val ObsidianBorder = Color(0xFF292E3B)

val AlabasterText = Color(0xFFF6F6F3)
val SlateMuted = Color(0xFF9AA3B5)
val SlateSubtle = Color(0xFF667082)

// Precision Leica Amber for manual controls
val AmberAccent = Color(0xFFF5A623)
val AmberBright = Color(0xFFFFC861)
val AmberContainer = Color(0xFF33230C)
val OnAmber = Color(0xFF181103)

// Luminous Prism Palette for AI Studio accents
val PrismViolet = Color(0xFFA78BFA)
val PrismIris = Color(0xFF7C6CF0)
val PrismCyan = Color(0xFF2ED3C6)
val PrismRose = Color(0xFFF472B6)
val PrismContainer = Color(0xFF1F1936)

val TealAccent = Color(0xFF2ED3C6)
val CoralDanger = Color(0xFFFF6161)
val EmeraldSuccess = Color(0xFF3DD68C)

val PrismGradientBrush = Brush.linearGradient(
    colors = listOf(PrismViolet, PrismRose, AmberAccent),
)

val PrismCoolBrush = Brush.linearGradient(
    colors = listOf(PrismCyan, PrismViolet),
)

val PrismBorderBrush = Brush.linearGradient(
    colors = listOf(
        PrismViolet.copy(alpha = 0.7f),
        AmberAccent.copy(alpha = 0.5f),
        PrismCyan.copy(alpha = 0.5f),
    ),
)

// Brush & Text Studio Swatches
val StudioSwatches = listOf(
    Color(0xFFFFFFFF),
    Color(0xFF111216),
    Color(0xFFF5A623),
    Color(0xFFFF5E5B),
    Color(0xFF38BDF8),
    Color(0xFF3DD68C),
    Color(0xFFC084FC),
    Color(0xFFFDE047),
)
