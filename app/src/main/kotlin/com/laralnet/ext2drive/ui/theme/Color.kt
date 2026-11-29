package com.laralnet.ext2drive.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Light Palette — Soft Cool Paper & Crisp White Cards
val LightCanvas = Color(0xFFF4F6F9)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceWell = Color(0xFFEDF1F7)
val LightBorder = Color(0xFFE4E8EF)
val LightTextPrimary = Color(0xFF18202C)
val LightTextSecondary = Color(0xFF64748B)
val LightPrimary = Color(0xFF3B66F5)
val LightPrimaryContainer = Color(0xFFEAF0FF)
val LightTeal = Color(0xFF16A39A)
val LightTealContainer = Color(0xFFE4F7F5)
val LightAmber = Color(0xFFE09F3E)
val LightAmberContainer = Color(0xFFFEF4E3)
val LightCoral = Color(0xFFEB6458)
val LightCoralContainer = Color(0xFFFEECEB)

// Dark Palette — Deep Architectural Slate (never harsh pure black)
val DarkCanvas = Color(0xFF0F131A)
val DarkSurface = Color(0xFF171C26)
val DarkSurfaceWell = Color(0xFF1F2634)
val DarkBorder = Color(0xFF252C3B)
val DarkTextPrimary = Color(0xFFF1F5F9)
val DarkTextSecondary = Color(0xFF94A3B8)
val DarkPrimary = Color(0xFF6C8EFF)
val DarkPrimaryContainer = Color(0xFF1C294D)
val DarkTeal = Color(0xFF2DD4BF)
val DarkTealContainer = Color(0xFF133332)
val DarkAmber = Color(0xFFFBBF24)
val DarkAmberContainer = Color(0xFF382D16)
val DarkCoral = Color(0xFFF87171)
val DarkCoralContainer = Color(0xFF3D1E22)

@Immutable
data class SoftPalette(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val surfaceWell: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val primary: Color,
    val primaryContainer: Color,
    val teal: Color,
    val tealContainer: Color,
    val amber: Color,
    val amberContainer: Color,
    val coral: Color,
    val coralContainer: Color,
    val neutralSegment: Color,
)

val LightSoftPalette = SoftPalette(
    isDark = false,
    canvas = LightCanvas,
    surface = LightSurface,
    surfaceWell = LightSurfaceWell,
    border = LightBorder,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    primary = LightPrimary,
    primaryContainer = LightPrimaryContainer,
    teal = LightTeal,
    tealContainer = LightTealContainer,
    amber = LightAmber,
    amberContainer = LightAmberContainer,
    coral = LightCoral,
    coralContainer = LightCoralContainer,
    neutralSegment = Color(0xFFDCE3EE),
)

val DarkSoftPalette = SoftPalette(
    isDark = true,
    canvas = DarkCanvas,
    surface = DarkSurface,
    surfaceWell = DarkSurfaceWell,
    border = DarkBorder,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    primary = DarkPrimary,
    primaryContainer = DarkPrimaryContainer,
    teal = DarkTeal,
    tealContainer = DarkTealContainer,
    amber = DarkAmber,
    amberContainer = DarkAmberContainer,
    coral = DarkCoral,
    coralContainer = DarkCoralContainer,
    neutralSegment = Color(0xFF2A3346),
)

val LocalSoftPalette = staticCompositionLocalOf { LightSoftPalette }
