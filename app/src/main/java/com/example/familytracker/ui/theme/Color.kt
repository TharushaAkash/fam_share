package com.example.familytracker.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Core Brand & Status Tokens — Modern Cobalt & Sky Blue + Clean Neutral Slate
val BrandPrimary = Color(0xFF2563EB)   // Cobalt Blue 600
val BrandPrimaryDeep = Color(0xFF1D4ED8) // Cobalt Blue 700
val BrandAccent = Color(0xFF0EA5E9)    // Sky Blue 500
val BrandAccentBright = Color(0xFF38BDF8) // Sky Blue 400

val StatusLive = Color(0xFF22C55E)     // Emerald 500
val StatusStale = Color(0xFFF59E0B)    // Amber 500
val StatusOffline = Color(0xFF94A3B8)  // Slate 400
val StatusError = Color(0xFFEF4444)    // Red 500

// Light Theme Neutrals & Containers (Pure Crisp Neutral Slate — zero green cast)
val LightBackground = Color(0xFFF8FAFC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceElevated = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFF1F5F9)
val LightOnSurface = Color(0xFF0F172A)
val LightOnSurfaceVariant = Color(0xFF475569)
val LightOutline = Color(0xFF94A3B8)
val LightOutlineVariant = Color(0xFFE2E8F0)
val LightPrimaryContainer = Color(0xFFDBEAFE)
val LightOnPrimaryContainer = Color(0xFF1E3A8A)
val LightSecondary = Color(0xFF334155)
val LightSecondaryContainer = Color(0xFFEFF6FF)
val LightOnSecondaryContainer = Color(0xFF1E40AF)
val LightErrorContainer = Color(0xFFFEE2E2)
val LightOnErrorContainer = Color(0xFF7F1D1D)

// Dark Theme Neutrals & Containers (True Midnight Slate — zero green cast)
val DarkPrimary = Color(0xFF3B82F6)
val DarkOnPrimary = Color(0xFFFFFFFF)
val DarkPrimaryContainer = Color(0xFF1E3A8A)
val DarkOnPrimaryContainer = Color(0xFFDBEAFE)
val DarkSecondary = Color(0xFF38BDF8)
val DarkSecondaryContainer = Color(0xFF172554)
val DarkOnSecondaryContainer = Color(0xFFDBEAFE)
val DarkBackground = Color(0xFF0B0F19)
val DarkSurface = Color(0xFF111726)
val DarkSurfaceElevated = Color(0xFF161E31)
val DarkSurfaceVariant = Color(0xFF1E293B)
val DarkOnSurface = Color(0xFFF8FAFC)
val DarkOnSurfaceVariant = Color(0xFF94A3B8)
val DarkOutline = Color(0xFF64748B)
val DarkOutlineVariant = Color(0xFF243046)
val DarkError = Color(0xFFF87171)
val DarkErrorContainer = Color(0xFF4C1414)
val DarkOnErrorContainer = Color(0xFFFECACA)

val LightColorScheme = lightColorScheme(
    primary = BrandPrimary,
    onPrimary = Color.White,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = Color.White,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = BrandAccent,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE0F2FE),
    onTertiaryContainer = Color(0xFF0C4A6E),
    error = StatusError,
    onError = Color.White,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color(0xFFF1F5F9),
    surfaceContainerHigh = Color(0xFFE2E8F0),
    surfaceContainerHighest = Color(0xFFCBD5E1),
    outline = LightOutline,
    outlineVariant = LightOutlineVariant
)

val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = Color(0xFF082F49),
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = BrandAccentBright,
    onTertiary = Color(0xFF082F49),
    tertiaryContainer = Color(0xFF0C4A6E),
    onTertiaryContainer = Color(0xFFE0F2FE),
    error = DarkError,
    onError = Color(0xFF450A0A),
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = Color(0xFF070A12),
    surfaceContainerLow = Color(0xFF0E1422),
    surfaceContainer = Color(0xFF161E31),
    surfaceContainerHigh = Color(0xFF1E293B),
    surfaceContainerHighest = Color(0xFF283548),
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant
)

@Immutable
data class ExtendedColors(
    val brandPrimary: Color,
    val accent: Color,
    val onAccent: Color,
    val accentContainer: Color,
    val onAccentContainer: Color,
    val live: Color,
    val liveStrong: Color,
    val liveContainer: Color,
    val onLiveContainer: Color,
    val stale: Color,
    val staleStrong: Color,
    val staleContainer: Color,
    val onStaleContainer: Color,
    val offline: Color,
    val offlineStrong: Color,
    val offlineContainer: Color,
    val onOfflineContainer: Color,
    val errorStrong: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val elevatedCard: Color,
    val softShadow: Color,
    val speedSlow: Color,
    val speedCity: Color,
    val speedArterial: Color,
    val speedHighway: Color,
    val mapLand: Color,
    val mapBlock: Color,
    val mapPark: Color,
    val mapWater: Color,
    val mapMinorRoad: Color,
    val mapMajorRoad: Color,
    val mapHighway: Color,
    val mapGridLine: Color,
    val mapLabel: Color
)

val LightExtendedColors = ExtendedColors(
    brandPrimary = BrandPrimary,
    accent = BrandAccent,
    onAccent = Color.White,
    accentContainer = Color(0xFFEFF6FF),
    onAccentContainer = Color(0xFF1D4ED8),
    live = StatusLive,
    liveStrong = Color(0xFF16A34A),
    liveContainer = Color(0xFFDCFCE7),
    onLiveContainer = Color(0xFF14532D),
    stale = StatusStale,
    staleStrong = Color(0xFFD97706),
    staleContainer = Color(0xFFFEF3C7),
    onStaleContainer = Color(0xFF78350F),
    offline = StatusOffline,
    offlineStrong = Color(0xFF475569),
    offlineContainer = Color(0xFFF1F5F9),
    onOfflineContainer = Color(0xFF334155),
    errorStrong = Color(0xFFB91C1C),
    glassSurface = Color(0xF5FFFFFF),
    glassBorder = Color(0xFFE2E8F0),
    elevatedCard = Color(0xFFFFFFFF),
    softShadow = Color(0x180F172A),
    speedSlow = BrandAccent,
    speedCity = StatusLive,
    speedArterial = StatusStale,
    speedHighway = StatusError,
    mapLand = Color(0xFFF1F5F9),
    mapBlock = Color(0xFFE7EDF4),
    mapPark = Color(0xFFD9F3E0),
    mapWater = Color(0xFFBAE6FD),
    mapMinorRoad = Color(0xFFFFFFFF),
    mapMajorRoad = Color(0xFFFEF3C7),
    mapHighway = Color(0xFFFDE68A),
    mapGridLine = Color(0xFFE2E8F0),
    mapLabel = Color(0xFF64748B)
)

val DarkExtendedColors = ExtendedColors(
    brandPrimary = DarkPrimary,
    accent = BrandAccentBright,
    onAccent = Color(0xFF082F49),
    accentContainer = Color(0xFF172554),
    onAccentContainer = Color(0xFFBFDBFE),
    live = StatusLive,
    liveStrong = Color(0xFF4ADE80),
    liveContainer = Color(0xFF123522),
    onLiveContainer = Color(0xFFBBF7D0),
    stale = StatusStale,
    staleStrong = Color(0xFFFBBF24),
    staleContainer = Color(0xFF3B280B),
    onStaleContainer = Color(0xFFFDE68A),
    offline = StatusOffline,
    offlineStrong = Color(0xFFCBD5E1),
    offlineContainer = Color(0xFF1E293B),
    onOfflineContainer = Color(0xFFE2E8F0),
    errorStrong = Color(0xFFFCA5A5),
    glassSurface = Color(0xEE131A2B),
    glassBorder = Color(0xFF26334D),
    elevatedCard = DarkSurfaceElevated,
    softShadow = Color(0x70000000),
    speedSlow = BrandAccentBright,
    speedCity = StatusLive,
    speedArterial = StatusStale,
    speedHighway = Color(0xFFF87171),
    mapLand = Color(0xFF0D1321),
    mapBlock = Color(0xFF131C2E),
    mapPark = Color(0xFF112622),
    mapWater = Color(0xFF0C2545),
    mapMinorRoad = Color(0xFF1B263E),
    mapMajorRoad = Color(0xFF253554),
    mapHighway = Color(0xFF334973),
    mapGridLine = Color(0xFF182238),
    mapLabel = Color(0xFF7E92B2)
)

val LocalExtendedColors = staticCompositionLocalOf { LightExtendedColors }
